package com.example.assistant

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import java.util.Calendar

private const val VOICE = 1

private val BACK = Color.rgb(9, 13, 22)
private val CARD = Color.rgb(17, 26, 42)
private val EDGE = Color.rgb(36, 62, 88)
private val CYAN = Color.rgb(70, 215, 255)
private val BLUE = Color.rgb(24, 120, 160)
private val WHITE = Color.rgb(235, 245, 255)
private val GREY = Color.rgb(140, 160, 182)

class MainActivity : Activity() {
    private lateinit var commandBox: EditText
    private lateinit var greeting: TextView
    private lateinit var status: TextView
    private lateinit var dot: View
    private lateinit var control: TextView
    private lateinit var controlLink: TextView

    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }

    private fun px(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun shape(colour: Int, corner: Int, edge: Int? = null) = GradientDrawable().apply {
        setColor(colour)
        cornerRadius = px(corner).toFloat()
        if (edge != null) setStroke(px(1), edge)
    }

    private fun label(words: String, size: Float, colour: Int = WHITE) = TextView(this).apply {
        text = words
        textSize = size
        setTextColor(colour)
    }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        for (view in views) addView(view)
    }

    private fun card(corner: Int = 16) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = shape(CARD, corner, EDGE)
        setPadding(px(16), px(8), px(16), px(8))
    }

    private fun wide(top: Int = 0) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        .apply { topMargin = px(top) }

    private fun rest() = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)

    private fun heading(words: String) = label(words, 11f, GREY).apply {
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.08f
        setPadding(px(4), px(20), 0, px(8))
    }

    private fun field(words: String) = EditText(this).apply {
        hint = words
        textSize = 15f
        setTextColor(WHITE)
        setHintTextColor(GREY)
        background = null
        isSingleLine = true
    }

    private fun toggle(words: String, on: Boolean, changed: (Boolean) -> Unit) = Switch(this).apply {
        text = words
        textSize = 15f
        setTextColor(WHITE)
        isChecked = on
        minHeight = px(52)
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = ColorStateList(states, intArrayOf(CYAN, WHITE))
        trackTintList = ColorStateList(states, intArrayOf(BLUE, GREY))
        setOnCheckedChangeListener { _, value -> changed(value) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val title = label("JARVIS", 24f, CYAN).apply {
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.5f
            gravity = Gravity.CENTER
        }
        greeting = label("", 14f, GREY).apply { gravity = Gravity.CENTER }
        val mic = MicView(this).apply {
            bars = false
            contentDescription = "Speak"
            setOnClickListener { listen() }
        }
        val tap = label("Tap to speak", 14f, GREY).apply { gravity = Gravity.CENTER }

        commandBox = field("Tell me what to do")
        val go = label("\u25B6", 18f, BACK).apply {
            gravity = Gravity.CENTER
            background = shape(CYAN, 24)
            contentDescription = "Do it"
            setOnClickListener { start() }
        }
        val commandCard = card(30).apply {
            setPadding(px(12), px(4), px(4), px(4))
            addView(row().apply {
                addView(commandBox, rest())
                addView(go, LinearLayout.LayoutParams(px(46), px(46)))
            })
        }
        status = label("", 14f, CYAN).apply { setPadding(px(4), px(6), 0, 0) }

        dot = View(this)
        control = label("", 15f)
        controlLink = label("", 13f, CYAN)
        val controlCard = card().apply {
            addView(row().apply {
                minimumHeight = px(40)
                addView(dot, LinearLayout.LayoutParams(px(10), px(10)).apply { marginEnd = px(10) })
                addView(control, rest())
                addView(controlLink)
            })
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }

        val replies = card(28).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(px(4), px(4), px(4), px(4))
        }
        val choices = listOf("text" to "Text", "speech" to "Speech", "both" to "Both").map { (value, name) ->
            value to label(name, 15f).apply {
                gravity = Gravity.CENTER
                setPadding(0, px(10), 0, px(10))
            }
        }
        fun mark() {
            val saved = prefs.getString("reply", "both")
            for ((value, choice) in choices) {
                choice.background = if (value == saved) shape(BLUE, 24) else null
                choice.isSelected = value == saved
            }
        }
        for ((value, choice) in choices) {
            choice.setOnClickListener {
                prefs.edit().putString("reply", value).apply()
                mark()
            }
            replies.addView(choice, rest())
        }
        mark()

        val micSwitch = toggle("Floating mic button", prefs.getBoolean("mic", true)) { on ->
            prefs.edit().putBoolean("mic", on).apply()
            AssistantService.instance?.refreshMic()
        }
        val wakeSwitch = toggle("Wake word \"Jarvis\"", prefs.getBoolean("wake", false)) { on ->
            prefs.edit().putBoolean("wake", on).apply()
            if (on && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED)
                requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 2)
        }
        val switches = card().apply {
            addView(micSwitch, wide())
            addView(wakeSwitch, wide())
            addView(label("Only while the screen is on", 12f, GREY).apply { setPadding(0, 0, 0, px(8)) })
        }

        // Keys are typed on the phone and saved only there, as soon as they are entered.
        val keyCards = AI.PROVIDERS.map { keyCard(it) }

        val providers = card(28).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(px(4), px(4), px(4), px(4))
        }
        val names = AI.PROVIDERS.map { provider ->
            provider.id to label(provider.label, 15f).apply {
                gravity = Gravity.CENTER
                setPadding(0, px(10), 0, px(10))
            }
        }
        fun markProvider() {
            val saved = prefs.getString("provider", "gemini")
            for ((id, choice) in names) {
                choice.background = if (id == saved) shape(BLUE, 24) else null
                choice.isSelected = id == saved
            }
        }
        for ((id, choice) in names) {
            choice.setOnClickListener {
                prefs.edit().putString("provider", id).apply()
                markProvider()
            }
            providers.addView(choice, rest())
        }
        markProvider()

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(24), px(16), px(24))
            isFocusableInTouchMode = true // So the keyboard doesn't open by itself.
            addView(title)
            addView(greeting)
            addView(mic, wide(12))
            addView(tap)
            addView(commandCard, wide(20))
            addView(status)
            addView(controlCard, wide(10))
            addView(heading("ANSWER ME WITH"))
            addView(replies)
            addView(heading("LISTENING"))
            addView(switches)
            addView(heading("TRY THIS AI FIRST"))
            addView(providers)
            addView(heading("AI KEYS (ONE IS ENOUGH)"))
            for (keyCard in keyCards) addView(keyCard, wide(8))
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(BACK)
            addView(column)
            // Keep content clear of the status bar and keyboard.
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        })
    }

    private fun keyCard(provider: AI.Provider): LinearLayout {
        val box = field("Paste your ${provider.label} API key").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.getString(provider.keyName, ""))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    // Saved even when empty, so a key can be removed.
                    prefs.edit().putString(provider.keyName, s.toString().trim()).apply()
                }
            })
        }
        val clear = label("Clear", 13f, CYAN).apply {
            setPadding(px(12), px(12), 0, px(12))
            setOnClickListener {
                box.setText("")
                box.requestFocus()
                getSystemService(InputMethodManager::class.java).showSoftInput(box, 0)
            }
        }
        return card().apply {
            addView(row().apply {
                addView(box, rest())
                addView(clear)
            })
        }
    }

    override fun onResume() {
        super.onResume()
        greeting.text = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning, sir"
            in 12..16 -> "Good afternoon, sir"
            else -> "Good evening, sir"
        }
        showControl()
        // The service can take a moment to connect after it is switched on.
        control.postDelayed({ showControl() }, 1000)
    }

    private fun showControl() {
        val on = AssistantService.instance != null
        dot.background = shape(if (on) Color.rgb(70, 220, 140) else Color.rgb(255, 160, 60), 5)
        control.text = if (on) "Screen control is on" else "Screen control is off"
        controlLink.text = if (on) "Settings" else "Turn on"
    }

    private fun start() {
        val task = commandBox.text.toString().trim()
        val service = AssistantService.instance
        status.text = when {
            !AI.hasKey(prefs) || task.isEmpty() -> "Add your key and a command."
            service == null -> "Turn on screen control first."
            else -> {
                service.run(task)
                // Go back to whatever was on screen before this app.
                moveTaskToBack(true)
                ""
            }
        }
    }

    private fun listen() {
        startActivityForResult(
            Intent(this, VoiceActivity::class.java).putExtra(VoiceActivity.RETURN_TEXT, true), VOICE)
    }

    @Deprecated("Simple way to get the speech result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != VOICE || resultCode != RESULT_OK) return
        val heard = data?.getStringExtra(VoiceActivity.RETURN_TEXT) ?: return
        // Show what was heard, so you can check it before pressing the arrow.
        commandBox.setText(heard)
    }
}
