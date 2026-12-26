package com.example.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** Jarvis's own listening panel. Hands the command to the service, or back to the app. */
class VoiceActivity : Activity(), RecognitionListener {
    companion object {
        /** Set this to get the words back as a result instead of running them. */
        const val RETURN_TEXT = "return_text"

        @Volatile var open = false
            private set
    }

    private var recognizer: SpeechRecognizer? = null
    private var asking = false
    private lateinit var mic: MicView
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        open = true
        AssistantService.instance?.releaseMic()
        showPanel()
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "No voice input app found.", Toast.LENGTH_LONG).show()
            finish()
        } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED) {
            listen()
        } else {
            asking = true
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
    }

    override fun onStart() {
        super.onStart()
        open = true
    }

    // Don't keep listening after you leave.
    override fun onStop() {
        super.onStop()
        if (!asking && !isChangingConfigurations) finish()
    }

    override fun onDestroy() {
        recognizer?.destroy()
        recognizer = null
        open = false
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(code: Int, names: Array<String>, results: IntArray) {
        asking = false
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) listen()
        else {
            Toast.makeText(this, "Jarvis needs the microphone to hear you.", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun showPanel() {
        val dp = resources.displayMetrics.density
        fun px(value: Int) = (value * dp).toInt()
        fun label(words: String, size: Float, colour: Int) = TextView(this).apply {
            text = words
            textSize = size
            setTextColor(colour)
            gravity = Gravity.CENTER
        }
        fun box(colour: Int, edge: Int, corner: Int) = GradientDrawable().apply {
            setColor(colour)
            setStroke(px(1), edge)
            cornerRadius = corner * dp
        }

        val title = label("JARVIS", 18f, Color.rgb(70, 215, 255)).apply { letterSpacing = 0.5f }
        val hello = label("At your service, sir", 14f, Color.rgb(150, 170, 190))
        mic = MicView(this).apply {
            contentDescription = "Listen again"
            setOnClickListener { if (!listening && !asking) listen() }
        }
        status = label("Listening…", 19f, Color.rgb(235, 245, 255))
        val cancel = label("Cancel", 15f, Color.rgb(190, 210, 225)).apply {
            background = box(Color.TRANSPARENT, Color.rgb(90, 120, 145), 24)
            setPadding(px(36), px(10), px(36), px(10))
            setOnClickListener { finish() }
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = box(Color.rgb(12, 18, 30), Color.rgb(40, 120, 160), 28)
            setPadding(px(20), px(20), px(20), px(20))
            isClickable = true // Taps on the panel must not close it.
            addView(title)
            addView(hello)
            addView(mic, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(status)
            addView(cancel, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                topMargin = px(14)
            })
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.argb(110, 0, 0, 0))
            setOnClickListener { finish() }
            addView(panel, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM).apply {
                setMargins(px(9), 0, px(9), px(24))
            })
        })
    }

    private fun listen() {
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).also {
            it.setRecognitionListener(this)
            it.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
        }
        status.text = "Listening…"
        mic.listening = true
    }

    private fun words(results: Bundle?) =
        results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

    private fun retry(message: String) {
        mic.listening = false
        status.text = message
    }

    override fun onRmsChanged(rmsdB: Float) {
        mic.level = ((rmsdB + 2) / 12).coerceIn(0f, 1f)
    }

    override fun onPartialResults(partialResults: Bundle?) {
        words(partialResults)?.takeIf { it.isNotBlank() }?.let { status.text = it }
    }

    override fun onResults(results: Bundle?) {
        val heard = words(results)
        if (heard.isNullOrBlank()) return retry("Tap the mic to try again")
        mic.listening = false
        if (intent.getBooleanExtra(RETURN_TEXT, false)) {
            setResult(RESULT_OK, Intent().putExtra(RETURN_TEXT, heard))
            finish()
            return
        }
        finish()
        val key = getSharedPreferences("settings", MODE_PRIVATE).getString("key", "") ?: ""
        if (key.isEmpty()) {
            Toast.makeText(this, "Open Jarvis and add your key first.", Toast.LENGTH_LONG).show()
        } else {
            AssistantService.instance?.run(key, heard)
        }
    }

    override fun onError(error: Int) = retry(when (error) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
            "I didn't catch that. Tap the mic."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "No connection. Tap the mic."
        else -> "Voice error $error. Tap the mic."
    })

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(eventType: Int, params: Bundle?) {}
}
