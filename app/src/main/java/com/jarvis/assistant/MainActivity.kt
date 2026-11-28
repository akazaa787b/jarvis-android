package com.jarvis.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.compose.setContent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { JarvisScreen() }
    }
}

private data class ContactMatch(val name: String, val phone: String)
private data class PendingAction(val title: String, val description: String, val run: () -> String)

@Composable
private fun JarvisScreen() {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Ready. Tap the microphone and speak a command.") }
    var lastCommand by remember { mutableStateOf("—") }
    var bangla by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<PendingAction?>(null) }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        status = if (granted) "Contacts permission granted. Please repeat your call or WhatsApp command."
        else "Contacts permission is needed to find a saved contact."
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            lastCommand = spoken
            status = handleCommand(
                context = context,
                raw = spoken,
                bangla = bangla,
                torchCallback = { torchOn = it },
                requestAction = { pendingAction = it },
                requestContactsPermission = { contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS) }
            )
        } else {
            status = "I didn't catch that. Please try again."
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        status = if (granted) "Microphone permission granted. Tap the microphone to speak."
        else "Microphone permission is needed for voice commands."
    }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(24.dp))
                Text("J.A.R.V.I.S.", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text("Personal Android Assistant", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(28.dp))
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Text("STATUS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        Text(status, style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(14.dp))
                        Text("LAST COMMAND", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(lastCommand)
                    }
                }
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (bangla) "bn-BD" else Locale.getDefault().toLanguageTag())
                                putExtra(RecognizerIntent.EXTRA_PROMPT, if (bangla) "JARVIS-কে নির্দেশ দিন" else "Speak a JARVIS command")
                            }
                            try { speechLauncher.launch(intent) }
                            catch (_: Exception) { status = "Speech recognition isn't available on this phone right now." }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(58.dp)
                ) { Text("🎙  Speak to JARVIS") }

                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Voice language: ")
                    FilterChip(selected = !bangla, onClick = { bangla = false }, label = { Text("English") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = bangla, onClick = { bangla = true }, label = { Text("বাংলা") })
                }
                Spacer(Modifier.height(20.dp))
                Text("Quick controls", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { status = setBrightness(context, 70) }, modifier = Modifier.weight(1f)) { Text("Brightness 70%") }
                    OutlinedButton(onClick = { status = adjustVolume(context, false) }, modifier = Modifier.weight(1f)) { Text("Volume −") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { status = adjustVolume(context, true) }, modifier = Modifier.weight(1f)) { Text("Volume +") }
                    OutlinedButton(onClick = {
                        val newState = !torchOn
                        status = setTorch(context, newState)
                        torchOn = newState
                    }, modifier = Modifier.weight(1f)) { Text(if (torchOn) "Flash off" else "Flash on") }
                }
                OutlinedButton(onClick = { status = openSoundSettings(context) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Open sound settings")
                }
                OutlinedButton(onClick = { status = openBrightnessPermission(context) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Allow brightness control")
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    "Try: “Call Alex” or “WhatsApp Alex message I'll be late”. JARVIS will ask before opening the phone or WhatsApp app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    pendingAction?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            title = { Text(action.title) },
            text = { Text(action.description) },
            confirmButton = {
                TextButton(onClick = {
                    pendingAction = null
                    status = action.run()
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingAction = null
                    status = "Cancelled. Nothing was opened."
                }) { Text("Cancel") }
            }
        )
    }
}

private fun handleCommand(
    context: Context,
    raw: String,
    bangla: Boolean,
    torchCallback: (Boolean) -> Unit,
    requestAction: (PendingAction) -> Unit,
    requestContactsPermission: () -> Unit
): String {
    val c = raw.trim().lowercase(Locale.ROOT)
    when {
        c.startsWith("call ") || c.startsWith("phone ") || c.startsWith("dial ") -> {
            val name = raw.trim().substringAfter(' ').trim()
            if (name.isBlank()) return "Please say the saved contact's name, for example: Call Alex."
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                requestContactsPermission()
                return "Please allow contacts access, then repeat your command."
            }
            val match = findContact(context, name) ?: return "I couldn't find a saved contact matching $name. Check the contact name and try again."
            requestAction(PendingAction(
                title = "Confirm phone call",
                description = "Open the phone dialer for ${match.name} at ${match.phone}? You can review and tap Call in the dialer.",
                run = { openDialer(context, match.phone) }
            ))
            return "Please confirm the call to ${match.name}."
        }
        c.startsWith("whatsapp ") || c.startsWith("send whatsapp to ") -> {
            val payload = if (c.startsWith("send whatsapp to ")) raw.trim().substring(17).trim() else raw.trim().substring(9).trim()
            val marker = Regex("\\s+message\\s+", RegexOption.IGNORE_CASE).find(payload)
                ?: return "Say: WhatsApp Alex message Hello, how are you?"
            val name = payload.substring(0, marker.range.first).trim()
            val message = payload.substring(marker.range.last + 1).trim()
            if (name.isBlank() || message.isBlank()) return "Please include both a contact name and message."
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                requestContactsPermission()
                return "Please allow contacts access, then repeat your WhatsApp command."
            }
            val match = findContact(context, name) ?: return "I couldn't find a saved contact matching $name."
            requestAction(PendingAction(
                title = "Confirm WhatsApp message",
                description = "Open WhatsApp chat for ${match.name} (${match.phone}) with this message:\n\n$message\n\nYou will still need to tap Send in WhatsApp.",
                run = { openWhatsApp(context, match.phone, message) }
            ))
            return "Please review and confirm the WhatsApp message to ${match.name}."
        }
    }

    return when {
        listOf("increase brightness", "brightness up", "উজ্জ্বলতা বাড়াও", "ব্রাইটনেস বাড়াও").any { c.contains(it) } -> setBrightness(context, 80)
        listOf("decrease brightness", "brightness down", "উজ্জ্বলতা কমাও", "ব্রাইটনেস কমাও").any { c.contains(it) } -> setBrightness(context, 30)
        listOf("increase volume", "volume up", "ভলিউম বাড়াও", "শব্দ বাড়াও").any { c.contains(it) } -> adjustVolume(context, true)
        listOf("decrease volume", "volume down", "ভলিউম কমাও", "শব্দ কমাও").any { c.contains(it) } -> adjustVolume(context, false)
        listOf("turn on flash", "flashlight on", "torch on", "ফ্ল্যাশ জ্বালাও", "টর্চ জ্বালাও").any { c.contains(it) } -> {
            torchCallback(true); setTorch(context, true)
        }
        listOf("turn off flash", "flashlight off", "torch off", "ফ্ল্যাশ বন্ধ", "টর্চ বন্ধ").any { c.contains(it) } -> {
            torchCallback(false); setTorch(context, false)
        }
        listOf("silent mode", "turn on silent", "সাইলেন্ট মোড চালু", "নীরব মোড চালু").any { c.contains(it) } -> openSoundSettings(context)
        listOf("wifi", "wi-fi", "ওয়াইফাই").any { c.contains(it) } -> openPanel(context, "android.settings.panel.action.INTERNET_CONNECTIVITY")
        else -> "I heard: \"$raw\". This command isn't supported yet."
    }
}

private fun findContact(context: Context, spokenName: String): ContactMatch? {
    val requested = spokenName.trim().lowercase(Locale.ROOT)
    val matches = mutableListOf<ContactMatch>()
    val cursor: Cursor? = context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        ),
        null, null,
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
    )
    cursor?.use {
        val nameIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
        val numberIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
        while (it.moveToNext()) {
            val name = it.getString(nameIndex) ?: continue
            val number = it.getString(numberIndex) ?: continue
            if (name.lowercase(Locale.ROOT).contains(requested)) matches.add(ContactMatch(name, number))
        }
    }
    val unique = matches.distinctBy { it.phone }
    return if (unique.size == 1) unique.first() else null
}

private fun openDialer(context: Context, phone: String): String {
    return try {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(phone)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "Opened the dialer. Review the number and tap Call when ready."
    } catch (_: Exception) { "Couldn't open the phone dialer." }
}

private fun openWhatsApp(context: Context, phone: String, message: String): String {
    val digits = phone.filter { it.isDigit() || it == '+' }.replace("+", "")
    if (digits.isBlank()) return "The saved phone number is invalid."
    return try {
        val uri = Uri.parse("https://wa.me/$digits?text=${Uri.encode(message)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        "Opened WhatsApp with your message. Review it and tap Send yourself."
    } catch (_: Exception) { "Couldn't open WhatsApp. Make sure it is installed." }
}

private fun setBrightness(context: Context, percent: Int): String {
    if (!Settings.System.canWrite(context)) {
        val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return "Please allow JARVIS to modify system settings, then repeat the brightness command."
    }
    return try {
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (255 * percent / 100))
        "Brightness set to about $percent%."
    } catch (_: Exception) { "Couldn't change brightness. Please check system settings permission." }
}

private fun adjustVolume(context: Context, up: Boolean): String {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
    return if (up) "Media volume increased." else "Media volume decreased."
}

private fun setTorch(context: Context, enabled: Boolean): String {
    return try {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraId = manager.cameraIdList.firstOrNull {
            manager.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return "No available flashlight was found."
        manager.setTorchMode(cameraId, enabled)
        if (enabled) "Flashlight turned on." else "Flashlight turned off."
    } catch (_: Exception) { "Couldn't control the flashlight. Check camera permission and try again." }
}

private fun openSoundSettings(context: Context): String {
    return try {
        context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "Opened sound settings. Silent mode may require a manual tap on this Android version."
    } catch (_: Exception) { "Couldn't open sound settings." }
}

private fun openBrightnessPermission(context: Context): String {
    return try {
        context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "Opened the permission page. Enable 'Allow modifying system settings'."
    } catch (_: Exception) { "Couldn't open the permission page." }
}

private fun openPanel(context: Context, action: String): String {
    return try {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "Opened the connectivity panel."
    } catch (_: Exception) { "Couldn't open that system panel." }
}
