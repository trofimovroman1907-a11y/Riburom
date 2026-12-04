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
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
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
    private var shifted = true
    private var lastSpaceAt = 0L
    private var clipboard: android.content.ClipboardManager? = null
    private var clipListener: android.content.ClipboardManager.OnPrimaryClipChangedListener? = null
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("riburom", Context.MODE_PRIVATE) }

    override fun onCreateInputView(): View = keyboard()

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val type = info?.inputType ?: InputType.TYPE_CLASS_TEXT
        val variation = type and InputType.TYPE_MASK_VARIATION
        val password = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        val before = if (password) "" else currentInputConnection?.getTextBeforeCursor(2, 0)?.toString().orEmpty()
        shifted = before.isBlank() || (before.lastOrNull()?.let { it in charArrayOf('.', '!', '?', '\n') } == true)
        lastSpaceAt = 0L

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
        refresh()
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
            setPadding(dp(6), dp(6), dp(6), dp(8))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                if (dark()) intArrayOf(Color.rgb(29, 31, 40), Color.rgb(45, 43, 58))
                else intArrayOf(Color.rgb(222, 229, 241), Color.rgb(239, 230, 242))
            )
        }

        val bar = row()
        bar.addView(tool("Riburom", 1.15f) { openSettings() })
        bar.addView(tool(language.uppercase(), .52f) {
            language = if (language == "ru") "en" else "ru"
            panel = Panel.LETTERS
            refresh()
        })
        bar.addView(tool("▤", .52f) { panel = Panel.CLIPBOARD; refresh() })
        bar.addView(tool("◀", .42f) { moveCursor(-1) })
        bar.addView(tool("▶", .42f) { moveCursor(1) })
        bar.addView(tool("⇄", .52f) { translate() })
        bar.addView(tool("⚙", .48f) { openSettings() })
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
        val numbers = row()
        "1234567890".forEach { digit ->
            numbers.addView(key(digit.toString(), 1f, height = 34, size = 14f) { commit(digit.toString()) })
        }
        root.addView(numbers, LinearLayout.LayoutParams(-1, dp(38)))

        val rows = if (language == "ru")
            listOf("ё й ц у к е н г ш щ з х ъ", "ф ы в а п р о л д ж э", "я ч с м и т ь б ю")
        else listOf("q w e r t y u i o p", "a s d f g h j k l", "z x c v b n m")

        rows.forEachIndexed { index, value ->
            val line = row()
            if (index == 2) line.addView(key(if (shifted) "⇧" else "⬆", 1.15f, true) {
                shifted = !shifted
                refresh()
            })
            value.split(" ").forEach { char ->
                val shown = if (shifted) char.uppercase() else char
                line.addView(key(shown, 1f) {
                    commit(shown)
                    if (shifted) { shifted = false; refresh() }
                })
            }
            if (index == 2) line.addView(key("⌫", 1.15f, true, longAction = { deleteWord() }) {
                deleteOne()
            })
            root.addView(line, LinearLayout.LayoutParams(-1, dp(keyHeight())))
        }

        val bottom = row()
        bottom.addView(key("?123", .95f, true) { panel = Panel.SYMBOLS; refresh() })
        bottom.addView(key("🌐", .62f, true) {
            language = if (language == "ru") "en" else "ru"
            shifted = false
            refresh()
        })
        bottom.addView(key("☺", .62f, true) { panel = Panel.EMOJI; refresh() })
        bottom.addView(key(",", .48f) { commit(",") })
        bottom.addView(key("Пробел", 2.45f, height = keyHeight(), size = 14f) { space() })
        bottom.addView(key(".", .48f, longAction = { commit("...") }) { commit(".") })
        bottom.addView(key(actionLabel(), .9f, true) { enter() })
        root.addView(bottom, LinearLayout.LayoutParams(-1, dp(keyHeight())))
    }

    private fun symbols(root: LinearLayout) {
        val rows = listOf(
            "1 2 3 4 5 6 7 8 9 0",
            "@ # % & - + ( ) /",
            "* \" ' : ; ! ?",
            "_ = [ ] { } \\ | ~"
        )
        rows.forEach { value ->
            val line = row()
            value.split(" ").forEach { symbol -> line.addView(key(symbol, 1f) { commit(symbol) }) }
            root.addView(line, LinearLayout.LayoutParams(-1, dp(keyHeight())))
        }
        val bottom = row()
        bottom.addView(key("ABC", 1f, true) { panel = Panel.LETTERS; refresh() })
        bottom.addView(key("☺", .75f, true) { panel = Panel.EMOJI; refresh() })
        bottom.addView(key("⌫", .9f, true, longAction = { deleteWord() }) { deleteOne() })
        bottom.addView(key("Пробел", 2.5f, size = 14f) { space() })
        bottom.addView(key(actionLabel(), .95f, true) { enter() })
        root.addView(bottom, LinearLayout.LayoutParams(-1, dp(keyHeight())))
    }

    private fun emojis(root: LinearLayout) {
        listOf(
            "😀 😃 😄 😁 😆 😅 😂 🙂 🙃",
            "😉 😊 😍 🥰 😎 🤩 🥳 😭 😡",
            "👍 👎 👏 🙌 🙏 ❤️ 💙 ✨ 🔥",
            "🐱 🐶 🐼 🐸 🦊 🐻 🍕 🍓 ⚽"
        ).forEach { value ->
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
            list.addView(key(value.replace("\n", " ").take(75), 1f, false, 44, 13f) {
                commit(value)
                panel = Panel.LETTERS
                refresh()
            })
        }
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        val bottom = row()
        bottom.addView(key("Очистить", 1f, true) {
            prefs.edit().remove("clipboard_history").apply()
            refresh()
        })
        bottom.addView(key("Назад", 1f, true) { panel = Panel.LETTERS; refresh() })
        root.addView(bottom, LinearLayout.LayoutParams(-1, dp(46)))
    }

    private fun row() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
    }

    private fun glass(special: Boolean, radius: Int): GradientDrawable {
        val base = accent()
        val light = Color.argb(224, 255, 255, 255)
        val darkBase = Color.argb(150, 74, 76, 91)
        val start = if (special) Color.argb(205, Color.red(base), Color.green(base), Color.blue(base))
            else if (dark()) darkBase else light
        val end = if (special) Color.argb(175, Color.red(base), Color.green(base), Color.blue(base))
            else if (dark()) Color.argb(112, 52, 54, 68) else Color.argb(185, 241, 245, 252)
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(start, end)).apply {
            cornerRadius = dp(radius).toFloat()
            setStroke(dp(1), if (dark()) Color.argb(75, 255, 255, 255) else Color.argb(190, 255, 255, 255))
        }
    }

    private fun tool(value: String, weight: Float, action: () -> Unit) =
        text(value, 13f, true).apply {
            gravity = Gravity.CENTER
            background = glass(true, 18)
            setTextColor(contrast(accent()))
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(0, dp(34), weight).apply {
                setMargins(dp(2), dp(2), dp(2), dp(4))
            }
        }

    private fun key(
        value: String,
        weight: Float,
        special: Boolean = false,
        height: Int = keyHeight(),
        size: Float = if (value.length > 8) 12f else 17f,
        longAction: (() -> Unit)? = null,
        action: () -> Unit
    ) = text(value, size, special).apply {
        gravity = Gravity.CENTER
        maxLines = 1
        background = glass(special, 13)
        setTextColor(if (special) contrast(accent()) else foreground())
        setShadowLayer(1.2f, 0f, dp(1).toFloat(), if (dark()) Color.argb(70, 0, 0, 0) else Color.argb(35, 40, 45, 60))
        setOnClickListener { vibrate(); action() }
        setOnLongClickListener {
            if (longAction != null) {
                vibrate()
                longAction.invoke()
                true
            } else false
        }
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

    private fun dark() = prefs.getBoolean("dark_theme", false)
    private fun accent() = try {
        Color.parseColor(prefs.getString("accent", "#6750A4"))
    } catch (_: Exception) { Color.rgb(103, 80, 164) }

    private fun foreground() = if (dark()) Color.rgb(248, 246, 255) else Color.rgb(35, 37, 46)
    private fun contrast(c: Int) =
        if ((Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000 > 150) Color.BLACK else Color.WHITE
    private fun keyHeight() = prefs.getInt("key_height", 46).coerceIn(40, 64)
    private fun dp(v: Int) = (v * resources.displayMetrics.density + .5f).toInt()
    private fun refresh() { setInputView(keyboard()) }
    private fun commit(value: String) { currentInputConnection?.commitText(value, 1) }

    private fun space() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(2, 0)?.toString().orEmpty()
        val now = System.currentTimeMillis()
        if (now - lastSpaceAt < 450 && before.endsWith(" ") && before.length >= 2 &&
            before[before.length - 2].isLetterOrDigit()) {
            ic.deleteSurroundingText(1, 0)
            ic.commitText(". ", 1)
            shifted = true
            refresh()
        } else {
            ic.commitText(" ", 1)
        }
        lastSpaceAt = now
    }

    private fun deleteOne() {
        val ic = currentInputConnection ?: return
        if (android.os.Build.VERSION.SDK_INT >= 24) ic.deleteSurroundingTextInCodePoints(1, 0)
        else ic.deleteSurroundingText(1, 0)
    }

    private fun deleteWord() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(500, 0)?.toString().orEmpty()
        if (before.isEmpty()) return
        val count = before.length - (before.indexOfLast { it.isWhitespace() } + 1)
        ic.deleteSurroundingText(if (count > 0) count else 1, 0)
    }

    private fun moveCursor(direction: Int) {
        val code = if (direction < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        currentInputConnection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        currentInputConnection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun actionLabel(): String {
        val action = (currentInputEditorInfo?.imeOptions ?: EditorInfo.IME_ACTION_NONE) and EditorInfo.IME_MASK_ACTION
        return when (action) {
            EditorInfo.IME_ACTION_GO -> "Перейти"
            EditorInfo.IME_ACTION_SEARCH -> "Поиск"
            EditorInfo.IME_ACTION_SEND -> "Отправить"
            EditorInfo.IME_ACTION_NEXT -> "Далее"
            EditorInfo.IME_ACTION_DONE -> "Готово"
            else -> "↵"
        }
    }

    private fun enter() {
        val ic = currentInputConnection ?: return
        val action = (currentInputEditorInfo?.imeOptions ?: EditorInfo.IME_ACTION_NONE) and EditorInfo.IME_MASK_ACTION
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }

    private fun vibrate() {
        if (!prefs.getBoolean("haptics", true)) return
        try {
            val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (android.os.Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(10, 28))
            else v.vibrate(10)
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
