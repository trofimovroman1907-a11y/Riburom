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
import android.view.MotionEvent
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
import kotlin.math.abs

/**
 * Riburom IME.
 *
 * The existing InputMethodService and settings contract are kept. The keyboard view
 * is deliberately lightweight: no per-character view rebuilds, consistent key units,
 * and a restrained translucent material treatment.
 */
class RiburomImeService : InputMethodService() {
    private enum class Panel { LETTERS, SYMBOLS, EMOJI, CLIPBOARD }
    private enum class KeyTone { LETTER, FUNCTION, ACTION }

    private var panel = Panel.LETTERS
    private var language = "ru"
    private var capsState = 1 // 0 = lower, 1 = one-shot shift, 2 = caps lock
    private var lastShiftTapAt = 0L
    private var lastSpaceTapAt = 0L
    private var secureField = false
    private var numericField = false

    private val letterLabels = mutableListOf<Pair<TextView, String>>()
    private var shiftKey: TextView? = null
    private var clipboardManager: android.content.ClipboardManager? = null
    private var clipboardListener: android.content.ClipboardManager.OnPrimaryClipChangedListener? = null
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("riburom", Context.MODE_PRIVATE) }

    override fun onCreateInputView(): View = buildKeyboard()

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val type = info?.inputType ?: InputType.TYPE_CLASS_TEXT
        val inputClass = type and InputType.TYPE_MASK_CLASS
        val variation = type and InputType.TYPE_MASK_VARIATION

        secureField =
            (inputClass == InputType.TYPE_CLASS_TEXT && variation in setOf(
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            )) ||
            (inputClass == InputType.TYPE_CLASS_NUMBER &&
                variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)

        numericField = inputClass == InputType.TYPE_CLASS_NUMBER ||
            inputClass == InputType.TYPE_CLASS_PHONE

        val before = if (secureField) "" else
            currentInputConnection?.getTextBeforeCursor(2, 0)?.toString().orEmpty()
        capsState = if (!numericField && (before.isBlank() ||
            before.lastOrNull()?.let { it in charArrayOf('.', '!', '?', '\n') } == true)) 1 else 0
        lastSpaceTapAt = 0L
        if (panel == Panel.CLIPBOARD && secureField) panel = Panel.LETTERS

        updateClipboardObserver()
        setInputView(buildKeyboard())
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        removeClipboardObserver()
        super.onFinishInputView(finishingInput)
    }

    private fun updateClipboardObserver() {
        if (secureField) {
            removeClipboardObserver()
            return
        }
        if (clipboardListener != null) return

        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboardListener = android.content.ClipboardManager.OnPrimaryClipChangedListener {
            try {
                val clip = clipboardManager?.primaryClip ?: return@OnPrimaryClipChangedListener
                if (clip.itemCount == 0) return@OnPrimaryClipChangedListener
                val value = clip.getItemAt(0).coerceToText(this).toString().trim()
                if (value.isBlank() || value.length > 4000) return@OnPrimaryClipChangedListener

                val items = (listOf(value) + clipboardHistory().filterNot { it == value }).take(20)
                val json = JSONArray()
                items.forEach { json.put(it) }
                prefs.edit().putString("clipboard_history", json.toString()).apply()
            } catch (_: Exception) {
                // Clipboard access is optional and must never interrupt typing.
            }
        }
        clipboardManager?.addPrimaryClipChangedListener(clipboardListener!!)
    }

    private fun removeClipboardObserver() {
        clipboardListener?.let { clipboardManager?.removePrimaryClipChangedListener(it) }
        clipboardListener = null
    }

    private fun clipboardHistory(): List<String> = try {
        val array = JSONArray(prefs.getString("clipboard_history", "[]"))
        (0 until array.length()).map { array.getString(it) }
    } catch (_: Exception) {
        emptyList()
    }

    private fun buildKeyboard(): View {
        letterLabels.clear()
        shiftKey = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(6), dp(4), dp(7))
            background = keyboardSurface()
            clipChildren = false
            clipToPadding = false
        }

        root.addView(buildToolbar(), LinearLayout.LayoutParams(-1, dp(42)))

        if (numericField) {
            buildNumberPad(root)
            return root
        }

        when (panel) {
            Panel.LETTERS -> buildLetters(root)
            Panel.SYMBOLS -> buildSymbols(root)
            Panel.EMOJI -> buildEmojiPanel(root)
            Panel.CLIPBOARD -> buildClipboardPanel(root)
        }
        return root
    }

    /**
     * A compact, evenly spaced toolbar. All buttons use the same height and hit area;
     * colour is intentionally neutral rather than using the old saturated purple.
     */
    private fun buildToolbar(): View {
        val bar = row()
        val languageButton = toolbarButton(language.uppercase()) {
            language = if (language == "ru") "en" else "ru"
            panel = Panel.LETTERS
            rebuildKeyboard()
        }
        val emojiButton = toolbarButton("☺") {
            if (panel == Panel.EMOJI) panel = Panel.LETTERS else panel = Panel.EMOJI
            rebuildKeyboard()
        }
        val clipboardButton = toolbarButton("▤") {
            if (secureField) {
                Toast.makeText(this, "Буфер отключён в защищённых полях", Toast.LENGTH_SHORT).show()
            } else {
                panel = if (panel == Panel.CLIPBOARD) Panel.LETTERS else Panel.CLIPBOARD
                rebuildKeyboard()
            }
        }
        val translateButton = toolbarButton("文") { translate() }
        val settingsButton = toolbarButton("⚙") { openSettings() }

        if (secureField) {
            clipboardButton.isEnabled = false
            clipboardButton.alpha = 0.35f
            translateButton.isEnabled = false
            translateButton.alpha = 0.35f
        }

        listOf(languageButton, emojiButton, clipboardButton, translateButton, settingsButton).forEach {
            bar.addView(it, LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            })
        }
        return bar
    }

    private fun buildLetters(root: LinearLayout) {
        if (prefs.getBoolean("number_row", false)) {
            addKeyRow(root, "1234567890".map { char ->
                makeKey(char.toString(), KeyTone.LETTER, 1f) { commit(char.toString()) }
            })
        }

        val firstRow = if (language == "ru")
            listOf("й", "ц", "у", "к", "е", "н", "г", "ш", "щ", "з", "х", "ъ")
        else
            listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")

        val secondRow = if (language == "ru")
            listOf("ф", "ы", "в", "а", "п", "р", "о", "л", "д", "ж", "э")
        else
            listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")

        val thirdRow = if (language == "ru")
            listOf("я", "ч", "с", "м", "и", "т", "ь", "б", "ю")
        else
            listOf("z", "x", "c", "v", "b", "n", "m")

        addLetterRow(root, firstRow)
        addIndentedLetterRow(root, secondRow, if (language == "ru") 0.5f else 0.5f)
        addBottomLetterRow(root, thirdRow)
        addTypingControlsRow(root)
    }

    private fun addLetterRow(root: LinearLayout, letters: List<String>) {
        val views = letters.map { char -> makeLetterKey(char) }
        addKeyRow(root, views)
    }

    private fun addIndentedLetterRow(root: LinearLayout, letters: List<String>, indent: Float) {
        val line = row()
        addSpacer(line, indent)
        letters.forEach { line.addView(makeLetterKey(it), keyParams(1f)) }
        addSpacer(line, indent)
        root.addView(line, rowParams())
    }

    private fun addBottomLetterRow(root: LinearLayout, letters: List<String>) {
        val line = row()
        shiftKey = makeKey(
            if (capsState == 2) "⇪" else "⇧",
            KeyTone.FUNCTION,
            1.5f
        ) { cycleShift() }
        line.addView(shiftKey, keyParams(if (language == "ru") 1.5f else 1.5f))

        letters.forEach { letter ->
            line.addView(makeLetterKey(letter), keyParams(1f))
        }

        val backspace = makeKey("⌫", KeyTone.FUNCTION, 1.5f, onLongClick = { deleteWord() }) {
            deleteOne()
        }
        line.addView(backspace, keyParams(1.5f))
        root.addView(line, rowParams())
    }

    private fun addTypingControlsRow(root: LinearLayout) {
        val line = row()
        line.addView(makeKey("?123", KeyTone.FUNCTION, 1.2f, 13f) {
            panel = Panel.SYMBOLS
            rebuildKeyboard()
        }, keyParams(1.2f))
        line.addView(makeKey(",", KeyTone.LETTER, 0.72f, 18f, onLongClick = { commit("?") }) {
            commit(",")
        }, keyParams(0.72f))
        line.addView(makeKey("☺", KeyTone.FUNCTION, 0.82f, 18f) {
            panel = Panel.EMOJI
            rebuildKeyboard()
        }, keyParams(0.82f))
        line.addView(makeSpacebar(4.25f), keyParams(4.25f))
        line.addView(makeKey(".", KeyTone.LETTER, 0.72f, 18f, onLongClick = { commit("!") }) {
            commit(".")
            capsState = 1
            updateLetterLabels()
        }, keyParams(0.72f))
        line.addView(makeKey(actionLabel(), KeyTone.ACTION, 1.5f, actionTextSize()) {
            performEnter()
        }, keyParams(1.5f))
        root.addView(line, rowParams())
    }

    private fun buildSymbols(root: LinearLayout) {
        addKeyRow(root, listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map {
            makeKey(it, KeyTone.LETTER, 1f) { commit(it) }
        })
        addIndentedTextRow(root, listOf("@", "#", "$", "%", "&", "-", "+", "(", ")", "/"))
        val third = row()
        addSpacer(third, 0.55f)
        listOf("*", "\"","'", ":", ";", "!", "?").forEach { symbol ->
            third.addView(makeKey(symbol, KeyTone.LETTER, 1f) { commit(symbol) }, keyParams(1f))
        }
        third.addView(makeKey("⌫", KeyTone.FUNCTION, 1.3f, onLongClick = { deleteWord() }) { deleteOne() }, keyParams(1.3f))
        addSpacer(third, 0.55f)
        root.addView(third, rowParams())

        val fourth = row()
        fourth.addView(makeKey("ABC", KeyTone.FUNCTION, 1.3f, 13f) {
            panel = Panel.LETTERS
            rebuildKeyboard()
        }, keyParams(1.3f))
        fourth.addView(makeKey("=", KeyTone.LETTER, 0.8f) { commit("=") }, keyParams(0.8f))
        fourth.addView(makeKey("_", KeyTone.LETTER, 0.8f) { commit("_") }, keyParams(0.8f))
        fourth.addView(makeSpacebar(4.1f), keyParams(4.1f))
        fourth.addView(makeKey(".", KeyTone.LETTER, 0.8f) { commit(".") }, keyParams(0.8f))
        fourth.addView(makeKey(actionLabel(), KeyTone.ACTION, 1.5f, actionTextSize()) { performEnter() }, keyParams(1.5f))
        root.addView(fourth, rowParams())
    }

    private fun addIndentedTextRow(root: LinearLayout, values: List<String>) {
        val line = row()
        addSpacer(line, 0.5f)
        values.forEach { value -> line.addView(makeKey(value, KeyTone.LETTER, 1f) { commit(value) }, keyParams(1f)) }
        addSpacer(line, 0.5f)
        root.addView(line, rowParams())
    }

    private fun buildEmojiPanel(root: LinearLayout) {
        val emojiRows = listOf(
            "😀 😃 😄 😁 😆 😅 😂 🙂 🙃",
            "😉 😊 😍 🥰 😎 🤩 🥳 😭 😡",
            "👍 👎 👏 🙌 🙏 ❤️ 💙 ✨ 🔥",
            "🐱 🐶 🐼 🐸 🦊 🐻 🍕 🍓 ⚽"
        )
        emojiRows.forEach { lineText ->
            val line = row()
            lineText.split(" ").forEach { emoji ->
                line.addView(makeKey(emoji, KeyTone.LETTER, 1f, 21f) { commit(emoji) }, keyParams(1f))
            }
            root.addView(line, rowParams())
        }
        val bottom = row()
        bottom.addView(makeKey("ABC", KeyTone.FUNCTION, 1.3f, 13f) {
            panel = Panel.LETTERS
            rebuildKeyboard()
        }, keyParams(1.3f))
        bottom.addView(makeKey("⌫", KeyTone.FUNCTION, 1.2f, onLongClick = { deleteWord() }) { deleteOne() }, keyParams(1.2f))
        bottom.addView(makeSpacebar(3.8f), keyParams(3.8f))
        bottom.addView(makeKey(actionLabel(), KeyTone.ACTION, 1.5f, actionTextSize()) { performEnter() }, keyParams(1.5f))
        root.addView(bottom, rowParams())
    }

    private fun buildClipboardPanel(root: LinearLayout) {
        val items = clipboardHistory()
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (items.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "Скопированный текст появится здесь"
                textSize = 14f
                setTextColor(primaryText())
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(-1, dp(80))
            })
        }
        items.forEach { value ->
            val item = TextView(this).apply {
                text = value.replace("\n", " ").take(110)
                textSize = 14f
                maxLines = 2
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(primaryText())
                setPadding(dp(14), dp(6), dp(14), dp(6))
                background = keyBackground(KeyTone.LETTER)
                setOnClickListener {
                    currentInputConnection?.commitText(value, 1)
                    panel = Panel.LETTERS
                    rebuildKeyboard()
                }
            }
            list.addView(item, LinearLayout.LayoutParams(-1, dp(48)).apply {
                setMargins(dp(2), dp(2), dp(2), dp(3))
            })
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(list)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = row()
        bottom.addView(makeKey("Очистить", KeyTone.FUNCTION, 1.5f, 12f) {
            prefs.edit().remove("clipboard_history").apply()
            rebuildKeyboard()
        }, keyParams(1.5f))
        bottom.addView(makeKey("ABC", KeyTone.ACTION, 1.5f, 13f) {
            panel = Panel.LETTERS
            rebuildKeyboard()
        }, keyParams(1.5f))
        root.addView(bottom, rowParams())
    }

    private fun buildNumberPad(root: LinearLayout) {
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("-", "0", ".")
        )
        rows.forEach { values ->
            val line = row()
            values.forEach { value ->
                line.addView(makeKey(value, KeyTone.LETTER, 1f, 22f) { commit(value) }, keyParams(1f))
            }
            root.addView(line, rowParams())
        }
        val bottom = row()
        bottom.addView(makeKey("⌫", KeyTone.FUNCTION, 1.3f, onLongClick = { deleteWord() }) { deleteOne() }, keyParams(1.3f))
        bottom.addView(makeKey("Готово", KeyTone.ACTION, 2.2f, 13f) { performEnter() }, keyParams(2.2f))
        root.addView(bottom, rowParams())
    }

    private fun makeLetterKey(letter: String): TextView {
        val longPress: (() -> Unit)? = if (letter == "е") {
            { commit(if (capsState > 0) "Ё" else "ё") }
        } else null
        val view = makeKey(displayLetter(letter), KeyTone.LETTER, 1f, 22f, onLongClick = longPress) {
            val value = if (capsState > 0) letter.uppercase() else letter
            currentInputConnection?.commitText(value, 1)
            if (capsState == 1) {
                capsState = 0
                updateLetterLabels()
            }
        }
        letterLabels.add(view to letter)
        return view
    }

    /**
     * Spacebar supports the usual tap-to-insert-space and a horizontal cursor swipe.
     * The gesture is handled here so normal typing still produces a normal click.
     */
    private fun makeSpacebar(weight: Float): TextView {
        val label = if (language == "ru") "Русский" else "English"
        val view = makeKey(label, KeyTone.LETTER, weight, 11f) { insertSpace() }
        var downX = 0f
        var lastX = 0f
        var cursorGesture = false

        view.setOnTouchListener { touched, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    lastX = event.x
                    cursorGesture = false
                    touched.isPressed = true
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!cursorGesture && abs(event.x - downX) > dp(12)) cursorGesture = true
                    if (cursorGesture) {
                        val step = dp(18).coerceAtLeast(1)
                        while (abs(event.x - lastX) >= step) {
                            val direction = if (event.x > lastX) 1 else -1
                            moveCursor(direction)
                            lastX += direction * step
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    touched.isPressed = false
                    if (!cursorGesture) touched.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    touched.isPressed = false
                    true
                }
                else -> true
            }
        }
        return view
    }

    private fun makeKey(
        label: String,
        tone: KeyTone,
        weight: Float,
        textSize: Float = when {
            label.length > 7 -> 10f
            label.length > 4 -> 12f
            tone == KeyTone.LETTER -> 21f
            else -> 17f
        },
        onLongClick: (() -> Unit)? = null,
        action: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            this.textSize = textSize
            maxLines = 1
            includeFontPadding = false
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(if (tone == KeyTone.ACTION) actionText() else primaryText())
            background = keyBackground(tone)
            minHeight = dp(keyHeight())
            isClickable = true
            setOnClickListener {
                vibrate()
                action()
            }
            setOnLongClickListener {
                if (onLongClick != null) {
                    vibrate()
                    onLongClick.invoke()
                    true
                } else {
                    false
                }
            }
            tag = weight
        }
    }

    private fun toolbarButton(label: String, action: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = if (label.length > 2) 12f else 19f
            includeFontPadding = false
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(primaryText())
            background = toolbarButtonBackground()
            setOnClickListener { vibrate(); action() }
        }
    }

    private fun addKeyRow(root: LinearLayout, keys: List<TextView>) {
        val line = row()
        keys.forEach { key ->
            val weight = (key.tag as? Float) ?: 1f
            line.addView(key, keyParams(weight))
        }
        root.addView(line, rowParams())
    }

    private fun addSpacer(line: LinearLayout, weight: Float) {
        line.addView(View(this), LinearLayout.LayoutParams(0, 1, weight))
    }

    private fun row() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        clipChildren = false
        clipToPadding = false
    }

    private fun keyParams(weight: Float) =
        LinearLayout.LayoutParams(0, dp(keyHeight()), weight).apply {
            setMargins(dp(2), dp(3), dp(2), dp(3))
        }

    private fun rowParams() =
        LinearLayout.LayoutParams(-1, dp(keyHeight() + 6))

    private fun displayLetter(letter: String): String =
        if (capsState > 0) letter.uppercase() else letter

    private fun cycleShift() {
        val now = System.currentTimeMillis()
        capsState = when {
            capsState == 0 -> 1
            capsState == 1 && now - lastShiftTapAt < 420 -> 2
            else -> 0
        }
        lastShiftTapAt = now
        updateLetterLabels()
    }

    private fun updateLetterLabels() {
        letterLabels.forEach { (view, letter) ->
            view.text = displayLetter(letter)
        }
        shiftKey?.let {
            it.text = if (capsState == 2) "⇪" else "⇧"
            it.background = keyBackground(if (capsState == 0) KeyTone.FUNCTION else KeyTone.ACTION)
        }
    }

    private fun keyboardSurface(): GradientDrawable {
        val top = if (darkMode()) Color.rgb(35, 41, 49) else Color.rgb(218, 224, 232)
        val bottom = if (darkMode()) Color.rgb(29, 34, 41) else Color.rgb(207, 215, 225)
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)).apply {
            cornerRadius = dp(15).toFloat()
            setStroke(dp(1), if (darkMode()) Color.argb(28, 255, 255, 255) else Color.argb(95, 255, 255, 255))
        }
    }

    /**
     * Glass-like key surface: a restrained translucent gradient and a fine edge,
     * not glow, neon, bubbles, or a blur filter on the letters themselves.
     */
    private fun keyBackground(tone: KeyTone): GradientDrawable {
        val dark = darkMode()
        val colors = when {
            dark && tone == KeyTone.LETTER ->
                intArrayOf(Color.argb(244, 72, 81, 92), Color.argb(232, 55, 64, 75))
            dark && tone == KeyTone.FUNCTION ->
                intArrayOf(Color.argb(228, 62, 72, 84), Color.argb(218, 46, 56, 68))
            dark ->
                intArrayOf(Color.argb(242, 103, 125, 148), Color.argb(228, 79, 99, 122))
            tone == KeyTone.LETTER ->
                intArrayOf(Color.argb(248, 255, 255, 255), Color.argb(238, 244, 247, 251))
            tone == KeyTone.FUNCTION ->
                intArrayOf(Color.argb(244, 226, 232, 239), Color.argb(232, 211, 219, 228))
            else ->
                intArrayOf(Color.argb(246, 190, 207, 225), Color.argb(240, 173, 194, 216))
        }
        val edge = if (dark) Color.argb(65, 255, 255, 255) else Color.argb(205, 255, 255, 255)
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors).apply {
            cornerRadius = dp(8).toFloat()
            setStroke(dp(1), edge)
        }
    }

    private fun toolbarButtonBackground(): GradientDrawable =
        GradientDrawable().apply {
            setColor(if (darkMode()) Color.argb(24, 255, 255, 255) else Color.argb(45, 255, 255, 255))
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), if (darkMode()) Color.argb(35, 255, 255, 255) else Color.argb(95, 255, 255, 255))
        }

    private fun darkMode() = prefs.getBoolean("dark_theme", false)
    private fun primaryText() = if (darkMode()) Color.rgb(246, 248, 251) else Color.rgb(31, 39, 49)
    private fun actionText() = if (darkMode()) Color.WHITE else Color.rgb(29, 43, 58)
    private fun keyHeight() = prefs.getInt("key_height", 46).coerceIn(42, 58)
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
    private fun rebuildKeyboard() { setInputView(buildKeyboard()) }

    private fun commit(value: String) {
        currentInputConnection?.commitText(value, 1)
        if (value.length == 1 && value[0].isLetter() && capsState == 1) {
            capsState = 0
            updateLetterLabels()
        } else if (value in listOf(".", "!", "?", "\n")) {
            capsState = 1
            updateLetterLabels()
        }
    }

    private fun insertSpace() {
        val connection = currentInputConnection ?: return
        val before = connection.getTextBeforeCursor(2, 0)?.toString().orEmpty()
        val now = System.currentTimeMillis()
        val previous = before.dropLast(1).lastOrNull()
        val isDoubleSpace = now - lastSpaceTapAt < 450 &&
            before.endsWith(" ") && previous?.isLetterOrDigit() == true

        if (isDoubleSpace) {
            connection.deleteSurroundingText(1, 0)
            connection.commitText(". ", 1)
            capsState = 1
            updateLetterLabels()
        } else {
            connection.commitText(" ", 1)
        }
        lastSpaceTapAt = now
    }

    private fun moveCursor(direction: Int) {
        val keyCode = if (direction < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        val connection = currentInputConnection ?: return
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun deleteOne() {
        val connection = currentInputConnection ?: return
        if (android.os.Build.VERSION.SDK_INT >= 24) {
            connection.deleteSurroundingTextInCodePoints(1, 0)
        } else {
            connection.deleteSurroundingText(1, 0)
        }
    }

    private fun deleteWord() {
        val connection = currentInputConnection ?: return
        val before = connection.getTextBeforeCursor(500, 0)?.toString().orEmpty()
        if (before.isEmpty()) return
        var start = before.length
        while (start > 0 && before[start - 1].isWhitespace()) start--
        while (start > 0 && !before[start - 1].isWhitespace()) start--
        connection.deleteSurroundingText(before.length - start, 0)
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

    private fun actionTextSize(): Float =
        if (actionLabel().length > 7) 9.5f else if (actionLabel().length > 4) 11f else 18f

    private fun performEnter() {
        val connection = currentInputConnection ?: return
        val action = (currentInputEditorInfo?.imeOptions ?: EditorInfo.IME_ACTION_NONE) and EditorInfo.IME_MASK_ACTION
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            connection.performEditorAction(action)
        } else {
            connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
        capsState = 1
        updateLetterLabels()
    }

    private fun vibrate() {
        if (!prefs.getBoolean("haptics", true)) return
        try {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(VibrationEffect.createOneShot(8, 24))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(8)
            }
        } catch (_: Exception) {
            // Haptics are optional.
        }
    }

    private fun openSettings() {
        startActivity(
            android.content.Intent(this, MainActivity::class.java)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun translate() {
        if (secureField) return
        val connection = currentInputConnection ?: return
        val selected = connection.getSelectedText(0)?.toString().orEmpty()
        val before = if (selected.isNotBlank()) "" else
            connection.getTextBeforeCursor(700, 0)?.toString().orEmpty()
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
            var translated: String? = null
            var failure: String? = null
            var connectionHttp: HttpURLConnection? = null
            try {
                connectionHttp = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 7000
                    readTimeout = 10000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                val request = JSONObject()
                    .put("q", source)
                    .put("source", "auto")
                    .put("target", target)
                    .put("format", "text")
                if (apiKey.isNotBlank()) request.put("api_key", apiKey)
                connectionHttp.outputStream.use {
                    it.write(request.toString().toByteArray(Charsets.UTF_8))
                }
                val status = connectionHttp.responseCode
                val stream = if (status in 200..299) connectionHttp.inputStream else connectionHttp.errorStream
                val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (status !in 200..299) throw IllegalStateException("HTTP $status")
                translated = JSONObject(response).optString("translatedText").takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Сервис не вернул перевод")
            } catch (error: Exception) {
                failure = error.message ?: "Не удалось подключиться"
            } finally {
                connectionHttp?.disconnect()
            }

            handler.post {
                if (translated != null) {
                    if (selected.isNotBlank()) {
                        currentInputConnection?.commitText(translated!!, 1)
                    } else {
                        currentInputConnection?.deleteSurroundingText(source.length, 0)
                        currentInputConnection?.commitText(translated!!, 1)
                    }
                    Toast.makeText(this, "Готово", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, failure ?: "Ошибка перевода", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }
}
