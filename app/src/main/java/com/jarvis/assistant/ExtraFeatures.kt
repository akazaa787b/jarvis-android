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

private data class JarvisNote(val id: String, val title: String, val body: String)
private data class JarvisReminder(val id: String, val title: String, val triggerAt: Long)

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
    var extracted by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Choose a screenshot or photo to extract readable text.") }
    var processing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            processing = true
            status = "Reading image text…"
            try {
                val image = InputImage.fromFilePath(context, uri)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                recognizer.process(image)
                    .addOnSuccessListener { result ->
                        extracted = result.text
                        status = if (result.text.isBlank()) "No readable text found in this image." else "Text extraction complete."
                        processing = false
                        recognizer.close()
                    }
                    .addOnFailureListener { error ->
                        status = "OCR failed: ${error.message ?: "unknown error"}"
                        processing = false
                        recognizer.close()
                    }
            } catch (error: Exception) {
                status = "Could not open image: ${error.message ?: "unknown error"}"
                processing = false
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text("Screenshot & photo text recognition", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("Select an image from your gallery. Text recognition runs on-device using the Latin model; Bengali OCR is not included in this build.", style = MaterialTheme.typography.bodySmall)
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
