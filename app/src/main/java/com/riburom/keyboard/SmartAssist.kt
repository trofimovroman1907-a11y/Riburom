package com.riburom.keyboard

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

object SmartAssist {
    private val ruBigrams = mapOf(
        "привет" to listOf("как", "бро", "что"),
        "как" to listOf("дела", "ты", "это"),
        "что" to listOf("делаешь", "там", "нового"),
        "доброе" to listOf("утро"),
        "добрый" to listOf("день", "вечер"),
        "спокойной" to listOf("ночи"),
        "спасибо" to listOf("большое", "бро", "тебе"),
        "все" to listOf("хорошо", "нормально", "супер"),
        "всё" to listOf("хорошо", "нормально", "круто"),
        "я" to listOf("сейчас", "уже", "дома"),
        "ты" to listOf("где", "как", "тут"),
        "давай" to listOf("потом", "сейчас", "завтра"),
        "можно" to listOf("ещё", "потом", "сейчас"),
        "не" to listOf("знаю", "могу", "буду")
    )

    private val enBigrams = mapOf(
        "how" to listOf("are", "is", "much"),
        "are" to listOf("you", "we", "they"),
        "thank" to listOf("you"),
        "see" to listOf("you"),
        "good" to listOf("morning", "night", "luck"),
        "i" to listOf("am", "will", "have"),
        "what" to listOf("is", "are", "about"),
        "let" to listOf("me", "us")
    )

    private val emojiHints = mapOf(
        "огонь" to "🔥", "fire" to "🔥", "топ" to "🔥", "имба" to "🔥",
        "кот" to "🐱", "котик" to "🐱", "cat" to "🐱", "мяу" to "🐱",
        "собака" to "🐶", "пес" to "🐶", "пёс" to "🐶", "dog" to "🐶",
        "люблю" to "❤️", "сердце" to "❤️", "love" to "❤️",
        "привет" to "👋", "пока" to "👋", "hello" to "👋", "hi" to "👋",
        "спасибо" to "🙏", "спс" to "🙏", "thanks" to "🙏",
        "смех" to "😂", "ржу" to "😂", "лол" to "😂", "хах" to "😂", "ахах" to "😂", "lol" to "😂",
        "плачу" to "😭", "грустно" to "😢", "sad" to "😢",
        "круто" to "😎", "супер" to "🤩", "класс" to "👍", "ок" to "👌", "ok" to "👌",
        "ура" to "🎉", "победа" to "🏆", "праздник" to "🥳",
        "пицца" to "🍕", "кофе" to "☕", "чай" to "🍵", "еда" to "🍔", "торт" to "🎂",
        "снег" to "❄️", "зима" to "❄️", "солнце" to "☀️", "дождь" to "🌧️",
        "музыка" to "🎵", "игра" to "🎮", "телефон" to "📱", "код" to "💻",
        "деньги" to "💸", "время" to "⏰", "сон" to "😴", "спать" to "😴",
        "окэй" to "👍", "да" to "✅", "нет" to "❌", "злой" to "😡",
        "шок" to "😱", "вау" to "😮", "думаю" to "🤔", "секрет" to "🤫",
        "подарок" to "🎁", "звезда" to "⭐", "ракета" to "🚀", "молния" to "⚡"
    )

    private val defaultSnippets = mapOf(
        "спс" to "спасибо",
        "пж" to "пожалуйста",
        "прив" to "привет",
        "норм" to "нормально",
        "хз" to "не знаю",
        "кст" to "кстати",
        "сдр" to "С днём рождения! 🎉",
        "omw" to "On my way!"
    )

    val defaultQuickPhrases = listOf(
        "Привет! Как дела? 👋",
        "Скоро буду 👍",
        "Секунду, сейчас гляну",
        "Спасибо большое! 🙏",
        "Ок, договорились 👌",
        "Не могу сейчас говорить",
        "Скинь, пожалуйста",
        "Понял, принято ✅",
        "Напиши, как освободишься",
        "Удачи! 🔥"
    )

    fun getQuickPhrases(prefs: SharedPreferences): List<String> {
        val raw = prefs.getString("quick_phrases", null)
        if (raw.isNullOrBlank()) return defaultQuickPhrases
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim()
                if (s.isNotEmpty()) list.add(s)
            }
            if (list.isEmpty()) defaultQuickPhrases else list
        } catch (_: Exception) {
            defaultQuickPhrases
        }
    }

    fun saveQuickPhrases(prefs: SharedPreferences, phrases: List<String>) {
        val arr = JSONArray()
        phrases.map { it.trim() }.filter { it.isNotEmpty() }.distinct().forEach { arr.put(it) }
        prefs.edit().putString("quick_phrases", arr.toString()).apply()
    }

    fun getSnippets(prefs: SharedPreferences): Map<String, String> {
        val raw = prefs.getString("text_snippets", null)
        if (raw.isNullOrBlank()) return defaultSnippets
        return try {
            val obj = JSONObject(raw)
            val map = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optString(k)
            }
            map
        } catch (_: Exception) {
            defaultSnippets
        }
    }

    fun saveSnippets(prefs: SharedPreferences, snippets: Map<String, String>) {
        val obj = JSONObject()
        snippets.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) {
                obj.put(k.trim().lowercase(Locale.getDefault()), v.trim())
            }
        }
        prefs.edit().putString("text_snippets", obj.toString()).apply()
    }

    fun matchSnippet(word: String, prefs: SharedPreferences): String? {
        if (!prefs.getBoolean("snippets_enabled", true)) return null
        val key = word.trim().lowercase(Locale.getDefault())
        if (key.isEmpty()) return null
        return getSnippets(prefs)[key]
    }

    fun emojiForWord(word: String, prefs: SharedPreferences): String? {
        if (!prefs.getBoolean("emoji_suggestions", true)) return null
        val key = word.trim().lowercase(Locale.getDefault())
        return emojiHints[key]
    }

    fun learnBigram(prevWord: String, nextWord: String, lang: String, prefs: SharedPreferences) {
        val p = prevWord.trim().lowercase(Locale.getDefault())
        val n = nextWord.trim()
        if (p.length < 2 || n.length < 2 || p == n.lowercase(Locale.getDefault())) return
        val key = "bigrams_$lang"
        val obj = try { JSONObject(prefs.getString(key, "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        obj.put(p, n)
        if (obj.length() > 150) {
            val keys = obj.keys()
            if (keys.hasNext()) obj.remove(keys.next())
        }
        prefs.edit().putString(key, obj.toString()).apply()
    }

    fun nextWordSuggestions(prevWord: String, lang: String, prefs: SharedPreferences): List<String> {
        val p = prevWord.trim().lowercase(Locale.getDefault())
        if (p.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        try {
            val obj = JSONObject(prefs.getString("bigrams_$lang", "{}") ?: "{}")
            val learned = obj.optString(p)
            if (learned.isNotBlank()) out.add(learned)
        } catch (_: Exception) {}
        val table = if (lang == "ru") ruBigrams else enBigrams
        table[p]?.forEach { out.add(it) }
        return out.take(3)
    }

    /** Evaluates simple math expressions like 25*4, 100+250, 15/3, (2+3)*4 */
    fun evalInlineMath(token: String): String? {
        val expr = token.replace(',', '.').trim()
        if (expr.length < 3 || expr.length > 24) return null
        if (!expr.any { it in charArrayOf('+', '-', '*', '/') }) return null
        if (!expr.all { it.isDigit() || it in charArrayOf('.', '+', '-', '*', '/', '(', ')') }) return null
        return try {
            val value = ExprParser(expr).parse()
            if (value.isNaN() || value.isInfinite()) return null
            val rounded = if (abs(value - value.toLong()) < 1e-9) value.toLong().toString()
            else String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
            if (rounded == expr) null else rounded
        } catch (_: Exception) {
            null
        }
    }

    private class ExprParser(private val s: String) {
        private var pos = 0

        private fun peek(): Char = if (pos < s.length) s[pos] else '\u0000'

        fun parse(): Double {
            val res = parseAddSub()
            if (pos != s.length) throw IllegalArgumentException()
            return res
        }

        private fun parseAddSub(): Double {
            var x = parseMulDiv()
            while (true) {
                x = when (peek()) {
                    '+' -> { pos++; x + parseMulDiv() }
                    '-' -> { pos++; x - parseMulDiv() }
                    else -> return x
                }
            }
        }

        private fun parseMulDiv(): Double {
            var x = parseFactor()
            while (true) {
                x = when (peek()) {
                    '*' -> { pos++; x * parseFactor() }
                    '/' -> {
                        pos++
                        val d = parseFactor()
                        if (d == 0.0) throw ArithmeticException()
                        x / d
                    }
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (peek() == '+') { pos++; return parseFactor() }
            if (peek() == '-') { pos++; return -parseFactor() }
            if (peek() == '(') {
                pos++
                val x = parseAddSub()
                if (peek() != ')') throw IllegalArgumentException()
                pos++
                return x
            }
            val start = pos
            while (peek().isDigit() || peek() == '.') pos++
            if (start == pos) throw IllegalArgumentException()
            return s.substring(start, pos).toDouble()
        }
    }
}
