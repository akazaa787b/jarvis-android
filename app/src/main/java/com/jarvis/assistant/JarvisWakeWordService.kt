package com.jarvis.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.rementia.openwakeword.lib.WakeWordEngine
import com.rementia.openwakeword.lib.model.DetectionMode
import com.rementia.openwakeword.lib.model.WakeWordModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect

class JarvisWakeWordService : Service() {
    companion object {
        const val ACTION_WAKE_DETECTED = "com.jarvis.assistant.WAKE_DETECTED"
        private const val CHANNEL_ID = "jarvis_wake_word"
        private const val NOTIFICATION_ID = 7301
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var engine: WakeWordEngine? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "JARVIS wake word", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Visible while JARVIS is listening for its wake phrase."
                }
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "com.jarvis.assistant.STOP_WAKE_WORD") {
            stopSelf()
            return START_NOT_STICKY
        }
        val notification = notification("Listening for Hey JARVIS", "Microphone is active. Tap Stop to turn listening off.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        if (engine == null) {
            scope.launch {
                try {
                    val detector = WakeWordEngine(
                        applicationContext,
                        listOf(WakeWordModel("Hey JARVIS", "hey_jarvis_v0.1.onnx", 0.5f)),
                        DetectionMode.SINGLE_BEST,
                        5000L,
                        scope
                    )
                    engine = detector
                    launch {
                        detector.detections.collect {
                            detector.stop()
                            detector.release()
                            engine = null
                            getSharedPreferences("jarvis_private", MODE_PRIVATE).edit().putBoolean("wake_listening", false).apply()
                            sendBroadcast(Intent(ACTION_WAKE_DETECTED).setPackage(packageName))
                            val manager = getSystemService(NotificationManager::class.java)
                            manager.notify(NOTIFICATION_ID, notification("Hey JARVIS heard you", "Tap here to give your command."))
                            stopForeground(STOP_FOREGROUND_DETACH)
                            stopSelf()
                        }
                    }
                    detector.start()
                    getSharedPreferences("jarvis_private", MODE_PRIVATE).edit().putBoolean("wake_listening", true).apply()
                } catch (_: Exception) {
                    getSharedPreferences("jarvis_private", MODE_PRIVATE).edit().putBoolean("wake_listening", false).apply()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun notification(title: String, body: String): Notification {
        val open = Intent(this, MainActivity::class.java)
            .putExtra("wake_word_detected", true)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
        val openPending = PendingIntent.getActivity(this, 7302, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = Intent(this, JarvisWakeWordService::class.java).setAction("com.jarvis.assistant.STOP_WAKE_WORD")
        val stopPending = PendingIntent.getService(this, 7303, stop, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openPending)
            .setOngoing(title.startsWith("Listening"))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopPending)
            .build()
    }

    override fun onDestroy() {
        engine?.release()
        engine = null
        scope.cancel()
        getSharedPreferences("jarvis_private", MODE_PRIVATE).edit().putBoolean("wake_listening", false).apply()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
