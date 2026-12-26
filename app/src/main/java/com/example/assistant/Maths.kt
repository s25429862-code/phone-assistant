package com.example.assistant

import java.math.BigDecimal
import java.math.MathContext

/** Works out simple sums on the phone, so they need no AI. Anything else gives null. */
object Maths {
    private val numberWords = listOf("zero", "one", "two", "three", "four", "five", "six",
        "seven", "eight", "nine", "ten", "eleven", "twelve")
    private val opening = Regex("^(?:(?:hey )?jarvis[, ]+)?(?:(?:what is|what's|whats|how much is|calculate|solve|tell me) )?")

    fun answer(said: String): String? {
        var s = said.lowercase().trim().trimEnd('?', '.', '=', ' ')
        if (s.length > 100) return null
        s = s.replace('’', '\'').replaceFirst(opening, "")
        if (s == "9/11" || s == "24/7") return null // Names, not sums.
        numberWords.forEachIndexed { n, word -> s = s.replace(Regex("\\b$word\\b"), "$n") }
        s = s.replace(Regex("(?<=\\d),(?=\\d{2,3})"), "")
            .replace(Regex("(?:%|percent|per cent) of"), "p")
            .replace(Regex("multiplied by|\\btimes\\b|\\binto\\b|\\bx\\b|(?<=\\d)x(?=\\d)|×"), "*")
            .replace(Regex("divided by|\\bover\\b|÷"), "/")
            .replace(Regex("\\bplus\\b"), "+")
            .replace(Regex("\\bminus\\b|−"), "-")
            .replace(" ", "")
        val number = "-?\\d+(?:\\.\\d+)?"
        if (!Regex("$number(?:[-+*/p]$number)+").matches(s)) return null

        val tokens = Regex("(?<![\\d.])-?\\d+(?:\\.\\d+)?|\\d+(?:\\.\\d+)?|[-+*/p]")
            .findAll(s).map { it.value }.toList()
        // Times, divide and percent first, then add and subtract.
        var total = BigDecimal.ZERO
        var term = BigDecimal(tokens[0])
        var i = 1
        while (i < tokens.size) {
            val value = BigDecimal(tokens[i + 1])
            when (tokens[i]) {
                "*" -> term = term.multiply(value)
                "p" -> term = term.multiply(value).movePointLeft(2)
                "/" -> {
                    if (value.signum() == 0) return "You can't divide by zero."
                    term = term.divide(value, MathContext.DECIMAL64)
                }
                "+" -> { total += term; term = value }
                "-" -> { total += term; term = value.negate() }
            }
            i += 2
        }
        total += term
        val shown = total.round(MathContext(10)).stripTrailingZeros().toPlainString()
        return "That's $shown."
    }
}
