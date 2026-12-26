package com.example.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Gemini {
    // Smartest first. The next one is used if a model is busy or over its limit.
    private val MODELS = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite", "gemini-3.1-flash-lite")

    /** Returns the model's JSON reply, or throws with a readable message. */
    fun ask(key: String, instructions: String, prompt: String): JSONObject {
        val body = JSONObject()
            .put("systemInstruction", textPart(instructions))
            .put("contents", JSONArray().put(textPart(prompt)))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
        val text = send(key, body)
        return JSONObject(text.substring(text.indexOf('{'), text.lastIndexOf('}') + 1))
    }

    /** Answers a question in plain words. Uses Google Search when the key allows it. */
    fun chat(key: String, past: List<Pair<String, String>>, question: String, memory: String): String {
        val now = SimpleDateFormat("EEEE, d MMMM yyyy, h:mm a", Locale.US).format(Date())
        val contents = JSONArray()
        for ((asked, replied) in past) {
            contents.put(textPart(asked).put("role", "user"))
            contents.put(textPart(replied).put("role", "model"))
        }
        contents.put(textPart(question).put("role", "user"))
        val body = JSONObject()
            .put("systemInstruction", textPart(
                "You are Jarvis, a voice assistant with a calm, polite, British butler manner. Answer in a few short sentences of plain text, " +
                    "because the answer is read aloud. Give the answer first. " +
                    "Use common sense: work out what was most likely meant, even if it was misheard, " +
                    "and think about real-world practicalities. Check any maths step by step before replying. " +
                    "If you are not sure, say so. " +
                    "You cannot control the phone from here. It is now $now.\n" +
                    "Remembered about the owner:\n$memory"))
            .put("contents", contents)
        val searching = JSONObject(body.toString())
            .put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
        return try {
            send(key, searching)
        } catch (e: RuntimeException) {
            send(key, body) // Search may not be available, so try without it.
        }.trim()
    }

    private fun send(key: String, body: JSONObject): String {
        var problem = "No reply"
        for (model in MODELS) {
            try {
                val (code, text) = post(model, key, body)
                if (code in 200..299) return parse(text)
                problem = "Error $code from Google"
                // Only limits and server trouble are worth trying elsewhere.
                if (code != 429 && code != 404 && code < 500) break
            } catch (e: Exception) {
                problem = e.message ?: "Connection problem"
            }
        }
        throw RuntimeException("$problem. Wait a few minutes and try again.")
    }

    private fun textPart(text: String) =
        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))

    private fun parse(response: String): String {
        val parts = JSONObject(response).getJSONArray("candidates")
            .getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        return (0 until parts.length())
            .joinToString("") { parts.getJSONObject(it).optString("text") }
    }

    private fun post(model: String, key: String, body: JSONObject): Pair<Int, String> {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 15_000
        connection.readTimeout = 45_000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("x-goog-api-key", key)
        connection.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        return code to (stream?.bufferedReader()?.use { it.readText() } ?: "")
    }
}
