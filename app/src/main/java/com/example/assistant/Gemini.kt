package com.example.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Gemini {
    // Tried in order. The next one is used if a model is busy.
    private val MODELS = listOf("gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-3.8-flash")

    /** Returns the model's JSON reply, or throws with a readable message. */
    fun ask(key: String, instructions: String, prompt: String): JSONObject {
        var problem = "No reply"
        for (model in MODELS) {
            try {
                val (code, text) = post(model, key, instructions, prompt)
                if (code in 200..299) return parse(text)
                problem = "Error $code from Google"
                // Only limits and server trouble are worth trying elsewhere.
                if (code != 429 && code < 500) break
            } catch (e: Exception) {
                problem = e.message ?: "Connection problem"
            }
        }
        throw RuntimeException("$problem. Wait a few minutes and try again.")
    }

    private fun textPart(text: String) =
        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))

    private fun parse(response: String): JSONObject {
        val parts = JSONObject(response).getJSONArray("candidates")
            .getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        val text = (0 until parts.length())
            .joinToString("") { parts.getJSONObject(it).optString("text") }
        return JSONObject(text.substring(text.indexOf('{'), text.lastIndexOf('}') + 1))
    }

    private fun post(model: String, key: String, instructions: String, prompt: String): Pair<Int, String> {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
        val body = JSONObject()
            .put("systemInstruction", textPart(instructions))
            .put("contents", JSONArray().put(textPart(prompt)))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
        val connection = url.openConnection() as HttpURLConnection
        try {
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
        } finally {
            connection.disconnect()
        }
    }
}
