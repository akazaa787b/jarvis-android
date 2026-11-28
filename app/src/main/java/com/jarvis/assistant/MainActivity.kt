package com.jarvis.assistant

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Bitmap
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { JarvisScreen() }
    }
}
private data class ContactMatch(val name: String, val phone: String)
private data class PendingAction(val title: String, val description: String, val run: () -> String)
private val aiClient = OkHttpClient.Builder().callTimeout(45, TimeUnit.SECONDS).build()

@Composable
private fun JarvisScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("jarvis_private", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("JARVIS online. Tap the microphone or type a question.") }
    var lastCommand by remember { mutableStateOf("—") }
    var bangla by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<PendingAction?>(null) }
    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("AI conversation is ready once you add your API key.") }
    var conversationHistory by remember { mutableStateOf(prefs.getString("conversation_history", "[]") ?: "[]") }
    var apiKey by remember { mutableStateOf(loadSecureApiKey(context, prefs)) }
    var showAiSetup by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var wakeEnabled by remember { mutableStateOf(false) }
    var cameraOpen by remember { mutableStateOf(false) }
    var cameraPermissionGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var capturedPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var researchPrompt by remember { mutableStateOf("Identify this and research useful details, specifications, typical uses, and approximate price if relevant.") }
    val tts = remember { TextToSpeech(context) {} }
    DisposableEffect(Unit) { onDispose { tts.shutdown() } }

    fun say(message: String) {
        tts.setLanguage(if (bangla) Locale.forLanguageTag("bn-BD") else Locale.US)
        tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
    }
    var runCommand: (String) -> Unit = {}

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        status = if (it) "Microphone enabled. Tap Speak again." else "Microphone permission is required."
    }
    val contactPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        status = if (it) "Contacts access enabled. Repeat your command." else "Contacts permission was denied."
    }
    val callPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pending
        if (granted && action?.title == "Confirm call") {
            pending = null
            status = action.run()
            say(status)
        } else if (!granted) {
            status = "Phone permission was denied. No call was placed."
            pending = null
            say(status)
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        cameraPermissionGranted = granted
        if (granted) cameraOpen = true else status = "Camera permission denied."
    }
    val wakePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            ContextCompat.startForegroundService(context, Intent(context, JarvisWakeWordService::class.java))
            wakeEnabled = true
            status = "Hey JARVIS listening is on. Keep the notification visible; say the wake phrase."
        } else status = "Microphone permission is required for wake-word listening."
    }
    runCommand = { spoken ->
        lastCommand = spoken
        status = handleCommand(context, spoken, { torchOn = it }, { pending = it }, { contactPermission.launch(Manifest.permission.READ_CONTACTS) })
        appendJarvisHistory(context, "Voice command", spoken + " → " + status, !(status.startsWith("Could not") || status.startsWith("I couldn't") || status.startsWith("No unique") || status.startsWith("Android blocked")))
        say(status)
    }

    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!text.isNullOrBlank()) runCommand(text) else status = "I didn't catch that. Try again."
    }


    val wakeIntent = (context as? MainActivity)?.intent
    LaunchedEffect(wakeIntent?.getBooleanExtra("wake_word_detected", false)) {
        if (wakeIntent?.getBooleanExtra("wake_word_detected", false) == true) {
            wakeIntent.removeExtra("wake_word_detected")
            status = "Hey JARVIS detected. Listening for your command."
            val listen = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (bangla) "bn-BD" else "en-US")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "JARVIS is listening")
            }
            try { speech.launch(listen) } catch (_: Exception) { status = "Tap Speak to give your command." }
        }
    }
    DisposableEffect(bangla) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                wakeEnabled = false
                status = "Hey JARVIS detected. Listening for your command."
                val listen = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (bangla) "bn-BD" else "en-US")
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "JARVIS is listening")
                }
                try { speech.launch(listen) } catch (_: Exception) { status = "Tap Speak to give your command." }
            }
        }
        ContextCompat.registerReceiver(context, receiver, android.content.IntentFilter(JarvisWakeWordService.ACTION_WAKE_DETECTED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(10.dp))
                Text("J.A.R.V.I.S.", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text("Personal voice assistant", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("STATUS", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                        Text(status)
                        Spacer(Modifier.height(8.dp))
                        Text("LAST COMMAND", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                        Text(lastCommand)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        micPermission.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (bangla) "bn-BD" else "en-US")
                            putExtra(RecognizerIntent.EXTRA_PROMPT, if (bangla) "JARVIS-কে নির্দেশ দিন" else "Speak to JARVIS")
                        }
                        try { speech.launch(intent) } catch (_: Exception) { status = "Speech recognition is unavailable." }
                    }
                }, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("🎙 Speak to JARVIS") }
                OutlinedButton(onClick = {
                    if (wakeEnabled) {
                        context.stopService(Intent(context, JarvisWakeWordService::class.java))
                        wakeEnabled = false
                        status = "Wake-word listening stopped."
                    } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        wakePermission.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        ContextCompat.startForegroundService(context, Intent(context, JarvisWakeWordService::class.java))
                        wakeEnabled = true
                        status = "Hey JARVIS listening is on. A persistent notification will stay visible."
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(if (wakeEnabled) "Stop Hey JARVIS listening" else "Start Hey JARVIS listening") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Language: ")
                    FilterChip(selected = !bangla, onClick = { bangla = false }, label = { Text("English") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = bangla, onClick = { bangla = true }, label = { Text("বাংলা") })
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                Text("Phone & device controls", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { status = setBrightness(context, 70) }, modifier = Modifier.weight(1f)) { Text("Brightness 70%") }
                    OutlinedButton(onClick = { status = adjustVolume(context, false) }, modifier = Modifier.weight(1f)) { Text("Volume −") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { status = adjustVolume(context, true) }, modifier = Modifier.weight(1f)) { Text("Volume +") }
                    OutlinedButton(onClick = { val newValue = !torchOn; status = setTorch(context, newValue); torchOn = newValue }, modifier = Modifier.weight(1f)) { Text(if (torchOn) "Flash off" else "Flash on") }
                }
                OutlinedButton(onClick = { status = setSilent(context, true) }, modifier = Modifier.fillMaxWidth()) { Text("Silent / Do Not Disturb") }
                OutlinedButton(onClick = { status = setSilent(context, false) }, modifier = Modifier.fillMaxWidth()) { Text("Restore normal sound mode") }
                OutlinedButton(onClick = { status = openSettings(context, Settings.ACTION_SETTINGS) }, modifier = Modifier.fillMaxWidth()) { Text("Open phone settings") }
                OutlinedButton(onClick = { status = openSettings(context, Settings.ACTION_DISPLAY_SETTINGS) }, modifier = Modifier.fillMaxWidth()) { Text("Display settings") }
                OutlinedButton(onClick = { status = openSettings(context, Settings.ACTION_SOUND_SETTINGS) }, modifier = Modifier.fillMaxWidth()) { Text("Sound settings") }
                OutlinedButton(onClick = { status = openSettings(context, Settings.Panel.ACTION_INTERNET_CONNECTIVITY) }, modifier = Modifier.fillMaxWidth()) { Text("Wi-Fi / Internet panel") }
                OutlinedButton(onClick = { status = openSettings(context, Settings.ACTION_ACCESSIBILITY_SETTINGS) }, modifier = Modifier.fillMaxWidth()) { Text("Enable screen awareness") }
                OutlinedButton(onClick = { status = readScreen(context) }, modifier = Modifier.fillMaxWidth()) { Text("Read visible screen text") }
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                Text("Camera intelligence", style = MaterialTheme.typography.titleMedium)
                Text("Capture a photo and JARVIS automatically starts online research when your API key is saved. If no key is configured, the photo stays on the phone until you choose Research.", style = MaterialTheme.typography.bodySmall)
                Button(onClick = { if (cameraPermissionGranted) cameraOpen = true else cameraPermission.launch(Manifest.permission.CAMERA) }, modifier = Modifier.fillMaxWidth()) { Text("📷 Open camera / Live view") }
                if (cameraOpen) {
                    CameraPanel(onClose = { cameraOpen = false }, onCaptured = { photo ->
                        capturedPhoto = photo
                        status = "Photo captured. JARVIS is starting visual research."
                        if (apiKey.isBlank()) {
                            answer = "Photo captured. Add your OpenAI API key in AI setup, then tap Research this photo."
                        } else {
                            busy = true
                            answer = "Analyzing the photo and searching the web…"
                            scope.launch {
                                answer = try { researchImage(apiKey, photo, researchPrompt) } catch (e: Exception) { "Research error: " + (e.message ?: "check internet, API key, and model access") }
                                busy = false
                                status = "Photo research finished."
                                say(answer.take(3000))
                            }
                        }
                    })
                }
                capturedPhoto?.let { photo ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text("PHOTO READY", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            Image(bitmap = photo.asImageBitmap(), contentDescription = "Captured photo", modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp), contentScale = ContentScale.Fit)
                            OutlinedTextField(value = researchPrompt, onValueChange = { researchPrompt = it }, modifier = Modifier.fillMaxWidth(), label = { Text("What should JARVIS research?") })
                            Button(enabled = !busy && apiKey.isNotBlank(), onClick = {
                                busy = true
                                answer = "JARVIS is analyzing the photo and searching the web…"
                                scope.launch {
                                    answer = try { researchImage(apiKey, photo, researchPrompt) } catch (e: Exception) { "Research error: " + (e.message ?: "check internet, API key, and model access") }
                                    busy = false
                                    status = "Photo research finished."
                                    say(answer.take(3000))
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Researching…" else "Research this photo") }
                            TextButton(onClick = { capturedPhoto = null }) { Text("Discard photo") }
                            if (apiKey.isBlank()) Text("Add your OpenAI API key in AI setup to use photo research.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                Text("AI conversation", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = question, onValueChange = { question = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Ask JARVIS") })
                Button(enabled = !busy && question.isNotBlank(), onClick = {
                    val prompt = question.trim()
                    question = ""
                    if (apiKey.isBlank()) answer = "Tap AI setup and add your OpenAI API key to activate AI chat."
                    else {
                        busy = true
                        scope.launch {
                            try {
                                val result = askAi(apiKey, prompt, conversationHistory)
                                answer = result.first
                                conversationHistory = result.second
                                prefs.edit().putString("conversation_history", conversationHistory).apply()
                            } catch (e: Exception) {
                                answer = "AI error: " + (e.message ?: "check internet or API key")
                            }
                            busy = false
                            appendJarvisHistory(context, "AI conversation", if (answer.startsWith("AI error:")) answer else "Answered: " + prompt.take(120), !answer.startsWith("AI error:"))
                            say(answer)
                        }
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Thinking…" else "Ask JARVIS") }
                Card(Modifier.fillMaxWidth()) { Text(answer, Modifier.padding(14.dp)) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = {
                        conversationHistory = "[]"
                        prefs.edit().remove("conversation_history").apply()
                        answer = "Conversation memory cleared."
                    }) { Text("Clear conversation memory") }
                }
                Text("Recent conversation is saved locally on this phone and sent as context when you chat. Clear it whenever you want.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                DailyBriefingPanel()
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                TaskPlannerPanel(apiKey = apiKey, bangla = bangla, onSpeak = { say(it) })
                TextButton(onClick = { showAiSetup = !showAiSetup }) { Text(if (showAiSetup) "Hide AI setup" else "Set up AI conversation") }
                if (showAiSetup) {
                    OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, modifier = Modifier.fillMaxWidth(), label = { Text("OpenAI API key") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { try { SecurePreferences.put(context, "openai_api_key", apiKey.trim()); prefs.edit().remove("ai_key").apply(); status = "API key encrypted and saved on this phone." } catch (e: Exception) { status = "Could not securely save API key: ${e.message ?: "keystore error"}" } }, modifier = Modifier.weight(1f)) { Text("Save key") }
                        OutlinedButton(onClick = { apiKey = ""; SecurePreferences.remove(context, "openai_api_key"); prefs.edit().remove("ai_key").apply(); status = "API key cleared." }, modifier = Modifier.weight(1f)) { Text("Clear key") }
                    }
                    Text("An API key is required. API usage may cost money. Keep your key private.", style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                PersonalWorkspacePanel()
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                AppLauncherPanel()
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                OcrPanel()
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                ActivityHistoryPanel()
                Text("Commands: Call Alex • WhatsApp Alex message Hello • volume up • flashlight on • silent mode • open settings • read screen", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    pending?.let { action ->
        AlertDialog(onDismissRequest = { pending = null }, title = { Text(action.title) }, text = { Text(action.description) },
            confirmButton = { TextButton(onClick = {
                if (action.title == "Confirm call" && ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
                    callPermission.launch(Manifest.permission.CALL_PHONE)
                } else { pending = null; status = action.run(); say(status) }
            }) { Text("Confirm") } },
            dismissButton = { TextButton(onClick = { pending = null; status = "Cancelled. Nothing was opened." }) { Text("Cancel") } })
    }
}

private fun handleCommand(context: Context, raw: String, torch: (Boolean) -> Unit, confirm: (PendingAction) -> Unit, askContacts: () -> Unit): String {
    val command = raw.trim()
    val lower = command.lowercase(Locale.ROOT)
    if (lower.startsWith("call ") || lower.startsWith("phone ") || lower.startsWith("dial ") || lower.startsWith("কল ")) {
        val name = command.substringAfter(' ').trim()
        if (!hasContacts(context)) { askContacts(); return "Allow Contacts permission, then repeat the call command." }
        val contact = findContact(context, name) ?: return "No unique saved contact found for " + name
        confirm(PendingAction("Confirm call", "Place a call to " + contact.name + " (" + contact.phone + ")? JARVIS will start the call after you confirm. Android may ask for Phone permission.", { placeCall(context, contact.phone) }))
        return "Confirm the call to " + contact.name
    }
    if (lower.startsWith("whatsapp ") || lower.startsWith("send whatsapp to ") || lower.startsWith("হোয়াটসঅ্যাপ ")) {
        val payload = when { lower.startsWith("send whatsapp to ") -> command.substring(17); lower.startsWith("হোয়াটসঅ্যাপ ") -> command.substringAfter(" "); else -> command.substring(9) }
        val marker = Regex("\\s+(message|মেসেজ)\\s+", RegexOption.IGNORE_CASE).find(payload) ?: return "Say: WhatsApp Alex message Hello, or হোয়াটসঅ্যাপ Alex মেসেজ হ্যালো"
        val name = payload.substring(0, marker.range.first).trim()
        val message = payload.substring(marker.range.last + 1).trim()
        if (name.isBlank() || message.isBlank()) return "Include a contact name and message."
        if (!hasContacts(context)) { askContacts(); return "Allow Contacts permission, then repeat the WhatsApp command." }
        val contact = findContact(context, name) ?: return "No unique saved contact found for " + name
        confirm(PendingAction("Confirm WhatsApp", "Open " + contact.name + " with message:\\n\\n" + message + "\\n\\nYou must tap Send in WhatsApp.", { openWhatsApp(context, contact.phone, message) }))
        return "Confirm the WhatsApp message to " + contact.name
    }
    return when {
        listOf("brightness up", "increase brightness", "উজ্জ্বলতা বাড়াও", "ব্রাইটনেস বাড়াও").any { lower.contains(it) } -> setBrightness(context, 80)
        listOf("brightness down", "decrease brightness", "উজ্জ্বলতা কমাও", "ব্রাইটনেস কমাও").any { lower.contains(it) } -> setBrightness(context, 30)
        listOf("volume up", "increase volume", "ভলিউম বাড়াও", "শব্দ বাড়াও").any { lower.contains(it) } -> adjustVolume(context, true)
        listOf("volume down", "decrease volume", "ভলিউম কমাও", "শব্দ কমাও").any { lower.contains(it) } -> adjustVolume(context, false)
        listOf("flashlight on", "turn on flash", "টর্চ জ্বালাও").any { lower.contains(it) } -> { torch(true); setTorch(context, true) }
        listOf("flashlight off", "turn off flash", "টর্চ বন্ধ").any { lower.contains(it) } -> { torch(false); setTorch(context, false) }
        lower.contains("silent mode") || lower.contains("সাইলেন্ট মোড চালু") -> setSilent(context, true)
        lower.contains("normal mode") || lower.contains("সাইলেন্ট মোড বন্ধ") -> setSilent(context, false)
        lower.contains("wifi") || lower.contains("wi-fi") || lower.contains("ওয়াইফাই") -> openSettings(context, Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        lower.contains("bluetooth") || lower.contains("ব্লুটুথ") -> openSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS)
        lower.contains("display settings") -> openSettings(context, Settings.ACTION_DISPLAY_SETTINGS)
        lower.contains("sound settings") -> openSettings(context, Settings.ACTION_SOUND_SETTINGS)
        lower.contains("open settings") -> openSettings(context, Settings.ACTION_SETTINGS)
        lower.startsWith("open ") -> openInstalledApp(context, command.substringAfter(" ", "").trim())
        lower.contains("read screen") || lower.contains("স্ক্রিন পড়") -> readScreen(context)
        else -> "I heard: " + command + ". Use AI chat for general questions or try a supported command."
    }
}
private fun openInstalledApp(context: Context, requestedName: String): String {
    if (requestedName.isBlank()) return "Tell me which app to open."
    return try {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = context.packageManager.queryIntentActivities(launcher, PackageManager.MATCH_DEFAULT_ONLY)
        val found = matches.firstOrNull { info ->
            info.loadLabel(context.packageManager).toString().equals(requestedName, ignoreCase = true)
        } ?: matches.firstOrNull { info ->
            info.loadLabel(context.packageManager).toString().contains(requestedName, ignoreCase = true)
        }
        val packageName = found?.activityInfo?.packageName ?: return "I couldn't find an installed app named $requestedName."
        val launch = context.packageManager.getLaunchIntentForPackage(packageName) ?: return "That app cannot be launched."
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        "Opening " + found.loadLabel(context.packageManager).toString() + "."
    } catch (_: Exception) {
        "I couldn't open that app."
    }
}
private fun hasContacts(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
private fun findContact(c: Context, name: String): ContactMatch? {
    val q = name.trim().lowercase(Locale.ROOT)
    if (q.isBlank()) return null
    val found = mutableListOf<ContactMatch>()
    val cursor: Cursor? = c.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)
    cursor?.use {
        val ni = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
        val pi = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
        while (it.moveToNext()) {
            val n = it.getString(ni) ?: continue
            val p = it.getString(pi) ?: continue
            if (n.lowercase(Locale.ROOT).contains(q)) found.add(ContactMatch(n, p))
        }
    }
    return found.distinctBy { it.phone }.singleOrNull()
}
private fun placeCall(c: Context, phone: String): String {
    if (ContextCompat.checkSelfPermission(c, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
        return "Phone permission is required before calling."
    }
    return try {
        c.startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(phone))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "Calling now."
    } catch (_: SecurityException) {
        "Android blocked the call. No call was placed."
    } catch (_: Exception) {
        "Could not start the call."
    }
}
private fun openWhatsApp(c: Context, phone: String, message: String): String = try {
    val digits = phone.filter { it.isDigit() }
    c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + digits + "?text=" + Uri.encode(message))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    "WhatsApp opened. Review and tap Send."
} catch (_: Exception) { "Could not open WhatsApp." }
private fun setBrightness(c: Context, percent: Int): String {
    if (!Settings.System.canWrite(c)) {
        c.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + c.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Allow JARVIS to modify system settings, then repeat."
    }
    return try { Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 255 * percent / 100); "Brightness set to " + percent + "%." }
    catch (_: Exception) { "Could not change brightness." }
}
private fun adjustVolume(c: Context, up: Boolean): String {
    val audio = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
    return if (up) "Volume increased." else "Volume decreased."
}
private fun setTorch(c: Context, enabled: Boolean): String {
    return try {
        val manager = c.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = manager.cameraIdList.firstOrNull { manager.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            ?: return "No flashlight available."
        manager.setTorchMode(id, enabled)
        if (enabled) "Flashlight on." else "Flashlight off."
    } catch (_: Exception) { "Could not control flashlight." }
}
private fun setSilent(c: Context, silent: Boolean): String {
    val manager = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (!manager.isNotificationPolicyAccessGranted) {
        c.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Allow JARVIS under Do Not Disturb access, then repeat."
    }
    return try {
        manager.setInterruptionFilter(if (silent) NotificationManager.INTERRUPTION_FILTER_NONE else NotificationManager.INTERRUPTION_FILTER_ALL)
        if (silent) "Silent / Do Not Disturb enabled." else "Normal notification mode restored."
    } catch (_: Exception) { "Android blocked the sound-mode change." }
}
private fun openSettings(c: Context, action: String): String = try {
    c.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); "Opened settings."
} catch (_: Exception) { "That settings page is unavailable on this phone." }
private fun readScreen(c: Context): String {
    val text = c.getSharedPreferences("jarvis_screen", Context.MODE_PRIVATE).getString("visible_text", "").orEmpty()
    return if (text.isBlank()) "No screen text captured. Enable JARVIS Screen Awareness in Accessibility settings first." else "Screen text: " + text
}
private suspend fun askAi(key: String, prompt: String, historyRaw: String): Pair<String, String> = withContext(Dispatchers.IO) {
    val messages = JSONArray()
        .put(JSONObject().put("role", "system").put("content", "You are JARVIS, a concise helpful assistant. Reply in the user's language. Use prior conversation only as context; do not claim actions were completed unless confirmed. Ask before sensitive actions."))
    val previous = try { JSONArray(historyRaw) } catch (_: Exception) { JSONArray() }
    val startIndex = maxOf(0, previous.length() - 12)
    for (i in startIndex until previous.length()) {
        val item = previous.optJSONObject(i) ?: continue
        val role = item.optString("role")
        val content = item.optString("content")
        if ((role == "user" || role == "assistant") && content.isNotBlank()) {
            messages.put(JSONObject().put("role", role).put("content", content.take(4000)))
        }
    }
    messages.put(JSONObject().put("role", "user").put("content", prompt.take(4000)))
    val json = JSONObject().put("model", "gpt-4o-mini").put("messages", messages).toString()
    val body = json.toRequestBody("application/json; charset=utf-8".toMediaType())
    val request = Request.Builder().url("https://api.openai.com/v1/chat/completions").header("Authorization", "Bearer " + key).post(body).build()
    aiClient.newCall(request).execute().use { response ->
        val raw = response.body?.string().orEmpty()
        if (!response.isSuccessful) throw IllegalStateException("API returned HTTP " + response.code)
        val reply = JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim()
        val updated = JSONArray()
        for (i in startIndex until previous.length()) updated.put(previous.getJSONObject(i))
        updated.put(JSONObject().put("role", "user").put("content", prompt.take(4000)))
        updated.put(JSONObject().put("role", "assistant").put("content", reply.take(4000)))
        Pair(reply, updated.toString())
    }
}


@Composable
private fun CameraPanel(onClose: () -> Unit, onCaptured: (Bitmap) -> Unit) {
    val context = LocalContext.current
    val activity = context as? androidx.lifecycle.LifecycleOwner
    val previewView = remember { androidx.camera.view.PreviewView(context) }
    val imageCapture = remember { androidx.camera.core.ImageCapture.Builder().setCaptureMode(androidx.camera.core.ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
    var cameraReady by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    DisposableEffect(activity) {
        val future = androidx.camera.lifecycle.ProcessCameraProvider.getInstance(context)
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        future.addListener({
            try {
                val provider = future.get()
                val preview = androidx.camera.core.Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                provider.unbindAll()
                provider.bindToLifecycle(activity ?: throw IllegalStateException("Camera lifecycle unavailable"), androidx.camera.core.CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                cameraReady = true
            } catch (e: Exception) { cameraError = e.message ?: "Unable to start camera." }
        }, androidx.core.content.ContextCompat.getMainExecutor(context))
        onDispose { try { future.get().unbindAll() } catch (_: Exception) {}; executor.shutdown() }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("● LIVE CAMERA ACTIVE", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("Stop camera") }
            }
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxWidth().height(300.dp))
            if (cameraError != null) Text("Camera error: " + cameraError)
            Text("The camera is active only while this panel is open. With your API key configured, capture starts research and sends that photo to the AI service.")
            Button(enabled = cameraReady, onClick = {
                val file = java.io.File(context.cacheDir, "jarvis_photo_${System.currentTimeMillis()}.jpg")
                val options = androidx.camera.core.ImageCapture.OutputFileOptions.Builder(file).build()
                imageCapture.takePicture(options, androidx.core.content.ContextCompat.getMainExecutor(context), object : androidx.camera.core.ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(result: androidx.camera.core.ImageCapture.OutputFileResults) {
                        val bitmap = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
                        if (bitmap != null) { onCaptured(bitmap); onClose() } else cameraError = "Could not read the captured photo."
                    }
                    override fun onError(exception: androidx.camera.core.ImageCaptureException) { cameraError = exception.message ?: "Photo capture failed." }
                })
            }, modifier = Modifier.fillMaxWidth()) { Text("Capture photo") }
        }
    }
}

private suspend fun researchImage(key: String, bitmap: Bitmap, prompt: String): String = withContext(Dispatchers.IO) {
    val scaled = if (bitmap.width > 1600 || bitmap.height > 1600) {
        val ratio = minOf(1600f / bitmap.width, 1600f / bitmap.height)
        Bitmap.createScaledBitmap(bitmap, (bitmap.width * ratio).toInt(), (bitmap.height * ratio).toInt(), true)
    } else bitmap
    val bytes = java.io.ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray()
    val dataUrl = "data:image/jpeg;base64," + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    val content = JSONArray()
        .put(JSONObject().put("type", "input_text").put("text", "You are JARVIS, a visual research assistant. Identify the subject cautiously, then use web search to verify and research it. Explain what it is, evidence and useful details, specifications or price if relevant, caveats, and practical next steps. Cite source URLs. User request: " + prompt))
        .put(JSONObject().put("type", "input_image").put("image_url", dataUrl).put("detail", "high"))
    val input = JSONArray().put(JSONObject().put("role", "user").put("content", content))
    val tools = JSONArray().put(JSONObject().put("type", "web_search"))
    val payload = JSONObject().put("model", "gpt-5.4").put("tools", tools).put("tool_choice", "required").put("input", input).toString()
    val request = Request.Builder().url("https://api.openai.com/v1/responses").header("Authorization", "Bearer " + key)
        .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType())).build()
    aiClient.newCall(request).execute().use { response ->
        val raw = response.body?.string().orEmpty()
        if (!response.isSuccessful) throw IllegalStateException("API HTTP " + response.code + ": " + raw.take(350))
        val output = JSONObject(raw).optJSONArray("output") ?: JSONArray()
        val answers = mutableListOf<String>()
        val urls = linkedSetOf<String>()
        for (i in 0 until output.length()) {
            val item = output.optJSONObject(i) ?: continue
            if (item.optString("type") != "message") continue
            val parts = item.optJSONArray("content") ?: continue
            for (j in 0 until parts.length()) {
                val part = parts.optJSONObject(j) ?: continue
                if (part.optString("type") == "output_text") {
                    answers.add(part.optString("text"))
                    val annotations = part.optJSONArray("annotations") ?: JSONArray()
                    for (k in 0 until annotations.length()) {
                        val ann = annotations.optJSONObject(k) ?: continue
                        if (ann.optString("type") == "url_citation") {
                            val url = ann.optString("url")
                            if (url.startsWith("https://") || url.startsWith("http://")) urls.add("- " + ann.optString("title", url) + ": " + url)
                        }
                    }
                }
            }
        }
        val answer = answers.joinToString("\n\n").trim()
        if (answer.isBlank()) throw IllegalStateException("No research text was returned.")
        if (urls.isNotEmpty()) answer + "\n\nSources:\n" + urls.joinToString("\n") else answer
    }
}
