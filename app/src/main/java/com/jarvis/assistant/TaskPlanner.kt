package com.jarvis.assistant

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

private data class JarvisTaskStep(val text: String, val done: Boolean = false)
private data class JarvisTask(
    val id: String,
    val title: String,
    val summary: String,
    val approvalNote: String,
    val steps: List<JarvisTaskStep>,
    val createdAt: Long
) {
    val completedCount: Int get() = steps.count { it.done }
    val isComplete: Boolean get() = steps.isNotEmpty() && completedCount == steps.size
}

private val plannerClient = OkHttpClient.Builder().callTimeout(60, TimeUnit.SECONDS).build()

@Composable
internal fun TaskPlannerPanel(apiKey: String, bangla: Boolean, onSpeak: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("jarvis_tasks", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var request by remember { mutableStateOf("") }
    var memory by remember { mutableStateOf(prefs.getString("personal_notes", "") ?: "") }
    var tasks by remember { mutableStateOf(loadJarvisTasks(prefs.getString("task_list", "[]") ?: "[]")) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Describe an outcome. JARVIS will turn it into an actionable checklist.") }
    var showMemory by remember { mutableStateOf(false) }

    fun persist(next: List<JarvisTask>) {
        tasks = next
        prefs.edit().putString("task_list", saveJarvisTasks(next)).apply()
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Task planner & memory", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("Turn a goal into steps, track progress, and keep your own notes between app sessions.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            value = request,
            onValueChange = { request = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (bangla) "JARVIS-কে কী করতে হবে?" else "What do you want to accomplish?") },
            minLines = 2
        )
        Button(
            enabled = apiKey.isNotBlank() && request.isNotBlank() && !busy,
            onClick = {
                val goal = request.trim()
                request = ""
                busy = true
                message = "JARVIS is planning the task…"
                scope.launch {
                    try {
                        val plan = createJarvisPlan(apiKey, goal, memory, bangla)
                        persist(listOf(plan) + tasks)
                        message = "Plan saved. Tick each step as you complete it."
                        onSpeak("I created a plan with ${plan.steps.size} steps: ${plan.title}")
                    } catch (e: Exception) {
                        message = "Could not create the plan: ${e.message ?: "check your connection and API key"}"
                    } finally {
                        busy = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (busy) "Planning…" else "Create task plan") }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = { showMemory = !showMemory }) {
            Text(if (showMemory) "Hide personal memory notes" else "Edit personal memory notes")
        }
        if (showMemory) {
            OutlinedTextField(
                value = memory,
                onValueChange = { memory = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Things JARVIS should consider in future plans") },
                minLines = 3,
                supportingText = { Text("Stored locally on this phone. Only sent to the AI when you ask it to create a plan. Avoid passwords or highly sensitive information.") }
            )
            Button(onClick = {
                prefs.edit().putString("personal_notes", memory.trim()).apply()
                message = "Personal memory notes saved on this phone."
            }, modifier = Modifier.fillMaxWidth()) { Text("Save memory notes") }
        }
        if (tasks.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("Your task list", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            tasks.forEach { task ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(task.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(task.summary, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "${task.completedCount} of ${task.steps.size} steps complete" + if (task.isComplete) " • Completed" else "",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (task.isComplete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        task.steps.forEachIndexed { index, step ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = step.done,
                                    onCheckedChange = { checked ->
                                        val updated = tasks.map { current ->
                                            if (current.id == task.id) current.copy(
                                                steps = current.steps.mapIndexed { stepIndex, old ->
                                                    if (stepIndex == index) old.copy(done = checked) else old
                                                }
                                            ) else current
                                        }
                                        persist(updated)
                                    }
                                )
                                Text(step.text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if (task.approvalNote.isNotBlank()) {
                            Text("Approval / caution: ${task.approvalNote}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                        }
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = { persist(tasks.filterNot { it.id == task.id }) }) { Text("Remove task") }
                        }
                    }
                }
            }
        } else {
            Text("No saved tasks yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            "Important: this release creates plans and tracks steps; it does not silently operate other apps or claim tasks are finished. Calls, messages, purchases, deletion and other sensitive actions still require your approval.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private suspend fun createJarvisPlan(key: String, goal: String, memory: String, bangla: Boolean): JarvisTask = withContext(Dispatchers.IO) {
    val language = if (bangla) "Bangla" else "English"
    val system = """You are JARVIS, a careful personal task planner. Reply in $language. Convert the user's goal into a practical checklist. Be realistic about what a phone assistant can and cannot do. Do not claim to have performed any action. Include 3 to 8 concise steps. Highlight approvals or risks for sending messages, calling, spending money, sharing private data, deleting files, or making irreversible changes. Return only a JSON object with exactly these keys: title (string), summary (string), approval_note (string), steps (array of strings)."""
    val user = "Personal context supplied by the user (may be empty):\n" + memory.take(3000) + "\n\nGoal:\n" + goal
    val messages = JSONArray()
        .put(JSONObject().put("role", "system").put("content", system))
        .put(JSONObject().put("role", "user").put("content", user))
    val payload = JSONObject()
        .put("model", "gpt-4o-mini")
        .put("messages", messages)
        .put("response_format", JSONObject().put("type", "json_object"))
        .toString()
    val request = Request.Builder()
        .url("https://api.openai.com/v1/chat/completions")
        .header("Authorization", "Bearer " + key)
        .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
        .build()
    plannerClient.newCall(request).execute().use { response ->
        val raw = response.body?.string().orEmpty()
        if (!response.isSuccessful) throw IllegalStateException("API returned HTTP ${response.code}")
        val content = JSONObject(raw).getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").getString("content")
        val json = JSONObject(content)
        val stepArray = json.optJSONArray("steps") ?: JSONArray()
        val steps = (0 until stepArray.length()).mapNotNull { stepArray.optString(it).trim().takeIf(String::isNotBlank) }
            .take(8).map { JarvisTaskStep(it) }
        if (steps.isEmpty()) throw IllegalStateException("The planner returned no usable steps.")
        JarvisTask(
            id = UUID.randomUUID().toString(),
            title = json.optString("title", goal).ifBlank { goal }.take(120),
            summary = json.optString("summary", "Task plan created from your request."),
            approvalNote = json.optString("approval_note", ""),
            steps = steps,
            createdAt = System.currentTimeMillis()
        )
    }
}

private fun saveJarvisTasks(tasks: List<JarvisTask>): String {
    val array = JSONArray()
    tasks.take(50).forEach { task ->
        val steps = JSONArray()
        task.steps.forEach { steps.put(JSONObject().put("text", it.text).put("done", it.done)) }
        array.put(JSONObject()
            .put("id", task.id)
            .put("title", task.title)
            .put("summary", task.summary)
            .put("approval_note", task.approvalNote)
            .put("steps", steps)
            .put("created_at", task.createdAt))
    }
    return array.toString()
}

private fun loadJarvisTasks(raw: String): List<JarvisTask> = try {
    val array = JSONArray(raw)
    (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        val stepsArray = item.optJSONArray("steps") ?: JSONArray()
        val steps = (0 until stepsArray.length()).mapNotNull { stepIndex ->
            val step = stepsArray.optJSONObject(stepIndex) ?: return@mapNotNull null
            step.optString("text").takeIf(String::isNotBlank)?.let { JarvisTaskStep(it, step.optBoolean("done")) }
        }
        JarvisTask(
            id = item.optString("id", UUID.randomUUID().toString()),
            title = item.optString("title", "Saved task"),
            summary = item.optString("summary", ""),
            approvalNote = item.optString("approval_note", ""),
            steps = steps,
            createdAt = item.optLong("created_at", 0L)
        )
    }
} catch (_: Exception) { emptyList() }
