package com.example.assistant

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private const val MODEL = "gemini-3.5-flash-lite"

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)

        // The key is typed on the phone and saved only there.
        val keyBox = EditText(this).apply {
            hint = "Paste your Gemini API key"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.getString("key", ""))
        }
        val commandBox = EditText(this).apply { hint = "Ask me something" }
        val send = Button(this).apply { text = "Send" }
        val reply = TextView(this).apply {
            textSize = 18f
            setTextIsSelectable(true)
        }

        send.setOnClickListener {
            val key = keyBox.text.toString().trim()
            val question = commandBox.text.toString().trim()
            if (key.isEmpty() || question.isEmpty()) {
                reply.text = "Add your key and type a question."
                return@setOnClickListener
            }
            prefs.edit().putString("key", key).apply()
            send.isEnabled = false
            reply.text = "Thinking..."
            // Internet calls must run off the main thread.
            thread {
                val answer = try {
                    askGemini(key, question)
                } catch (e: Exception) {
                    "Error: ${e.message}"
                }
                runOnUiThread {
                    reply.text = answer
                    send.isEnabled = true
                }
            }
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
            addView(keyBox)
            addView(commandBox)
            addView(send)
            addView(reply)
        }
        val screen = ScrollView(this).apply {
            addView(column)
            // Keep content clear of the status bar and keyboard.
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.ime()
                )
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        }
        setContentView(screen)
    }

    private fun askGemini(key: String, question: String): String {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent")
        val body = JSONObject().put(
            "contents",
            JSONArray().put(
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", question)))
            )
        )
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 120_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("x-goog-api-key", key)
            connection.outputStream.use { it.write(body.toString().toByteArray()) }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) return "Error $code: $text"

            val parts = JSONObject(text).getJSONArray("candidates")
                .getJSONObject(0).getJSONObject("content").getJSONArray("parts")
            return (0 until parts.length())
                .joinToString("") { parts.getJSONObject(it).optString("text") }
        } finally {
            connection.disconnect()
        }
    }
}
