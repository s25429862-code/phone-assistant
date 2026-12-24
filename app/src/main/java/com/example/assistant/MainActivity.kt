package com.example.assistant

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.text.InputType
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

private const val VOICE = 1

class MainActivity : Activity() {
    private lateinit var keyBox: EditText
    private lateinit var commandBox: EditText
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)

        // The key is typed on the phone and saved only there.
        keyBox = EditText(this).apply {
            hint = "Paste your Gemini API key"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.getString("key", ""))
        }
        commandBox = EditText(this).apply { hint = "Tell me what to do" }
        status = TextView(this).apply { textSize = 16f }
        val go = Button(this).apply {
            text = "Do it"
            setOnClickListener { start() }
        }
        val speak = Button(this).apply {
            text = "🎤 Speak"
            setOnClickListener { listen() }
        }
        val enable = Button(this).apply {
            text = "Turn on screen control"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }

        val replyTitle = TextView(this).apply {
            text = "Answer me with"
            textSize = 16f
        }
        val replies = RadioGroup(this)
        val saved = prefs.getString("reply", "both")
        for ((value, name) in listOf("text" to "Text", "speech" to "Speech", "both" to "Both")) {
            val choice = RadioButton(this).apply {
                id = View.generateViewId()
                text = name
                setOnClickListener { prefs.edit().putString("reply", value).apply() }
            }
            replies.addView(choice)
            if (value == saved) replies.check(choice.id)
        }
        val micSwitch = Switch(this).apply {
            text = "Floating mic button"
            isChecked = prefs.getBoolean("mic", true)
            setOnCheckedChangeListener { _, on ->
                prefs.edit().putBoolean("mic", on).apply()
                AssistantService.instance?.refreshMic()
            }
        }

        val wakeSwitch = Switch(this).apply {
            text = "Listen for \"Jarvis\""
            isChecked = prefs.getBoolean("wake", false)
            setOnCheckedChangeListener { _, on ->
                prefs.edit().putBoolean("wake", on).apply()
                if (on && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED)
                    requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 2)
            }
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
            addView(keyBox)
            addView(commandBox)
            addView(go)
            addView(speak)
            addView(enable)
            addView(replyTitle)
            addView(replies)
            addView(micSwitch)
            addView(wakeSwitch)
            addView(status)
        }
        setContentView(ScrollView(this).apply {
            addView(column)
            // Keep content clear of the status bar and keyboard.
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        })
    }

    private fun start() {
        val key = keyBox.text.toString().trim()
        val task = commandBox.text.toString().trim()
        val service = AssistantService.instance
        status.text = when {
            key.isEmpty() || task.isEmpty() -> "Add your key and a command."
            service == null -> "Turn on screen control first."
            else -> {
                getSharedPreferences("settings", MODE_PRIVATE).edit().putString("key", key).apply()
                service.run(key, task)
                // Go back to whatever was on screen before this app.
                moveTaskToBack(true)
                ""
            }
        }
    }

    private fun listen() {
        AssistantService.instance?.releaseMic(15_000) // Free the mic for voice input.
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        try {
            startActivityForResult(intent, VOICE)
        } catch (e: ActivityNotFoundException) {
            status.text = "No voice input app found on this phone."
        }
    }

    @Deprecated("Simple way to get the speech result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != VOICE || resultCode != RESULT_OK) return
        val heard = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
        // Show what was heard, so you can check it before pressing "Do it".
        commandBox.setText(heard)
    }
}
