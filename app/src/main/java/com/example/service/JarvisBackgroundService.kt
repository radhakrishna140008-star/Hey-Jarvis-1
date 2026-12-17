package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.JarvisAssistantRuntime
import com.example.MainActivity
import com.example.R
import com.example.ai.configureAppCheck
import com.example.ui.AiProcessingState
import com.example.voice.VoiceStatus
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class JarvisBackgroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var runtime: JarvisAssistantRuntime
    private var observerStarted = false

    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.getApps(this).isEmpty()) {
            configureAppCheck(this, null)
        }
        runtime = JarvisAssistantRuntime.getInstance(this)
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                runtime.markBackgroundServiceRunning(false)
                runtime.setBackgroundModeEnabled(false)
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_TALK_NOW -> {
                if (hasRecordAudioPermission()) {
                    promoteForeground()
                    runtime.voiceController.startSingleShotListening()
                } else {
                    stopSelf()
                    return START_NOT_STICKY
                }
            }

            else -> {
                if (!hasRecordAudioPermission()) {
                    Log.w(TAG, "Cannot start microphone foreground service without RECORD_AUDIO permission")
                    stopSelf()
                    return START_NOT_STICKY
                }
                promoteForeground()
                runtime.markBackgroundServiceRunning(true)
                runtime.voiceController.setWakeStandby(true)
                startNotificationStateObserver()
            }
        }
        return START_STICKY
    }

    private fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun promoteForeground() {
        val notification = buildNotification(
            assistantName = runtime.userPreferences.value.assistantName,
            callerName = runtime.userPreferences.value.userAddressName,
            voiceStatus = runtime.uiState.value.voiceStatus,
            thinking = runtime.uiState.value.processingState is AiProcessingState.Thinking
        )
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
    }

    private fun startNotificationStateObserver() {
        if (observerStarted) return
        observerStarted = true
        serviceScope.launch {
            combine(runtime.userPreferences, runtime.uiState) { prefs, ui ->
                Triple(prefs.assistantName, prefs.userAddressName, ui)
            }.collect { (botName, callerName, ui) ->
                val nm = getSystemService(NotificationManager::class.java)
                nm?.notify(
                    NOTIFICATION_ID,
                    buildNotification(
                        assistantName = botName,
                        callerName = callerName,
                        voiceStatus = ui.voiceStatus,
                        thinking = ui.processingState is AiProcessingState.Thinking
                    )
                )
            }
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "JARVIS Background Voice",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps your friendly assistant ready in the background for voice commands"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(
        assistantName: String,
        callerName: String,
        voiceStatus: VoiceStatus,
        thinking: Boolean
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val talkIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, JarvisBackgroundService::class.java).apply { action = ACTION_TALK_NOW },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, JarvisBackgroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusText = when {
            thinking -> "Thinking for you, $callerName..."
            voiceStatus == VoiceStatus.SPEAKING -> "$assistantName is talking with you"
            voiceStatus == VoiceStatus.LISTENING -> "Listening to you..."
            else -> "Ready in background • Say \"Hey $assistantName\""
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$assistantName • Background Companion")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, "Talk Now", talkIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    override fun onDestroy() {
        runtime.markBackgroundServiceRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "JarvisBgService"
        private const val CHANNEL_ID = "jarvis_background_channel"
        private const val NOTIFICATION_ID = 7071
        const val ACTION_START = "com.example.service.ACTION_START"
        const val ACTION_TALK_NOW = "com.example.service.ACTION_TALK_NOW"
        const val ACTION_STOP = "com.example.service.ACTION_STOP"

        fun start(context: Context) {
            val intent = Intent(context, JarvisBackgroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, JarvisBackgroundService::class.java))
        }
    }
}
