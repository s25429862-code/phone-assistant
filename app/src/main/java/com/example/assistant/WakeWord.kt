package com.example.assistant

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService

/** Listens on the phone itself for "Jarvis". No audio leaves the phone here. */
class WakeWord(
    private val context: Context,
    private val speaking: () -> Boolean,
    private val heard: () -> Unit,
) : RecognitionListener {
    private val main = Handler(Looper.getMainLooper())
    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var service: SpeechService? = null
    private var pausedUntil = 0L
    private var closed = false

    // Once a second, start or stop listening to match the current state.
    private val check = object : Runnable {
        override fun run() {
            if (wanted()) start() else stop()
            main.postDelayed(this, 1000)
        }
    }

    init {
        StorageService.unpack(context, "model", "model",
            { loaded -> if (closed) loaded.close() else model = loaded },
            { e -> android.util.Log.e("Jarvis", "Wake word model failed", e) })
        main.post(check)
    }

    private fun wanted() =
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("wake", false) &&
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
            context.getSystemService(PowerManager::class.java).isInteractive && // Screen on only.
            SystemClock.uptimeMillis() >= pausedUntil && !VoiceActivity.open && !speaking()

    private fun start() {
        val loaded = model ?: return
        if (service != null) return
        try {
            val words = Recognizer(loaded, 16000f, "[\"hey jarvis\", \"jarvis\", \"[unk]\"]")
            recognizer = words
            service = SpeechService(words, 16000f).also { it.startListening(this) }
        } catch (e: Exception) {
            android.util.Log.e("Jarvis", "Could not listen", e)
            stop()
        }
    }

    private fun stop() {
        service?.let { it.stop(); it.shutdown() }
        service = null
        recognizer?.close()
        recognizer = null
    }

    fun pause(millis: Long) {
        pausedUntil = SystemClock.uptimeMillis() + millis
        stop()
    }

    fun close() {
        closed = true
        main.removeCallbacks(check)
        stop()
        model?.close()
        model = null
    }

    private fun detect(result: String?) {
        if (service != null && result?.contains("jarvis") == true) heard()
    }

    override fun onPartialResult(hypothesis: String?) = detect(hypothesis)
    override fun onResult(hypothesis: String?) = detect(hypothesis)
    override fun onFinalResult(hypothesis: String?) {}
    override fun onError(exception: Exception?) = stop()
    override fun onTimeout() = stop()
}
