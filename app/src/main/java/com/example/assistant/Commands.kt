package com.example.assistant

/** Strips the polite extra words, so "can you open YouTube for me" means "open youtube". */
object Commands {
    private val before = Regex("^(?:(?:hey|ok|okay) |jarvis |please |kindly |just |" +
        "(?:can|could|would|will) you |i want you to |i want to |i'd like you to )")
    private val after = Regex(" (?:for me|please|now|right now|jarvis|sir|thanks|thank you)$")

    fun simplify(said: String): String {
        var s = said.lowercase().replace('’', '\'').replace(Regex("[,!?]|\\.(?= |$)"), " ")
            .replace(Regex("\\s+"), " ").trim()
        do {
            val old = s
            s = s.replaceFirst(before, "").replaceFirst(after, "")
        } while (s != old)
        return s.replaceFirst(Regex("^(?:open up|launch) "), "open ")
    }
}
