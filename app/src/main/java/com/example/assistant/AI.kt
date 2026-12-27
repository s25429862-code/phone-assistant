package com.example.assistant

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Sends requests to the chosen AI first, then to any other one that has a key. */
object AI {
    class Provider(val id: String, val label: String, val keyName: String,
                   val url: String, val models: List<String>)

    // Gemini has its own request format, in Gemini.kt. "key" is its old setting name,
    // so a key that is already saved stays. Models are tried in the order listed.
    val PROVIDERS = listOf(
        Provider("gemini", "Gemini", "key", "", emptyList()),
        Provider("groq", "Groq", "groq_key", "https://api.groq.com/openai/v1/chat/completions",
            listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b", "qwen/qwen3.8-27b")),
        Provider("cerebras", "Cerebras", "cerebras_key", "https://api.cerebras.ai/v1/chat/completions",
            listOf("gpt-oss-120b", "qwen-3.8-27b")))

    private fun key(prefs: SharedPreferences, provider: Provider) =
        prefs.getString(provider.keyName, "")?.trim() ?: ""

    fun hasKey(prefs: SharedPreferences) = PROVIDERS.any { key(prefs, it).isNotEmpty() }

    /** Returns the model's JSON reply. The prompt is built to suit how much screen text fits. */
    fun ask(prefs: SharedPreferences, instructions: String, prompt: (screenLimit: Int) -> String): JSONObject =
        firstThatWorks(prefs) { provider, key ->
            if (provider.id == "gemini") Gemini.ask(key, instructions, prompt(14000))
            else {
                // Free limits on these are counted in tokens per minute, so send less screen.
                val messages = JSONArray()
                    .put(message("system", instructions))
                    .put(message("user", prompt(7000)))
                val text = send(provider, key, messages, json = true)
                JSONObject(text.substring(text.indexOf('{'), text.lastIndexOf('}') + 1))
            }
        }

    /** Answers a question in plain words. Only Gemini can search the web here. */
    fun chat(prefs: SharedPreferences, past: List<Pair<String, String>>, question: String, memory: String): String {
        val now = SimpleDateFormat("EEEE, d MMMM yyyy, h:mm a", Locale.US).format(Date())
        val persona = "You are Jarvis, a voice assistant with a calm, polite, British butler manner. Answer in a few short sentences of plain text, " +
            "because the answer is read aloud. Give the answer first. " +
            "Use common sense: work out what was most likely meant, even if it was misheard, " +
            "and think about real-world practicalities. Check any maths step by step before replying. " +
            "If you are not sure, say so. " +
            "You cannot control the phone from here. It is now $now.\n" +
            "Remembered about the owner:\n$memory"
        return firstThatWorks(prefs) { provider, key ->
            if (provider.id == "gemini") Gemini.chat(key, persona, past, question)
            else {
                val messages = JSONArray().put(message("system", persona +
                    "\nYou cannot search the web. For news, prices or anything recent, say you may be out of date."))
                for ((asked, replied) in past) {
                    messages.put(message("user", asked))
                    messages.put(message("assistant", replied))
                }
                messages.put(message("user", question))
                send(provider, key, messages, json = false)
            }
        }
    }

    private fun <T> firstThatWorks(prefs: SharedPreferences, call: (Provider, String) -> T): T {
        val first = prefs.getString("provider", "gemini")
        val problems = mutableListOf<String>()
        // sortedBy keeps the listed order for the rest.
        for (provider in PROVIDERS.sortedBy { it.id != first }) {
            val key = key(prefs, provider)
            if (key.isEmpty()) continue
            try {
                return call(provider, key)
            } catch (e: Exception) {
                problems.add("${provider.label}: ${e.message}")
            }
        }
        if (problems.isEmpty()) throw RuntimeException("Add an AI key first.")
        throw RuntimeException(problems.joinToString(" "))
    }

    private fun message(role: String, content: String) =
        JSONObject().put("role", role).put("content", content)

    private fun send(provider: Provider, key: String, messages: JSONArray, json: Boolean): String {
        var problem = "No reply."
        for (model in provider.models) {
            try {
                val body = JSONObject().put("model", model).put("messages", messages)
                if (json) body.put("response_format", JSONObject().put("type", "json_object"))
                // Less thinking means a quicker reply.
                if ("gpt-oss" in model) body.put("reasoning_effort", "low")
                val (code, text) = post(provider.url, key, body)
                if (code in 200..299) {
                    val reply = JSONObject(text).getJSONArray("choices").getJSONObject(0)
                        .getJSONObject("message").optString("content")
                        .replace(Regex("(?s)<think>.*?</think>"), "").trim()
                    if (reply.isNotEmpty()) return reply
                    problem = "Empty reply."
                    continue
                }
                problem = "Error $code."
                // A wrong key will not work with another model either.
                if (code == 401 || code == 403) break
            } catch (e: Exception) {
                problem = e.message ?: "Connection problem."
            }
        }
        throw RuntimeException(problem)
    }

    private fun post(address: String, key: String, body: JSONObject): Pair<Int, String> {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 15_000
        connection.readTimeout = 45_000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("Authorization", "Bearer $key")
        connection.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        return code to (stream?.bufferedReader()?.use { it.readText() } ?: "")
    }
}
