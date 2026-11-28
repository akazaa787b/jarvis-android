package com.jarvis.assistant

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import com.google.android.gms.tasks.Task
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import android.graphics.Bitmap

private data class JarvisNote(val id: String, val title: String, val body: String)
private data class JarvisReminder(val id: String, val title: String, val triggerAt: Long)

@Composable
internal fun DailyBriefingPanel() {
    val context = LocalContext.current
    var refresh by remember { mutableStateOf(0) }
    val today = java.text.DateFormat.getDateInstance(java.text.DateFormat.FULL).format(java.util.Date())
    val reminderArray = remember(refresh) {
        val raw = context.getSharedPreferences("jarvis_workspace", Context.MODE_PRIVATE).getString("reminders", "[]") ?: "[]"
        try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
    }
    val taskArray = remember(refresh) {
        val raw = context.getSharedPreferences("jarvis_tasks", Context.MODE_PRIVATE).getString("task_list", "[]") ?: "[]"
        try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
    }
    val notesArray = remember(refresh) {
        val raw = context.getSharedPreferences("jarvis_workspace", Context.MODE_PRIVATE).getString("notes", "[]") ?: "[]"
        try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
    }
    val now = System.currentTimeMillis()
    val upcoming = (0 until reminderArray.length()).mapNotNull { reminderArray.optJSONObject(it) }
        .filter { it.optLong("trigger_at") >= now }
        .sortedBy { it.optLong("trigger_at") }.take(5)
    val activeTasks = (0 until taskArray.length()).mapNotNull { taskArray.optJSONObject(it) }
        .filter { task ->
            val steps = task.optJSONArray("steps") ?: JSONArray()
            (0 until steps.length()).any { !steps.optJSONObject(it)?.optBoolean("done", false).orFalse() }
        }.take(5)
    val latestNotes = (0 until notesArray.length()).mapNotNull { notesArray.optJSONObject(it) }.take(3)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("JARVIS daily briefing", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { refresh++ }) { Text("Refresh") }
            }
            Text(today, style = MaterialTheme.typography.bodySmall)
            Text("Upcoming reminders", fontWeight = FontWeight.Bold)
            if (upcoming.isEmpty()) Text("No upcoming reminders.", style = MaterialTheme.typography.bodySmall)
            upcoming.forEach {
                Text("• ${it.optString("title")} — ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it.optLong("trigger_at")))}", style = MaterialTheme.typography.bodySmall)
            }
            Text("Open tasks", fontWeight = FontWeight.Bold)
            if (activeTasks.isEmpty()) Text("No open tasks. You're clear.", style = MaterialTheme.typography.bodySmall)
            activeTasks.forEach { task ->
                val steps = task.optJSONArray("steps") ?: JSONArray()
                val done = (0 until steps.length()).count { steps.optJSONObject(it)?.optBoolean("done", false) == true }
                Text("• ${task.optString("title")} — $done/${steps.length()} steps", style = MaterialTheme.typography.bodySmall)
            }
            Text("Recent notes", fontWeight = FontWeight.Bold)
            if (latestNotes.isEmpty()) Text("No saved notes.", style = MaterialTheme.typography.bodySmall)
            latestNotes.forEach { Text("• ${it.optString("title")}: ${it.optString("body").take(100)}", style = MaterialTheme.typography.bodySmall) }
            Text("This briefing is generated locally from your saved JARVIS data; nothing is uploaded.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun Boolean?.orFalse(): Boolean = this ?: false

@Composable
internal fun PersonalWorkspacePanel() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("jarvis_workspace", Context.MODE_PRIVATE) }
    var notes by remember { mutableStateOf(readNotes(prefs.getString("notes", "[]") ?: "[]")) }
    var reminders by remember { mutableStateOf(readReminders(prefs.getString("reminders", "[]") ?: "[]")) }
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }
    var reminderTitle by remember { mutableStateOf("") }
    var reminderMinutes by remember { mutableStateOf("30") }
    var message by remember { mutableStateOf("Notes and reminders are saved on this phone.") }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        message = if (granted) "Notification permission granted. You can schedule reminders." else "Notifications are disabled. Enable them in Android settings to see reminder alerts."
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text("Notes & reminders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(noteTitle, { noteTitle = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Note title") }, singleLine = true)
        OutlinedTextField(noteBody, { noteBody = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Write a note") }, minLines = 2)
        Button(enabled = noteTitle.isNotBlank() || noteBody.isNotBlank(), onClick = {
            val note = JarvisNote(UUID.randomUUID().toString(), noteTitle.ifBlank { "Quick note" }.take(100), noteBody.trim())
            notes = (listOf(note) + notes).take(100)
            prefs.edit().putString("notes", writeNotes(notes)).apply()
            noteTitle = ""; noteBody = ""; message = "Note saved on this phone."
        }, modifier = Modifier.fillMaxWidth()) { Text("Save note") }
        notes.take(10).forEach { note ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(note.title, fontWeight = FontWeight.Bold)
                    Text(note.body, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        notes = notes.filterNot { it.id == note.id }
                        prefs.edit().putString("notes", writeNotes(notes)).apply()
                        message = "Note deleted."
                    }) { Text("Delete note") }
                }
            }
        }
        Text("Reminder", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        OutlinedTextField(reminderTitle, { reminderTitle = it }, modifier = Modifier.fillMaxWidth(), label = { Text("What should I remind you about?") }, singleLine = true)
        OutlinedTextField(reminderMinutes, { reminderMinutes = it.filter(Char::isDigit).take(6) }, modifier = Modifier.fillMaxWidth(), label = { Text("Remind me in how many minutes?") }, singleLine = true)
        Button(enabled = reminderTitle.isNotBlank() && (reminderMinutes.toLongOrNull() ?: 0L) > 0L, onClick = {
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            val minutes = (reminderMinutes.toLongOrNull() ?: 0L).coerceIn(1L, 525600L)
            val item = JarvisReminder(UUID.randomUUID().toString(), reminderTitle.trim().take(160), System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(minutes))
            scheduleJarvisReminder(context, item)
            reminders = (reminders + item).take(100)
            prefs.edit().putString("reminders", writeReminders(reminders)).apply()
            reminderTitle = ""; message = "Reminder scheduled for about $minutes minute(s) from now."
        }, modifier = Modifier.fillMaxWidth()) { Text("Schedule reminder") }
        reminders.sortedBy { it.triggerAt }.take(10).forEach { item ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    Text(item.title, fontWeight = FontWeight.Bold)
                    Text("Due: ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(item.triggerAt))}", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        cancelJarvisReminder(context, item.id)
                        reminders = reminders.filterNot { it.id == item.id }
                        prefs.edit().putString("reminders", writeReminders(reminders)).apply()
                        message = "Reminder cancelled."
                    }) { Text("Cancel reminder") }
                }
            }
        }
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Reminders use Android notifications. Check notification permission and battery settings if alerts are delayed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun AppLauncherPanel() {
    val context = LocalContext.current
    val apps = remember {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.loadLabel(context.packageManager).toString().lowercase() }
            .take(60)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text("Open installed apps", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("JARVIS can launch apps installed on your phone. Actions inside third-party apps remain subject to their own controls and permissions.", style = MaterialTheme.typography.bodySmall)
        apps.forEach { info ->
            val label = info.loadLabel(context.packageManager).toString()
            OutlinedButton(onClick = {
                val launch = context.packageManager.getLaunchIntentForPackage(info.packageName)
                if (launch != null) context.startActivity(launch) else android.widget.Toast.makeText(context, "App cannot be opened.", android.widget.Toast.LENGTH_SHORT).show()
            }, modifier = Modifier.fillMaxWidth()) { Text(label) }
        }
        if (apps.isEmpty()) Text("No launchable apps were found.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun OcrPanel() {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var extracted by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Choose a screenshot or photo. Latin and Bengali OCR are available offline after the Bengali model is downloaded once.") }
    var processing by remember { mutableStateOf(false) }
    var language by remember { mutableStateOf("eng") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            processing = true
            status = "Reading image text…"
            scope.launch {
                try {
                    val image = InputImage.fromFilePath(context, uri)
                    if (language == "eng") {
                        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                        try {
                            val result = withContext(Dispatchers.IO) { recognizer.process(image).awaitJarvisTask() }
                            extracted = result.text
                        } finally { recognizer.close() }
                    } else {
                        val bitmap = withContext(Dispatchers.IO) {
                            context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) }
                                ?: throw IllegalStateException("Could not read selected image")
                        }
                        extracted = runBengaliOcr(context, bitmap)
                    }
                    status = if (extracted.isBlank()) "No readable text found in this image." else "Text extraction complete. Processing happened on this phone."
                } catch (error: Exception) {
                    status = "OCR failed: ${error.message ?: "unknown error"}"
                } finally { processing = false }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text("Screenshot & photo text recognition", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("Choose Latin (Google ML Kit) or Bengali + English (Tesseract). Images and OCR text stay on the phone unless you separately share them.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { language = "eng" }, modifier = Modifier.weight(1f)) { Text(if (language == "eng") "✓ English / Latin" else "English / Latin") }
            OutlinedButton(onClick = { language = "ben+eng" }, modifier = Modifier.weight(1f)) { Text(if (language == "ben+eng") "✓ বাংলা + English" else "বাংলা + English") }
        }
        Button(enabled = !processing, onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (processing) "Reading…" else "Choose image for OCR")
        }
        Text(status, style = MaterialTheme.typography.bodySmall)
        if (extracted.isNotBlank()) {
            OutlinedTextField(extracted, { extracted = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Recognized text (editable)") }, minLines = 4)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("JARVIS OCR", extracted))
                    status = "Recognized text copied."
                }, modifier = Modifier.weight(1f)) { Text("Copy text") }
                TextButton(onClick = { extracted = ""; status = "Choose another image." }) { Text("Clear") }
            }
        }
    }
}

private suspend fun runBengaliOcr(context: Context, bitmap: Bitmap): String = withContext(Dispatchers.IO) {
    val base = File(context.filesDir, "tesseract")
    val tessdata = File(base, "tessdata")
    if (!tessdata.exists()) tessdata.mkdirs()
    ensureTessModel(File(tessdata, "ben.traineddata"), "ben.traineddata", "7e9054d1de309714009a85555f5276168d41af9c", 855841L)
    ensureTessModel(File(tessdata, "eng.traineddata"), "eng.traineddata", "bbef4675053b5b468cdb477053e28b1c698ba08e", 4113088L)
    val api = com.googlecode.tesseract.android.TessBaseAPI()
    try {
        check(api.init(base.absolutePath, "ben+eng")) { "Tesseract could not initialize Bengali + English language data" }
        api.setImage(bitmap)
        api.getUTF8Text().orEmpty()
    } finally { api.recycle() }
}

private fun ensureTessModel(target: File, fileName: String, expectedGitBlob: String, expectedSize: Long) {
    if (target.exists() && target.length() == expectedSize && gitBlobSha1(target) == expectedGitBlob) return
    val url = URL("https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/87416418657359cb625c412a48b6e1d6d41c29bd/" + fileName)
    val connection = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 30000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "JARVIS-Android")
    }
    val temp = File(target.parentFile, fileName + ".download")
    try {
        connection.connect()
        check(connection.responseCode in 200..299) { "Model download failed (HTTP ${connection.responseCode})" }
        connection.inputStream.use { input ->
            temp.outputStream().use { output ->
                val buffer = ByteArray(32 * 1024)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    check(total <= expectedSize) { "Unexpected model size" }
                    output.write(buffer, 0, count)
                }
            }
        }
        check(temp.length() == expectedSize && gitBlobSha1(temp) == expectedGitBlob) { "Downloaded OCR model failed integrity verification" }
        if (target.exists()) target.delete()
        check(temp.renameTo(target)) { "Could not install OCR language data" }
    } finally {
        connection.disconnect()
        if (temp.exists()) temp.delete()
    }
}

private fun gitBlobSha1(file: File): String {
    val digest = MessageDigest.getInstance("SHA-1")
    digest.update(("blob ${file.length()}\\u0000").toByteArray(Charsets.UTF_8))
    file.inputStream().use { input ->
        val buffer = ByteArray(32 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

class JarvisReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: "JARVIS reminder"
        val id = intent.getStringExtra("reminder_id") ?: "default"
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = "jarvis_reminders"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(channel, "JARVIS reminders", NotificationManager.IMPORTANCE_HIGH))
        }
        val open = PendingIntent.getActivity(context, 9001, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("JARVIS reminder")
            .setContentText(title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(title))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        manager.notify(id.hashCode(), notification)
    }
}

private fun scheduleJarvisReminder(context: Context, reminder: JarvisReminder) {
    val intent = Intent(context, JarvisReminderReceiver::class.java)
        .putExtra("title", reminder.title)
        .putExtra("reminder_id", reminder.id)
    val pending = PendingIntent.getBroadcast(context, reminder.id.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAt, pending)
}

private fun cancelJarvisReminder(context: Context, id: String) {
    val pending = PendingIntent.getBroadcast(context, id.hashCode(), Intent(context, JarvisReminderReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending)
}

private fun writeNotes(notes: List<JarvisNote>): String = JSONArray().apply {
    notes.forEach { put(JSONObject().put("id", it.id).put("title", it.title).put("body", it.body)) }
}.toString()

private fun readNotes(raw: String): List<JarvisNote> = try {
    val a = JSONArray(raw)
    (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { JarvisNote(it.optString("id"), it.optString("title"), it.optString("body")) } }
} catch (_: Exception) { emptyList() }

private fun writeReminders(items: List<JarvisReminder>): String = JSONArray().apply {
    items.forEach { put(JSONObject().put("id", it.id).put("title", it.title).put("trigger_at", it.triggerAt)) }
}.toString()

private fun readReminders(raw: String): List<JarvisReminder> = try {
    val a = JSONArray(raw)
    (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { JarvisReminder(it.optString("id"), it.optString("title"), it.optLong("trigger_at")) } }
} catch (_: Exception) { emptyList() }

internal fun appendJarvisHistory(context: Context, category: String, detail: String, success: Boolean) {
    val prefs = context.getSharedPreferences("jarvis_activity", Context.MODE_PRIVATE)
    val old = try { JSONArray(prefs.getString("events", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
    val next = JSONArray()
    next.put(JSONObject().put("time", System.currentTimeMillis()).put("category", category).put("detail", detail.take(240)).put("success", success))
    for (i in 0 until minOf(old.length(), 99)) next.put(old.getJSONObject(i))
    prefs.edit().putString("events", next.toString()).apply()
}

@Composable
internal fun ActivityHistoryPanel() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("jarvis_activity", Context.MODE_PRIVATE) }
    var events by remember { mutableStateOf(readActivityEvents(prefs.getString("events", "[]") ?: "[]")) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text("Task & activity history", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (events.isEmpty()) Text("No recorded activity yet.", style = MaterialTheme.typography.bodySmall)
        events.take(20).forEach { event ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    Text((if (event.success) "✓ " else "⚠ ") + event.category, fontWeight = FontWeight.Bold)
                    Text(event.detail, style = MaterialTheme.typography.bodySmall)
                    Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(event.time)), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        TextButton(onClick = {
            prefs.edit().remove("events").apply()
            events = emptyList()
        }) { Text("Clear activity history") }
    }
}

private data class JarvisActivityEvent(val time: Long, val category: String, val detail: String, val success: Boolean)
private fun readActivityEvents(raw: String): List<JarvisActivityEvent> = try {
    val array = JSONArray(raw)
    (0 until array.length()).mapNotNull { i ->
        array.optJSONObject(i)?.let { JarvisActivityEvent(it.optLong("time"), it.optString("category"), it.optString("detail"), it.optBoolean("success")) }
    }
} catch (_: Exception) { emptyList() }

class JarvisBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val raw = context.getSharedPreferences("jarvis_workspace", Context.MODE_PRIVATE).getString("reminders", "[]") ?: "[]"
        val items = readReminders(raw)
        val now = System.currentTimeMillis()
        items.filter { it.triggerAt > now }.forEach { scheduleJarvisReminder(context, it) }
    }
}


private suspend fun <T> Task<T>.awaitJarvisTask(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { value -> if (continuation.isActive) continuation.resume(value) }
    addOnFailureListener { error -> if (continuation.isActive) continuation.resumeWithException(error) }
    addOnCanceledListener { if (continuation.isActive) continuation.cancel() }
}
