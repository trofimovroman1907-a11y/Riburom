package com.riburom.keyboard

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class RiburomImeService : InputMethodService() {
    private enum class Panel { LETTERS, SYMBOLS, EMOJI, CLIPBOARD }
    private var panel = Panel.LETTERS
    private var language = "ru"
    private var shifted = false
    private var clipboard: android.content.ClipboardManager? = null
    private var clipListener: android.content.ClipboardManager.OnPrimaryClipChangedListener? = null
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("riburom", Context.MODE_PRIVATE) }

    override fun onCreateInputView(): View = keyboard()

    override fun onStartInputView(info: android.view.inputmethod.EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (clipListener == null) {
            clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipListener = android.content.ClipboardManager.OnPrimaryClipChangedListener {
                try {
                    val clip = clipboard?.primaryClip ?: return@OnPrimaryClipChangedListener
                    if (clip.itemCount == 0) return@OnPrimaryClipChangedListener
                    val value = clip.getItemAt(0).coerceToText(this).toString().trim()
                    if (value.isBlank() || value.length > 4000) return@OnPrimaryClipChangedListener
                    val list = (listOf(value) + history().filterNot { it == value }).take(20)
                    val json = JSONArray()
                    list.forEach { json.put(it) }
                    prefs.edit().putString("clipboard_history", json.toString()).apply()
                } catch (_: Exception) { }
            }
            clipboard?.addPrimaryClipChangedListener(clipListener!!)
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        clipListener?.let { clipboard?.removePrimaryClipChangedListener(it) }
        clipListener = null
        super.onFinishInputView(finishingInput)
    }

    private fun history(): List<String> = try {
        val a = JSONArray(prefs.getString("clipboard_history", "[]"))
        (0 until a.length()).map { a.getString(it) }
    } catch (_: Exception) { emptyList() }

    private fun keyboard(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(5), dp(5), dp(5), dp(7))
            setBackgroundColor(if (dark()) Color.rgb(27, 27, 31) else Color.rgb(242, 240, 247))
        }
        val bar = row()
        bar.addView(tool("Riburom", 1.1f) { openSettings() })
        bar.addView(tool(language.uppercase(), .65f) {
            language = if (language == "ru") "en" else "ru"
            panel = Panel.LETTERS
            refresh()
        })
        bar.addView(tool("▤", .55f) { panel = Panel.CLIPBOARD; refresh() })
        bar.addView(tool("⇄", .55f) { translate() })
        bar.addView(tool("⚙", .55f) { openSettings() })
        root.addView(bar, LinearLayout.LayoutParams(-1, dp(40)))
        when (panel) {
            Panel.LETTERS -> letters(root)
            Panel.SYMBOLS -> symbols(root)
            Panel.EMOJI -> emojis(root)
            Panel.CLIPBOARD -> clipboardPanel(root)
        }
        return root
    }

    private fun letters(root: LinearLayout) {
        val rows = if (language == "ru")
            listOf("ё й ц у к е н г ш щ з х ъ", "ф ы в а п р о л д ж э", "я ч с м и т ь б ю")
        else listOf("q w e r t y u i o p", "a s d f g h j k l", "z x c v b n m")
        rows.forEachIndexed { index, value ->
            val line = row()
            if (index == 2) line.addView(key("⇧", 1.2f, true) { shifted = !shifted; refresh() })
            value.split(" ").forEach { char ->
                val shown = if (shifted) char.uppercase() else char
                line.addView(key(shown, 1f) {
                    commit(shown)
                    if (shifted) { shifted = false; refresh() }
                })
            }
            if (index == 2) line.addView(key("⌫", 1.2f, true) { deleteOne() })
            root.addView(line, LinearLayout.LayoutParams(-1, dp(keyHeight())))
        }
        val bottom = row()
        bottom.addView(key("?123", 1f, true) { panel = Panel.SYMBOLS; refresh() })
        bottom.addView(key("🌐", .7f, true) { language = if (language == "ru") "en" else "ru"; refresh() })
        bottom.addView(key("☺", .7f, true) { panel = Panel.EMOJI; refresh() })
        bottom.addView(key(",", .55f) { commit(",") })
        bottom.addView(key("Пробел", 2.8f) { commit(" ") })
        bottom.addView(key(".", .55f) { commit(".") })
        bottom.addView(key("↵", .9f, true) { enter() })
        root.addView(bottom, LinearLayout.LayoutParams(-1, dp(keyHeight())))
    }

    private fun symbols(root: LinearLayout) {
        val rows = listOf("1 2 3 4 5 6 7 8 9 0", "@ # % & - + ( ) /", "* \" ' : ; ! ?")
        rows.forEach { value ->
            val line = row()
            value.split(" ").forEach { symbol -> line.addView(key(symbol, 1f) { commit(symbol) }) }
            root.addView(line, LinearLayout.LayoutParams(-1, dp(keyHeight())))
        }
        val bottom = row()
        bottom.addView(key("ABC", 1f, true) { panel = Panel.LETTERS; refresh() })
        bottom.addView(key("☺", .8f, true) { panel = Panel.EMOJI; refresh() })
        bottom.addView(key("⌫", .9f, true) { deleteOne() })
        bottom.addView(key("Пробел", 2.8f) { commit(" ") })
        bottom.addView(key("↵", .9f, true) { enter() })
        root.addView(bottom, LinearLayout.LayoutParams(-1, dp(keyHeight())))
    }

    private fun emojis(root: LinearLayout) {
        listOf("😀 😃 😄 😁 😆 😅 😂 🙂 🙃", "😉 😊 😍 🥰 😎 🤩 🥳 😭 😡",
            "👍 👎 👏 🙌 🙏 ❤️ 💙 ✨ 🔥", "🐱 🐶 🐼 🐸 🦊 🐻 🍕 🍓 ⚽").forEach { value ->
            val line = row()
            value.split(" ").forEach { emoji -> line.addView(key(emoji, 1f) { commit(emoji) }) }
            root.addView(line, LinearLayout.LayoutParams(-1, dp(keyHeight())))
        }
        root.addView(key("ABC", 1f, true) { panel = Panel.LETTERS; refresh() },
            LinearLayout.LayoutParams(-1, dp(keyHeight())))
    }

    private fun clipboardPanel(root: LinearLayout) {
        val items = history()
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (items.isEmpty()) list.addView(text("Пока нет скопированного текста", 14f, false))
        items.forEach { value ->
            list.addView(key(value.replace("\n", " ").take(75), 1f, false, 44) {
                commit(value)
                panel = Panel.LETTERS
                refresh()
            })
        }
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        val bottom = row()
        bottom.addView(key("Очистить", 1f, true) { prefs.edit().remove("clipboard_history").apply(); refresh() })
        bottom.addView(key("Назад", 1f, true) { panel = Panel.LETTERS; refresh() })
        root.addView(bottom, LinearLayout.LayoutParams(-1, dp(46)))
    }

    private fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }

    private fun tool(value: String, weight: Float, action: () -> Unit) =
        text(value, 13f, true).apply {
            gravity = Gravity.CENTER
            background = shape(accent(), 16)
            setTextColor(contrast(accent()))
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(0, dp(34), weight).apply {
                setMargins(dp(2), dp(2), dp(2), dp(4))
            }
        }

    private fun key(value: String, weight: Float, special: Boolean = false, height: Int = keyHeight(), action: () -> Unit) =
        text(value, if (value.length > 8) 12f else 17f, special).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            background = shape(if (special) accent() else surface(), 12)
            setTextColor(if (special) contrast(accent()) else foreground())
            setOnClickListener { vibrate(); action() }
            layoutParams = LinearLayout.LayoutParams(0, dp(height), weight).apply {
                setMargins(dp(2), dp(3), dp(2), dp(3))
            }
        }

    private fun text(value: String, size: Float, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size
        typeface = if (bold) Typeface.create("sans-serif-medium", 0) else Typeface.create("sans-serif", 0)
        setTextColor(foreground())
        setPadding(dp(4), 0, dp(4), 0)
    }

    private fun shape(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dark() = prefs.getBoolean("dark_theme", false)
    private fun accent() = try { Color.parseColor(prefs.getString("accent", "#6750A4")) } catch (_: Exception) { Color.rgb(103, 80, 164) }
    private fun surface() = if (dark()) Color.rgb(54, 53, 59) else Color.WHITE
    private fun foreground() = if (dark()) Color.rgb(242, 240, 247) else Color.rgb(31, 31, 36)
    private fun contrast(c: Int) = if ((Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000 > 150) Color.BLACK else Color.WHITE
    private fun keyHeight() = prefs.getInt("key_height", 48).coerceIn(40, 64)
    private fun dp(v: Int) = (v * resources.displayMetrics.density + .5f).toInt()
    private fun refresh() { setInputView(keyboard()) }
    private fun commit(value: String) { currentInputConnection?.commitText(value, 1) }

    private fun deleteOne() {
        val ic = currentInputConnection ?: return
        if (android.os.Build.VERSION.SDK_INT >= 24) ic.deleteSurroundingTextInCodePoints(1, 0)
        else ic.deleteSurroundingText(1, 0)
    }

    private fun enter() {
        val ic = currentInputConnection ?: return
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
    }

    private fun vibrate() {
        if (!prefs.getBoolean("haptics", true)) return
        try {
            val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (android.os.Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(12, 35))
            else v.vibrate(12)
        } catch (_: Exception) { }
    }

    private fun openSettings() {
        startActivity(android.content.Intent(this, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun translate() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString().orEmpty()
        val before = if (selected.isNotBlank()) "" else ic.getTextBeforeCursor(700, 0)?.toString().orEmpty()
        val source = if (selected.isNotBlank()) selected else before.substringAfterLast('\n').trimEnd()
        if (source.isBlank()) {
            Toast.makeText(this, "Выдели текст или напиши строку", Toast.LENGTH_SHORT).show()
            return
        }
        val endpoint = prefs.getString("translate_url", "https://libretranslate.de/translate").orEmpty()
        val apiKey = prefs.getString("translate_key", "").orEmpty()
        val target = if (language == "ru") "en" else "ru"
        Toast.makeText(this, "Перевожу…", Toast.LENGTH_SHORT).show()
        Thread {
            var result: String? = null
            var failure: String? = null
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 7000
                    readTimeout = 10000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                val request = JSONObject().put("q", source).put("source", "auto")
                    .put("target", target).put("format", "text")
                if (apiKey.isNotBlank()) request.put("api_key", apiKey)
                connection.outputStream.use { it.write(request.toString().toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (status !in 200..299) throw IllegalStateException("HTTP $status")
                result = JSONObject(response).optString("translatedText").takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Сервис не вернул перевод")
            } catch (e: Exception) {
                failure = e.message ?: "Не удалось подключиться"
            } finally { connection?.disconnect() }
            handler.post {
                if (result != null) {
                    if (selected.isNotBlank()) currentInputConnection?.commitText(result!!, 1)
                    else {
                        currentInputConnection?.deleteSurroundingText(source.length, 0)
                        currentInputConnection?.commitText(result!!, 1)
                    }
                    Toast.makeText(this, "Готово", Toast.LENGTH_SHORT).show()
                } else Toast.makeText(this, failure ?: "Ошибка перевода", Toast.LENGTH_LONG).show()
            }
        }.start()
    }
}
