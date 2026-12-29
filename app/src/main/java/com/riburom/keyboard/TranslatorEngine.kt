package com.riburom.keyboard

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class TranslateLang(val code: String, val name: String, val shortName: String)

object TranslatorEngine {
    val languages = listOf(
        TranslateLang("auto", "Авто", "Авто"),
        TranslateLang("ru", "Русский", "RU"),
        TranslateLang("en", "Английский", "EN"),
        TranslateLang("de", "Немецкий", "DE"),
        TranslateLang("fr", "Французский", "FR"),
        TranslateLang("es", "Испанский", "ES"),
        TranslateLang("uk", "Украинский", "UK"),
        TranslateLang("pl", "Польский", "PL"),
        TranslateLang("tr", "Турецкий", "TR"),
        TranslateLang("it", "Итальянский", "IT"),
        TranslateLang("zh-CN", "Китайский", "ZH"),
        TranslateLang("ja", "Японский", "JA"),
        TranslateLang("ko", "Корейский", "KO")
    )

    val targetLanguages = languages.filter { it.code != "auto" }

    fun findByCode(code: String): TranslateLang =
        languages.firstOrNull { it.code == code } ?: languages[1]

    data class Result(val text: String?, val detectedLang: String? = null, val error: String? = null)

    fun translate(text: String, sourceLang: String = "auto", targetLang: String = "en"): Result {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return Result(null, error = "Пустой текст")

        val resolvedTarget = if (sourceLang == targetLang && sourceLang != "auto") {
            if (targetLang == "ru") "en" else "ru"
        } else targetLang

        // 1) Google Translate gtx endpoint (free, unlimited, no API key)
        googleTranslate(trimmed, sourceLang, resolvedTarget, "gtx")?.let { return it }

        // 2) Google Translate dict-chrome-ex endpoint (secondary mirror)
        googleTranslate(trimmed, sourceLang, resolvedTarget, "dict-chrome-ex")?.let { return it }

        // 3) Free MyMemory fallback
        myMemoryTranslate(trimmed, sourceLang, resolvedTarget)?.let { return it }

        return Result(null, error = "Нет ответа от сервера перевода")
    }

    private fun googleTranslate(text: String, sl: String, tl: String, client: String): Result? {
        var conn: HttpURLConnection? = null
        return try {
            val q = URLEncoder.encode(text, "UTF-8")
            val url = "https://translate.googleapis.com/translate_a/single?client=$client&sl=$sl&tl=$tl&dt=t&q=$q"
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 7000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) return null
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONArray(raw)
            val sentences = root.optJSONArray(0) ?: return null
            val sb = StringBuilder()
            for (i in 0 until sentences.length()) {
                val seg = sentences.optJSONArray(i) ?: continue
                val part = seg.optString(0)
                if (!part.isNullOrEmpty() && part != "null") sb.append(part)
            }
            val translated = sb.toString().trim()
            if (translated.isEmpty()) return null
            val detected = root.optString(2).takeIf { it.isNotBlank() && it != "null" }
            Result(translated, detected)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun myMemoryTranslate(text: String, sl: String, tl: String): Result? {
        var conn: HttpURLConnection? = null
        return try {
            val src = if (sl == "auto") {
                val hasCyrillic = text.any { it in '\u0400'..'\u04FF' }
                if (hasCyrillic) "ru" else "en"
            } else sl
            val q = URLEncoder.encode(text, "UTF-8")
            val pair = URLEncoder.encode("$src|$tl", "UTF-8")
            val url = "https://api.mymemory.translated.net/get?q=$q&langpair=$pair"
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 7000
            }
            if (conn.responseCode !in 200..299) return null
            val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val obj = JSONObject(raw)
            val translated = obj.optJSONObject("responseData")?.optString("translatedText")?.trim().orEmpty()
            if (translated.isBlank()) null else Result(translated, src)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
