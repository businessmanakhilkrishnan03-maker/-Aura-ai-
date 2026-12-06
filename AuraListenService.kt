package com.aura.assistant

import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.aura.assistant.data.Prefs
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Optional, user-started wake-word listener.
 *
 * Android has no public always-on hotword API for third-party apps, so this uses a
 * visible foreground service (microphone type, persistent notification) that repeatedly
 * runs the system speech recognizer and looks for the wake phrase in the transcript.
 * It is battery-hungry, may be throttled by the OS/OEM, and the system recognizer may
 * send audio to the recognition provider. Nothing is stored. Stop it any time from the
 * notification or Settings.
 */
class AuraListenService : Service() {

    internal val handler = Handler(Looper.getMainLooper())
    private var rec: SpeechRecognizer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            ServiceCompat.startForeground(
                this, NOTIF_ID, buildNotification(),
                if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
            )
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        running.value = true
        instance = this
        scheduleNext(0)
        return START_NOT_STICKY
    }

    private fun buildNotification() = NotificationCompat.Builder(this, AuraApp.CH_LISTEN)
        .setSmallIcon(android.R.drawable.ic_btn_speak_now)
        .setContentTitle("AURA is listening for \"${Prefs(this).wakeWord}\"")
        .setContentText("Microphone in use. Tap Stop to turn this off.")
        .setOngoing(true)
        .setContentIntent(
            PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        )
        .addAction(
            0, "Stop",
            PendingIntent.getService(
                this, 1, Intent(this, AuraListenService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()

    internal fun scheduleNext(delayMs: Long) {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ listenOnce() }, delayMs)
    }

    internal fun cancelRec() {
        handler.removeCallbacksAndMessages(null)
        rec?.destroy()
        rec = null
    }

    private fun listenOnce() {
        if (paused || !running.value) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            stopSelf()
            return
        }
        rec?.destroy()
        rec = SpeechRecognizer.createSpeechRecognizer(this).also { r ->
            r.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onError(error: Int) {
                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        stopSelf()
                        return
                    }
                    val quick = error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    scheduleNext(if (quick) 600 else 5000)
                }
                override fun onResults(results: Bundle?) {
                    val wake = Prefs(this@AuraListenService).wakeWord
                    val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    if (wake.isNotBlank() && heard.any { it.lowercase().contains(wake) }) postWakeNotification()
                    scheduleNext(1000)
                }
            })
            r.startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            )
        }
    }

    private fun postWakeNotification() {
        val open = PendingIntent.getActivity(
            this, 2,
            Intent(this, MainActivity::class.java)
                .putExtra("start_listening", true)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(this, AuraApp.CH_WAKE)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("AURA heard the wake word")
            .setContentText("Tap to start talking.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(this).notify(NOTIF_WAKE, n)
        } catch (e: SecurityException) {
            // notification permission not granted; nothing else we can do
        }
    }

    override fun onDestroy() {
        running.value = false
        instance = null
        handler.removeCallbacksAndMessages(null)
        rec?.destroy()
        rec = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.aura.assistant.STOP_LISTEN"
        private const val NOTIF_ID = 100
        private const val NOTIF_WAKE = 101

        val running = MutableStateFlow(false)
        @Volatile private var instance: AuraListenService? = null
        @Volatile private var paused = false

        /** Called when the in-app mic is used, so two recognizers never run at once. */
        fun pause() {
            paused = true
            instance?.let { s -> s.handler.post { s.cancelRec() } }
        }

        fun resume() {
            paused = false
            instance?.let { s -> s.handler.post { s.scheduleNext(800) } }
        }
    }
}
