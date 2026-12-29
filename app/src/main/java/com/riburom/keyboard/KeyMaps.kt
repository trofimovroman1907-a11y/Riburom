package com.riburom.keyboard

import android.content.SharedPreferences
import java.util.Locale

data class KeySpec(
    val label: String,
    val hint: String? = null,
    val alts: List<String> = emptyList()
)

object KeyMaps {
    val ruRow1 = listOf(
        KeySpec("й", "1", listOf("1")),
        KeySpec("ц", "2", listOf("2")),
        KeySpec("у", "3", listOf("3")),
        KeySpec("к", "4", listOf("4")),
        KeySpec("е", "5", listOf("ё", "5")),
        KeySpec("н", "6", listOf("6")),
        KeySpec("г", "7", listOf("7")),
        KeySpec("ш", "8", listOf("8")),
        KeySpec("щ", "9", listOf("9")),
        KeySpec("з", "0", listOf("0")),
        KeySpec("х", "ъ", listOf("ъ", "{", "["))
    )

    val ruRow2 = listOf(
        KeySpec("ф", "@", listOf("@")),
        KeySpec("ы", "#", listOf("#")),
        KeySpec("в", "₽", listOf("₽", "$", "€")),
        KeySpec("а", "_", listOf("_")),
        KeySpec("п", "&", listOf("&")),
        KeySpec("р", "-", listOf("-", "—", "–")),
        KeySpec("о", "+", listOf("+", "=")),
        KeySpec("л", "(", listOf("(", "[")),
        KeySpec("д", ")", listOf(")", "]")),
        KeySpec("ж", "/", listOf("/", "\\")),
        KeySpec("э", "\"", listOf("\"", "«", "»"))
    )

    val ruRow3 = listOf(
        KeySpec("я", "*", listOf("*")),
        KeySpec("ч", "'", listOf("'", "`")),
        KeySpec("с", ":", listOf(":")),
        KeySpec("м", ";", listOf(";")),
        KeySpec("и", "!", listOf("!", "¡")),
        KeySpec("т", "?", listOf("?", "¿")),
        KeySpec("ь", "ъ", listOf("ъ")),
        KeySpec("б", "«", listOf("«", "<")),
        KeySpec("ю", "»", listOf("»", ">"))
    )

    val enRow1 = listOf(
        KeySpec("q", "1", listOf("1")),
        KeySpec("w", "2", listOf("2")),
        KeySpec("e", "3", listOf("3", "é", "è", "ê", "ë")),
        KeySpec("r", "4", listOf("4")),
        KeySpec("t", "5", listOf("5")),
        KeySpec("y", "6", listOf("6")),
        KeySpec("u", "7", listOf("7", "ú", "ù", "û", "ü")),
        KeySpec("i", "8", listOf("8", "í", "ì", "î", "ï")),
        KeySpec("o", "9", listOf("9", "ó", "ò", "ô", "ö", "ø")),
        KeySpec("p", "0", listOf("0"))
    )

    val enRow2 = listOf(
        KeySpec("a", "@", listOf("@", "á", "à", "â", "ä", "æ")),
        KeySpec("s", "#", listOf("#", "ß", "$")),
        KeySpec("d", "$", listOf("$", "€", "₽")),
        KeySpec("f", "_", listOf("_")),
        KeySpec("g", "&", listOf("&")),
        KeySpec("h", "-", listOf("-", "—")),
        KeySpec("j", "+", listOf("+", "=")),
        KeySpec("k", "(", listOf("(", "[")),
        KeySpec("l", ")", listOf(")", "]"))
    )

    val enRow3 = listOf(
        KeySpec("z", "*", listOf("*")),
        KeySpec("x", "\"", listOf("\"")),
        KeySpec("c", "'", listOf("'", "ç")),
        KeySpec("v", ":", listOf(":")),
        KeySpec("b", ";", listOf(";")),
        KeySpec("n", "!", listOf("!", "ñ")),
        KeySpec("m", "?", listOf("?"))
    )

    val periodAlts = listOf(".", ",", "?", "!", "…", ":", ";", "-", "(", ")", "/", "@")
    val commaAlts = listOf(",", "?", "!", "'", "\"", "-", "_")

    val sym1Row1 = listOf("1","2","3","4","5","6","7","8","9","0")
    val sym1Row2 = listOf("@","#","₽","_","&","-","+","(",")","/")
    val sym1Row3 = listOf("*","\"","'",":",";","!","?")

    val sym2Row1 = listOf("~","`","|","•","√","π","÷","×","§","Δ")
    val sym2Row2 = listOf("£","€","$","¢","^","°","=","{","}","\\")
    val sym2Row3 = listOf("%","©","®","™","✓","[","]")

    val kaomoji = listOf(
        "( ͡° ͜ʖ ͡°)", "¯\\_(ツ)_/¯", "(╯°□°)╯︵ ┻━┻", "┬─┬ノ( º _ ºノ)",
        "(づ｡◕‿‿◕｡)づ", "(っ˘ω˘ς )", "(ಥ﹏ಥ)", "(⊙_⊙;)",
        "(¬_¬)", "(☞ﾟヮﾟ)☞", "ʕ•ᴥ•ʔ", "(=^･ω･^=)",
        "(ง •̀_•́)ง", "(ﾉ◕ヮ◕)ﾉ*:･ﾟ✧", "(｡•́︿•̀｡)", "(•_•)",
        "(>_<)", "(^_^)", "(T_T)", "(O_O)",
        "UwU", "OwO", ">:3", "<3"
    )

    val ruCommon = listOf(
        "привет","пока","спасибо","пожалуйста","хорошо","нормально","отлично","конечно","понятно","ладно",
        "сейчас","потом","сегодня","завтра","вчера","всегда","никогда","иногда","быстро","скоро",
        "можно","нужно","надо","хочу","могу","буду","знаю","думаю","понимаю","вижу","слышу",
        "делаю","сделаю","сделал","сделай","посмотри","скажи","напиши","отправь","скинь","подожди",
        "как","дела","что","где","когда","почему","зачем","кто","куда","откуда","сколько",
        "просто","очень","прямо","вообще","кстати","короче","типа","вроде","точно","реально",
        "телефон","клавиатура","приложение","сообщение","интернет","экран","кнопка","настройки","тема","файл",
        "работает","работа","школа","дома","домой","улица","время","день","ночь","утро","вечер",
        "друг","друзья","мама","папа","брат","сестра","кот","котик","собака","игра","музыка",
        "видео","фото","канал","бот","код","скрипт","проект","обновление","версия","сборка",
        "потому","чтобы","если","тогда","поэтому","однако","только","даже","почти","тоже",
        "больше","меньше","лучше","хуже","новый","новая","новое","старый","большой","маленький",
        "красивый","крутой","круто","супер","класс","жесть","ого","ага","угу","нет","да",
        "извини","сорян","прости","ничего","бывает","удачи","молодец","красавчик","бро","чел",
        "удобно","быстрее","перевод","переводчик","готово","проверь","попробуй","давай","пошли","заходи"
    )

    val enCommon = listOf(
        "hello","hey","thanks","thank","please","sorry","okay","sure","great","awesome","nice","cool",
        "good","bad","best","better","new","old","big","small","fast","slow","ready","done",
        "today","tomorrow","yesterday","now","later","soon","always","never","maybe","really",
        "what","where","when","why","how","who","which","that","this","these","those",
        "with","without","about","from","into","over","under","between","before","after",
        "have","will","would","could","should","can","cannot","just","like","know","think",
        "want","need","make","take","give","look","check","send","wait","help","work","play",
        "keyboard","phone","android","update","build","theme","settings","message","friend","music"
    )

    fun suggest(prefix: String, lang: String, prefs: SharedPreferences): List<String> {
        val clean = prefix.trim()
        if (clean.isEmpty()) return emptyList()
        val lower = clean.lowercase(Locale.getDefault())
        val userWords = prefs.getString("user_dict_$lang", "")
            .orEmpty()
            .split('|')
            .filter { it.isNotBlank() }
        val base = if (lang == "ru") ruCommon else enCommon

        val matches = LinkedHashSet<String>()
        for (w in userWords) {
            if (w.lowercase(Locale.getDefault()).startsWith(lower) && !w.equals(clean, true)) {
                matches.add(matchCase(clean, w))
                if (matches.size >= 3) return matches.toList()
            }
        }
        for (w in base) {
            if (w.startsWith(lower) && !w.equals(clean, true)) {
                matches.add(matchCase(clean, w))
                if (matches.size >= 3) return matches.toList()
            }
        }
        // 1-edit typo fallback for words >= 3 chars
        if (matches.size < 3 && lower.length >= 3) {
            for (w in base) {
                if (kotlin.math.abs(w.length - lower.length) <= 1 && isOneEditAway(lower, w)) {
                    matches.add(matchCase(clean, w))
                    if (matches.size >= 3) break
                }
            }
        }
        return matches.toList()
    }

    fun learnWord(word: String, lang: String, prefs: SharedPreferences) {
        val clean = word.trim()
        if (clean.length < 2 || clean.length > 32) return
        if (!clean.all { it.isLetter() || it == '-' || it == '\'' }) return
        val key = "user_dict_$lang"
        val existing = prefs.getString(key, "").orEmpty().split('|').filter { it.isNotBlank() }
        val updated = (listOf(clean) + existing.filterNot { it.equals(clean, true) }).take(300)
        prefs.edit().putString(key, updated.joinToString("|")).apply()
    }

    private fun isOneEditAway(a: String, b: String): Boolean {
        if (a == b) return false
        if (a.length == b.length) {
            var diff = 0
            for (i in a.indices) if (a[i] != b[i] && ++diff > 1) return false
            return diff == 1
        }
        val (shorter, longer) = if (a.length < b.length) a to b else b to a
        var i = 0
        var j = 0
        var skipped = false
        while (i < shorter.length && j < longer.length) {
            if (shorter[i] == longer[j]) { i++; j++ }
            else if (skipped) return false
            else { skipped = true; j++ }
        }
        return true
    }

    private fun matchCase(typed: String, suggestion: String): String {
        return when {
            typed.length >= 2 && typed.all { !it.isLetter() || it.isUpperCase() } ->
                suggestion.uppercase(Locale.getDefault())
            typed.firstOrNull()?.isUpperCase() == true ->
                suggestion.replaceFirstChar { it.uppercase(Locale.getDefault()) }
            else -> suggestion
        }
    }
}
