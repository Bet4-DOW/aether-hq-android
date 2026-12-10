package com.aetherhq.companion

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat

/**
 * 24/7 Background Foreground Service:
 * - Listens even when the phone screen is LOCKED
 * - Uses EXTRA_PREFER_OFFLINE so wake-word detection works even WITHOUT internet (once Arabic/English offline voice pack is downloaded in Android Settings)
 * - Launches VoiceOverlayActivity directly above the lock screen with the living Siri Wave Orb
 */
class AetherWakeWordForegroundService : Service() {
    private var recognizer: SpeechRecognizer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastTriggerMs = 0L

    private val targetRules: List<Pair<String, List<String>>> = listOf(
        "meeting" to listOf("ميتينج", "ميتنج", "اجتماع", "تجمعوا", "اتجمعوا", "اجمع الفريق", "boardroom", "meeting"),
        "study" to listOf("أثينا", "اثينا", "اتينا", "athena"),
        "notebook" to listOf("سيج", "نوتبوك", "sage"),
        "ops" to listOf("كرونوس", "chronos"),
        "analytics" to listOf("فيكتور", "vector"),
        "research" to listOf("أطلس", "اطلس", "atlas"),
        "focus" to listOf("بالس", "pulse"),
        "ceo" to listOf("نوفا", "جوفا", "nova", "jova")
    )

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        acquirePartialWakeLock()
        mainHandler.post { startListeningLoop() }
    }

    private fun startForegroundNotification() {
        val channelId = "aether_wake_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "Aether HQ 24/7 Voice Standby", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        val notif = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Aether HQ — نوفا والفريق جاهزين 24/7")
            .setContentText("نادِ والهاتف مقفول: يا نوفا، يا أثينا، يا سيج، أو اعملوا ميتينج...")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
        startForeground(1001, notif)
    }

    private fun acquirePartialWakeLock() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AetherHQ::VoiceWakeLock")
        wakeLock?.acquire(12 * 60 * 60 * 1000L)
    }

    private fun startListeningLoop() {
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                handleSpeechBundle(results)
                restartSoon()
            }
            override fun onPartialResults(partialResults: Bundle?) {
                handleSpeechBundle(partialResults)
            }
            override fun onError(error: Int) = restartSoon()
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        recognizer?.startListening(intent)
    }

    private fun handleSpeechBundle(bundle: Bundle?) {
        val heard = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.joinToString(" ")?.lowercase() ?: return
        val now = System.currentTimeMillis()
        if (now - lastTriggerMs < 4000L) return

        for ((target, patterns) in targetRules) {
            if (patterns.any { heard.contains(it) }) {
                lastTriggerMs = now
                launchLockScreenOrb(target)
                return
            }
        }
    }

    private fun launchLockScreenOrb(target: String) {
        val intent = Intent(this, VoiceOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("voiceTarget", target)
        }
        startActivity(intent)
    }

    private fun restartSoon() {
        mainHandler.postDelayed({ startListeningLoop() }, 650)
    }

    override fun onDestroy() {
        recognizer?.destroy()
        if (wakeLock?.isHeld == true) wakeLock?.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
