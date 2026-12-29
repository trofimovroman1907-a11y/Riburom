package com.riburom.keyboard

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

class RiburomImeService : InputMethodService() {

    private enum class Panel { LETTERS, SYMBOLS, EMOJI, CLIPBOARD, TEXT_EDIT }
    private enum class KeyTone { LETTER, FUNCTION, ACTION }
    private enum class OneHanded { OFF, RIGHT, LEFT }

    private var panel = Panel.LETTERS
    private var symbolsPage = 1
    private var language = "ru"
    private var capsState = 1 // 0 = lower, 1 = shift, 2 = caps lock
    private var oneHanded = OneHanded.OFF
    private var textSelectMode = false

    private var lastShiftTapAt = 0L
    private var lastSpaceTapAt = 0L
    private var secureField = false
    private var numericField = false
    private var emojiCategory = 1

    private var spellSession: SpellCheckerSession? = null
    private var requestedWord = ""
    private var suggestions = emptyList<String>()
    private var forceToolbar = false
    private var lastDeletedSwipeText: String? = null
    private var recentClipChip: String? = null
    private var recentClipTime = 0L

    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("riburom", Context.MODE_PRIVATE) }
    private val popups by lazy { KeyPopupController(this) }
    private lateinit var palette: GboardPalette

    private val letterLabels = mutableListOf<Pair<TextView, String>>()
    private var shiftKeyView: FrameLayout? = null
    private var shiftIconView: ImageView? = null
    private var topToolbarRow: LinearLayout? = null
    private var topSuggestionRow: LinearLayout? = null
    private val suggestionViews = mutableListOf<TextView>()
    private var clipChipView: TextView? = null

    private var clipboardManager: ClipboardManager? = null
    private var clipboardListener: ClipboardManager.OnPrimaryClipChangedListener? = null
    private val suggestionRequest = Runnable { requestSystemSuggestions() }

    private val spellListener = object : SpellCheckerSession.SpellCheckerSessionListener {
        override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
            val candidates = LinkedHashSet<String>()
            results?.forEach { info ->
                for (i in 0 until info.suggestionsCount) {
                    val value = info.getSuggestionAt(i)?.trim().orEmpty()
                    if (value.isNotBlank()) candidates.add(value)
                    if (candidates.size >= 3) break
                }
            }
            handler.post {
                if (!secureField && currentWord().equals(requestedWord, ignoreCase = true) && candidates.isNotEmpty()) {
                    val merged = LinkedHashSet<String>(suggestions)
                    merged.addAll(candidates)
                    suggestions = merged.take(3)
                    refreshTopStrip()
                }
            }
        }

        override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {}
    }

    private val emojiCategories = listOf(
        "Недавние" to emptyList(),
        "Смайлы" to listOf(
            "😀","😃","😄","😁","😆","😅","😂","🤣","🥲","☺️","😊","😇","🙂","🙃","😉","😌",
            "😍","🥰","😘","😗","😙","😚","😋","😛","😜","🤪","😝","🤑","🤗","🤭","🫢","🫣",
            "🤫","🤔","🫡","🤐","🤨","😐","😑","😶","🫥","😶‍🌫️","😏","😒","🙄","😬","😮‍💨",
            "🤥","😔","😪","🤤","😴","😷","🤒","🤕","🤢","🤮","🤧","🥵","🥶","🥴","😵‍💫",
            "🤯","🥳","🥸","😎","🤓","🧐","😕","🫤","😟","🙁","☹️","😮","😯","😲","😳","🥺",
            "🥹","😦","😧","😨","😰","😥","😢","😭","😱","😖","😣","😞","😓","😩","😫","🥱",
            "😤","😡","😠","🤬","😈","👿","💀","☠️","💩","🤡","👹","👺","👻","👽","👾","🤖",
            "🎃","😺","😸","😹","😻","😼","😽","🙀","😿","😾"
        ),
        "Жесты" to listOf(
            "👋","🤚","🖐️","✋","🖖","👌","🤌","🤏","✌️","🤞","🫰","🤟","🤘","🤙","👈","👉",
            "👆","👇","☝️","🫵","👍","👎","✊","👊","🤛","🤜","👏","🙌","🫶","🤲","🤝","🙏",
            "✍️","💅","🤳","💪","👀","👁️","🧠","🫀","👶","🧒","👦","👧","🧑","👨","👩","🧑‍💻"
        ),
        "Животные" to listOf(
            "🐶","🐱","🐭","🐹","🐰","🦊","🐻","🐼","🐻‍❄️","🐨","🐯","🦁","🐮","🐷","🐸","🐵",
            "🙈","🙉","🙊","🐒","🐔","🐧","🐦","🐤","🦆","🦅","🦉","🦇","🐺","🐴","🦄","🐝",
            "🦋","🐌","🐞","🐢","🐍","🦖","🐙","🐬","🐳","🦈","🐊","🐘","🦒","🦘","🐕","🐈"
        ),
        "Еда" to listOf(
            "🍏","🍎","🍊","🍋","🍌","🍉","🍇","🍓","🍒","🍑","🥭","🍍","🥑","🍅","🌶️","🌽",
            "🍞","🥐","🧀","🥚","🍳","🥞","🥓","🍔","🍟","🍕","🌭","🥪","🌮","🌯","🥗","🍝",
            "🍜","🍣","🍱","🥟","🍚","🍦","🍩","🍪","🎂","🍰","🍫","🍬","🍭","☕","🍵","🧃","🥤"
        ),
        "Спорт" to listOf(
            "⚽","🏀","🏈","⚾","🎾","🏐","🎱","🏓","🏸","🏒","🥊","🥋","🛹","⛷️","🏂","🏋️",
            "🏆","🥇","🥈","🥉","🏅","🎮","🕹️","🎲","🎯","🎳","🎨","🎬","🎤","🎧","🎸","🎹"
        ),
        "Объекты" to listOf(
            "⌚","📱","💻","⌨️","🖥️","📷","🎥","🔍","💡","🔦","📚","📝","💰","💳","✉️","📦",
            "🔑","🔒","🔓","🎁","🎈","🎉","🎊","🪄","🔥","⚡","⭐","🌟","✨","🌈","☀️","🌙","❄️"
        ),
        "Символы" to listOf(
            "❤️","🧡","💛","💚","💙","🩵","💜","🖤","🤍","💔","❤️‍🔥","💕","💖","💘","💯","💢",
            "💥","💫","💬","💭","💤","✅","❌","⚠️","➕","➖","‼️","⁉️","❓","❗","🔴","🟢","🔵"
        )
    )

    override fun onCreateInputView(): View = buildKeyboard()

    override fun onStartInput(info: EditorInfo?, restarting: Boolean) {
        super.onStartInput(info, restarting)
        language = prefs.getString("last_lang", "ru") ?: "ru"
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

        val autoCap = prefs.getBoolean("auto_caps", true)
        val before = if (secureField) "" else
            currentInputConnection?.getTextBeforeCursor(2, 0)?.toString().orEmpty()
        capsState = if (autoCap && !numericField && (before.isBlank() ||
            before.lastOrNull()?.let { it in charArrayOf('.', '!', '?', '\n') } == true)) 1 else 0

        suggestions = emptyList()
        requestedWord = ""
        lastDeletedSwipeText = null
        forceToolbar = false
        textSelectMode = false
        handler.removeCallbacks(suggestionRequest)
        if (!secureField && !numericField) openSpellChecker() else closeSpellChecker()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (panel == Panel.CLIPBOARD && secureField) panel = Panel.LETTERS
        updateClipboardObserver()
        configureImeWindow()
        setInputView(buildKeyboard())
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        popups.dismissAll()
        removeClipboardObserver()
        handler.removeCallbacks(suggestionRequest)
        super.onFinishInputView(finishingInput)
    }

    override fun onFinishInput() {
        popups.dismissAll()
        closeSpellChecker()
        super.onFinishInput()
    }

    private fun configureImeWindow() {
        try {
            palette = GboardTheme.resolve(this, prefs)
            val imeWindow = window?.window ?: return
            imeWindow.setBackgroundDrawable(ColorDrawable(palette.boardBg))
            imeWindow.navigationBarColor = palette.boardBg
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                var flags = imeWindow.decorView.systemUiVisibility
                flags = if (!palette.isDark) {
                    flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                } else {
                    flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
                }
                @Suppress("DEPRECATION")
                imeWindow.decorView.systemUiVisibility = flags
            }
        } catch (_: Exception) {
        }
    }

    private fun openSpellChecker() {
        closeSpellChecker()
        try {
            val manager = getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as? TextServicesManager ?: return
            val locale = Locale.forLanguageTag(if (language == "ru") "ru-RU" else "en-US")
            spellSession = manager.newSpellCheckerSession(null, locale, spellListener, false)
        } catch (_: Exception) {
            spellSession = null
        }
    }

    private fun closeSpellChecker() {
        try { spellSession?.close() } catch (_: Exception) {}
        spellSession = null
    }

    private fun currentWord(): String {
        if (secureField || numericField) return ""
        val before = currentInputConnection?.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        return before.takeLastWhile { it.isLetter() || it == '\'' || it == '’' || it == '-' }
    }

    private fun scheduleSuggestions() {
        if (secureField || numericField || panel != Panel.LETTERS) return
        val word = currentWord()
        if (word.isEmpty()) {
            suggestions = emptyList()
            forceToolbar = false
            refreshTopStrip()
            return
        }
        forceToolbar = false
        lastDeletedSwipeText = null
        suggestions = KeyMaps.suggest(word, language, prefs)
        refreshTopStrip()
        if (word.length >= 2 && spellSession != null) {
            requestedWord = word
            handler.removeCallbacks(suggestionRequest)
            handler.postDelayed(suggestionRequest, 110L)
        }
    }

    private fun requestSystemSuggestions() {
        val word = requestedWord
        if (word.length < 2 || secureField) return
        try {
            spellSession?.getSuggestions(TextInfo(word), 3)
        } catch (_: Exception) {
        }
    }

    private fun refreshTopStrip() {
        val toolbar = topToolbarRow ?: return
        val sugRow = topSuggestionRow ?: return
        val clipChip = clipChipView

        val now = System.currentTimeMillis()
        val clipValid = !secureField && !numericField && panel == Panel.LETTERS &&
            !recentClipChip.isNullOrBlank() && (now - recentClipTime < 90_000L)
        val hasUndo = !lastDeletedSwipeText.isNullOrEmpty() && panel == Panel.LETTERS
        val hasSuggestions = suggestions.isNotEmpty() && panel == Panel.LETTERS && !secureField && !numericField

        val showSuggestions = !forceToolbar && (hasUndo || hasSuggestions)
        toolbar.visibility = if (showSuggestions) View.GONE else View.VISIBLE
        sugRow.visibility = if (showSuggestions) View.VISIBLE else View.GONE

        if (clipChip != null) {
            if (clipValid && !showSuggestions) {
                clipChip.visibility = View.VISIBLE
                clipChip.text = recentClipChip!!.replace("\n", " ").take(26)
            } else {
                clipChip.visibility = View.GONE
            }
        }

        if (showSuggestions) {
            val items = if (hasUndo) listOf("↩ " + lastDeletedSwipeText!!.trim().take(18)) else suggestions
            val ordered = when (items.size) {
                1 -> listOf("", items[0], "")
                2 -> listOf(items[1], items[0], "")
                else -> listOf(items[1], items[0], items[2])
            }
            suggestionViews.forEachIndexed { i, tv ->
                val textVal = ordered.getOrNull(i).orEmpty()
                tv.text = textVal
                tv.typeface = if (i == 1) Typeface.create("sans-serif-medium", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
                tv.setTextColor(if (i == 1) palette.keyText else palette.hintText)
                tv.visibility = if (textVal.isBlank()) View.INVISIBLE else View.VISIBLE
                tv.tag = if (hasUndo && i == 1) "__UNDO__" else textVal
            }
        }
    }

    private fun applySuggestion(tagVal: String) {
        if (tagVal == "__UNDO__") {
            val restore = lastDeletedSwipeText ?: return
            currentInputConnection?.commitText(restore, 1)
            lastDeletedSwipeText = null
            refreshTopStrip()
            return
        }
        val word = currentWord()
        if (tagVal.isBlank()) return
        if (word.isNotBlank()) {
            currentInputConnection?.deleteSurroundingText(word.length, 0)
        }
        currentInputConnection?.commitText(tagVal + " ", 1)
        KeyMaps.learnWord(tagVal, language, prefs)
        suggestions = emptyList()
        refreshTopStrip()
    }

    private fun updateClipboardObserver() {
        if (secureField) {
            removeClipboardObserver()
            return
        }
        if (clipboardListener != null) return
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboardListener = ClipboardManager.OnPrimaryClipChangedListener {
            try {
                val clip = clipboardManager?.primaryClip ?: return@OnPrimaryClipChangedListener
                if (clip.itemCount == 0) return@OnPrimaryClipChangedListener
                val value = clip.getItemAt(0).coerceToText(this).toString().trim()
                if (value.isBlank() || value.length > 4000) return@OnPrimaryClipChangedListener
                addClipboardItem(value)
                recentClipChip = value
                recentClipTime = System.currentTimeMillis()
                handler.post { refreshTopStrip() }
            } catch (_: Exception) {
            }
        }
        clipboardManager?.addPrimaryClipChangedListener(clipboardListener!!)
    }

    private fun removeClipboardObserver() {
        clipboardListener?.let { clipboardManager?.removePrimaryClipChangedListener(it) }
        clipboardListener = null
    }

    private fun readJsonList(key: String): List<String> = try {
        val array = JSONArray(prefs.getString(key, "[]"))
        (0 until array.length()).map { array.getString(it) }
    } catch (_: Exception) { emptyList() }

    private fun writeJsonList(key: String, values: List<String>) {
        val array = JSONArray()
        values.forEach { array.put(it) }
        prefs.edit().putString(key, array.toString()).apply()
    }

    private fun addClipboardItem(value: String) {
        val pinned = readJsonList("clipboard_pinned")
        val history = (listOf(value) + readJsonList("clipboard_history").filterNot { it == value || it in pinned }).take(30)
        writeJsonList("clipboard_history", history)
    }

    private fun clipboardHistory(): List<String> {
        val pinned = readJsonList("clipboard_pinned")
        val history = readJsonList("clipboard_history").filterNot { it in pinned }
        return (pinned + history).distinct().take(35)
    }

    private fun togglePinnedClip(value: String) {
        val pinned = readJsonList("clipboard_pinned").toMutableList()
        if (value in pinned) pinned.remove(value) else pinned.add(0, value)
        writeJsonList("clipboard_pinned", pinned.take(8))
        rebuildKeyboard()
    }

    private fun deleteClipboardItem(value: String) {
        writeJsonList("clipboard_history", readJsonList("clipboard_history").filterNot { it == value })
        writeJsonList("clipboard_pinned", readJsonList("clipboard_pinned").filterNot { it == value })
        rebuildKeyboard()
    }

    private fun clearClipboard() {
        prefs.edit().remove("clipboard_history").remove("clipboard_pinned").apply()
        recentClipChip = null
        rebuildKeyboard()
    }

    private fun addRecentEmoji(value: String) {
        val recent = (listOf(value) + readJsonList("emoji_recent").filterNot { it == value }).take(40)
        writeJsonList("emoji_recent", recent)
    }

    private fun buildKeyboard(): View {
        popups.dismissAll()
        palette = GboardTheme.resolve(this, prefs)
        letterLabels.clear()
        shiftKeyView = null
        shiftIconView = null
        suggestionViews.clear()
        topToolbarRow = null
        topSuggestionRow = null
        clipChipView = null

        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(palette.boardBg)
            clipChildren = false
            clipToPadding = false
        }

        val board = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(3), dp(2), dp(3), dp(6))
            setBackgroundColor(palette.boardBg)
            clipChildren = false
            clipToPadding = false
        }

        board.addView(buildTopStrip(), LinearLayout.LayoutParams(-1, dp(42)))

        when {
            numericField -> buildNumberPad(board)
            else -> when (panel) {
                Panel.LETTERS -> buildLetters(board)
                Panel.SYMBOLS -> buildSymbols(board)
                Panel.EMOJI -> buildEmojiPanel(board)
                Panel.CLIPBOARD -> buildClipboardPanel(board)
                Panel.TEXT_EDIT -> buildTextEditPanel(board)
            }
        }

        if (oneHanded == OneHanded.OFF) {
            outer.addView(board, LinearLayout.LayoutParams(-1, -2))
        } else {
            val sidePanel = buildOneHandedSidePanel()
            val sideW = (resources.displayMetrics.widthPixels * 0.17f).toInt().coerceAtLeast(dp(56))
            if (oneHanded == OneHanded.RIGHT) {
                outer.addView(sidePanel, LinearLayout.LayoutParams(sideW, -1))
                outer.addView(board, LinearLayout.LayoutParams(0, -2, 1f))
            } else {
                outer.addView(board, LinearLayout.LayoutParams(0, -2, 1f))
                outer.addView(sidePanel, LinearLayout.LayoutParams(sideW, -1))
            }
        }
        refreshTopStrip()
        return outer
    }

    private fun buildOneHandedSidePanel(): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(8), dp(4), dp(8))
            addView(sideControlButton("⤢", "Полный экран") {
                oneHanded = OneHanded.OFF
                rebuildKeyboard()
            }, LinearLayout.LayoutParams(dp(44), dp(44)).apply { bottomMargin = dp(12) })
            addView(sideControlButton(if (oneHanded == OneHanded.RIGHT) "←" else "→", "Перенести сторону") {
                oneHanded = if (oneHanded == OneHanded.RIGHT) OneHanded.LEFT else OneHanded.RIGHT
                rebuildKeyboard()
            }, LinearLayout.LayoutParams(dp(44), dp(44)))
        }
    }

    private fun sideControlButton(symbol: String, desc: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = symbol
            textSize = 20f
            gravity = Gravity.CENTER
            contentDescription = desc
            setTextColor(palette.toolbarIcon)
            background = GboardTheme.keyDrawable(palette.funcKeyBg, 0, palette.ripple, dp(22).toFloat(), 0, true)
            setOnClickListener { vibrate(); onClick() }
        }
    }

    private fun buildTopStrip(): View {
        val frame = FrameLayout(this).apply {
            setBackgroundColor(palette.stripBg)
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        toolbar.addView(toolbarIcon(R.drawable.ic_emoji, "Эмодзи", panel == Panel.EMOJI) {
            panel = if (panel == Panel.EMOJI) Panel.LETTERS else Panel.EMOJI
            rebuildKeyboard()
        }, toolbarItemParams())
        toolbar.addView(toolbarIcon(R.drawable.ic_clipboard, "Буфер обмена", panel == Panel.CLIPBOARD) {
            if (secureField) {
                Toast.makeText(this, "Буфер отключён в паролях", Toast.LENGTH_SHORT).show()
            } else {
                panel = if (panel == Panel.CLIPBOARD) Panel.LETTERS else Panel.CLIPBOARD
                rebuildKeyboard()
            }
        }, toolbarItemParams())
        toolbar.addView(toolbarIcon(R.drawable.ic_text_edit, "Редактор текста", panel == Panel.TEXT_EDIT) {
            panel = if (panel == Panel.TEXT_EDIT) Panel.LETTERS else Panel.TEXT_EDIT
            rebuildKeyboard()
        }, toolbarItemParams())
        toolbar.addView(toolbarIcon(R.drawable.ic_translate, "Переводчик", false) { translate() }, toolbarItemParams())
        toolbar.addView(toolbarIcon(R.drawable.ic_one_handed, "Одной рукой", oneHanded != OneHanded.OFF) {
            oneHanded = if (oneHanded == OneHanded.OFF) OneHanded.RIGHT else OneHanded.OFF
            rebuildKeyboard()
        }, toolbarItemParams())
        toolbar.addView(toolbarIcon(R.drawable.ic_settings, "Настройки", false) { openSettings() }, toolbarItemParams())

        val clipChip = TextView(this).apply {
            textSize = 13f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(4))
            setTextColor(palette.keyText)
            background = GboardTheme.keyDrawable(palette.keyBg, 0, palette.ripple, dp(16).toFloat(), 0, true)
            visibility = View.GONE
            setOnClickListener {
                val textToPaste = recentClipChip ?: return@setOnClickListener
                vibrate()
                currentInputConnection?.commitText(textToPaste, 1)
                recentClipChip = null
                refreshTopStrip()
            }
        }
        clipChipView = clipChip
        toolbar.addView(clipChip, LinearLayout.LayoutParams(-2, dp(30)).apply {
            setMargins(dp(4), 0, dp(4), 0)
        })

        val sugRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }
        val backToTools = TextView(this).apply {
            text = "‹"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(palette.toolbarIcon)
            background = GboardTheme.keyDrawable(0, 0, palette.ripple, dp(18).toFloat(), 0, false)
            setOnClickListener {
                vibrate()
                forceToolbar = true
                refreshTopStrip()
            }
        }
        sugRow.addView(backToTools, LinearLayout.LayoutParams(dp(34), dp(34)))

        repeat(3) { i ->
            if (i > 0) {
                sugRow.addView(View(this).apply { setBackgroundColor(palette.divider) }, LinearLayout.LayoutParams(dp(1), dp(18)))
            }
            val tv = TextView(this).apply {
                gravity = Gravity.CENTER
                textSize = 15f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                includeFontPadding = false
                background = GboardTheme.keyDrawable(0, 0, palette.ripple, dp(8).toFloat(), 0, false)
                setOnClickListener {
                    val value = (tag as? String).orEmpty()
                    if (value.isNotBlank()) {
                        vibrate()
                        applySuggestion(value)
                    }
                }
            }
            suggestionViews.add(tv)
            sugRow.addView(tv, LinearLayout.LayoutParams(0, dp(36), 1f))
        }

        topToolbarRow = toolbar
        topSuggestionRow = sugRow
        frame.addView(toolbar, FrameLayout.LayoutParams(-1, -1))
        frame.addView(sugRow, FrameLayout.LayoutParams(-1, -1))
        return frame
    }

    private fun toolbarIcon(iconRes: Int, desc: String, active: Boolean, action: () -> Unit): ImageView {
        return ImageView(this).apply {
            setImageResource(iconRes)
            imageTintList = ColorStateList.valueOf(if (active) palette.actionKeyBg else palette.toolbarIcon)
            contentDescription = desc
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(7), dp(7), dp(7), dp(7))
            background = GboardTheme.keyDrawable(
                if (active) palette.toolbarActiveBg else Color.TRANSPARENT,
                0,
                palette.ripple,
                dp(18).toFloat(),
                0,
                active
            )
            setOnClickListener {
                vibrate()
                action()
            }
        }
    }

    private fun toolbarItemParams() = LinearLayout.LayoutParams(0, dp(34), 1f).apply {
        setMargins(dp(2), dp(2), dp(2), dp(2))
    }

    private fun buildLetters(root: LinearLayout) {
        if (prefs.getBoolean("number_row", false)) {
            addKeyRow(root, "1234567890".map { ch ->
                makeActionOrFuncKey(ch.toString(), KeyTone.LETTER, 1f, 18f) { commit(ch.toString()) }
            }, heightDp = (keyHeight() * 0.78f).toInt())
        }

        val r1 = if (language == "ru") KeyMaps.ruRow1 else KeyMaps.enRow1
        val r2 = if (language == "ru") KeyMaps.ruRow2 else KeyMaps.enRow2
        val r3 = if (language == "ru") KeyMaps.ruRow3 else KeyMaps.enRow3

        addKeyRow(root, r1.map { makeLetterKey(it) })

        if (language == "ru") {
            addKeyRow(root, r2.map { makeLetterKey(it) })
        } else {
            val line2 = row()
            addSpacer(line2, 0.5f)
            r2.forEach { line2.addView(makeLetterKey(it), keyParams(1f)) }
            addSpacer(line2, 0.5f)
            root.addView(line2, rowParams())
        }

        val row3 = row()
        val shiftW = if (language == "ru") 1.25f else 1.5f
        val backW = if (language == "ru") 1.25f else 1.5f
        row3.addView(makeShiftKey(shiftW), keyParams(shiftW))
        r3.forEach { row3.addView(makeLetterKey(it), keyParams(1f)) }
        row3.addView(makeBackspaceKey(backW), keyParams(backW))
        root.addView(row3, rowParams())

        buildBottomRow(root, "?123") {
            panel = Panel.SYMBOLS
            symbolsPage = 1
            rebuildKeyboard()
        }
    }

    private fun buildBottomRow(root: LinearLayout, modeLabel: String, onModeTap: () -> Unit) {
        val line = row()
        line.addView(makeActionOrFuncKey(modeLabel, KeyTone.FUNCTION, 1.45f, 14f, isPill = true) { onModeTap() }, keyParams(1.45f))
        line.addView(makeSpecSymbolKey(",", KeyMaps.commaAlts, 0.9f, KeyTone.FUNCTION), keyParams(0.9f))
        line.addView(makeGlobeKey(0.95f), keyParams(0.95f))
        line.addView(makeSpacebar(4.3f), keyParams(4.3f))
        line.addView(makeSpecSymbolKey(".", KeyMaps.periodAlts, 0.9f, KeyTone.FUNCTION) {
            commit(".")
            if (prefs.getBoolean("auto_caps", true)) {
                capsState = 1
                updateLetterLabels()
            }
        }, keyParams(0.9f))
        line.addView(makeEnterKey(1.5f), keyParams(1.5f))
        root.addView(line, rowParams())
    }

    private fun buildSymbols(root: LinearLayout) {
        val r1 = if (symbolsPage == 1) KeyMaps.sym1Row1 else KeyMaps.sym2Row1
        val r2 = if (symbolsPage == 1) KeyMaps.sym1Row2 else KeyMaps.sym2Row2
        val r3 = if (symbolsPage == 1) KeyMaps.sym1Row3 else KeyMaps.sym2Row3

        addKeyRow(root, r1.map { s -> makeActionOrFuncKey(s, KeyTone.LETTER, 1f, 20f) { commit(s) } })
        addKeyRow(root, r2.map { s -> makeActionOrFuncKey(s, KeyTone.LETTER, 1f, 20f) { commit(s) } })

        val third = row()
        third.addView(makeActionOrFuncKey(if (symbolsPage == 1) "=\\<" else "?123", KeyTone.FUNCTION, 1.45f, 14f) {
            symbolsPage = if (symbolsPage == 1) 2 else 1
            rebuildKeyboard()
        }, keyParams(1.45f))
        r3.forEach { s ->
            third.addView(makeActionOrFuncKey(s, KeyTone.LETTER, 1f, 20f) { commit(s) }, keyParams(1f))
        }
        third.addView(makeBackspaceKey(1.45f), keyParams(1.45f))
        root.addView(third, rowParams())

        buildBottomRow(root, "АБВ") {
            panel = Panel.LETTERS
            rebuildKeyboard()
        }
    }

    private fun buildNumberPad(root: LinearLayout) {
        val rows = listOf(
            listOf("1", "2", "3", "-"),
            listOf("4", "5", "6", "+"),
            listOf("7", "8", "9", ".")
        )
        rows.forEach { list ->
            val line = row()
            list.forEachIndexed { idx, v ->
                val tone = if (idx == 3) KeyTone.FUNCTION else KeyTone.LETTER
                line.addView(makeActionOrFuncKey(v, tone, 1f, 22f) { commit(v) }, keyParams(1f))
            }
            root.addView(line, rowParams())
        }
        val bottom = row()
        bottom.addView(makeActionOrFuncKey(",", KeyTone.FUNCTION, 1f, 22f) { commit(",") }, keyParams(1f))
        bottom.addView(makeActionOrFuncKey("0", KeyTone.LETTER, 1f, 22f) { commit("0") }, keyParams(1f))
        bottom.addView(makeBackspaceKey(1f), keyParams(1f))
        bottom.addView(makeEnterKey(1f), keyParams(1f))
        root.addView(bottom, rowParams())
    }

    private fun buildTextEditPanel(root: LinearLayout) {
        val h = keyHeight()
        fun editBtn(label: String, active: Boolean = false, onTap: () -> Unit): TextView {
            val bg = if (active) palette.shiftActiveBg else palette.keyBg
            val tc = if (active) palette.shiftActiveIcon else palette.keyText
            return TextView(this).apply {
                text = label
                textSize = 14f
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(tc)
                background = GboardTheme.keyDrawable(bg, palette.keyShadow, palette.ripple, dp(8).toFloat(), dp(1), true)
                setOnClickListener { vibrate(); onTap() }
            }
        }

        val r1 = row()
        r1.addView(editBtn("В начало") { sendNavKey(KeyEvent.KEYCODE_MOVE_HOME) }, keyParams(1.1f))
        r1.addView(editBtn("▲") { sendNavKey(KeyEvent.KEYCODE_DPAD_UP) }, keyParams(1.1f))
        r1.addView(editBtn("В конец") { sendNavKey(KeyEvent.KEYCODE_MOVE_END) }, keyParams(1.1f))
        r1.addView(editBtn("Всё") { currentInputConnection?.performContextMenuAction(android.R.id.selectAll) }, keyParams(1f))
        root.addView(r1, rowParams(h))

        val r2 = row()
        r2.addView(editBtn("◀") { sendNavKey(KeyEvent.KEYCODE_DPAD_LEFT) }, keyParams(1.1f))
        r2.addView(editBtn(if (textSelectMode) "Выбор ✓" else "Выделить", textSelectMode) {
            textSelectMode = !textSelectMode
            rebuildKeyboard()
        }, keyParams(1.1f))
        r2.addView(editBtn("▶") { sendNavKey(KeyEvent.KEYCODE_DPAD_RIGHT) }, keyParams(1.1f))
        r2.addView(editBtn("Копир.") { currentInputConnection?.performContextMenuAction(android.R.id.copy) }, keyParams(1f))
        root.addView(r2, rowParams(h))

        val r3 = row()
        r3.addView(editBtn("Вырезать") { currentInputConnection?.performContextMenuAction(android.R.id.cut) }, keyParams(1.1f))
        r3.addView(editBtn("▼") { sendNavKey(KeyEvent.KEYCODE_DPAD_DOWN) }, keyParams(1.1f))
        r3.addView(editBtn("Вставить") { currentInputConnection?.performContextMenuAction(android.R.id.paste) }, keyParams(1.1f))
        r3.addView(makeBackspaceKey(1f), keyParams(1f))
        root.addView(r3, rowParams(h))

        val r4 = row()
        r4.addView(makeActionOrFuncKey("АБВ", KeyTone.FUNCTION, 1.4f, 14f, isPill = true) {
            panel = Panel.LETTERS
            textSelectMode = false
            rebuildKeyboard()
        }, keyParams(1.4f))
        r4.addView(makeSpacebar(3.6f), keyParams(3.6f))
        r4.addView(makeEnterKey(1.5f), keyParams(1.5f))
        root.addView(r4, rowParams(h))
    }

    private fun sendNavKey(keyCode: Int) {
        val conn = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        val meta = if (textSelectMode) KeyEvent.META_SHIFT_ON else 0
        conn.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
        conn.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta))
    }

    private fun buildEmojiPanel(root: LinearLayout) {
        val tabsScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        emojiCategories.forEachIndexed { idx, (name, _) ->
            val active = idx == emojiCategory
            val tab = TextView(this).apply {
                text = name
                textSize = 12f
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setTextColor(if (active) palette.shiftActiveIcon else palette.hintText)
                background = GboardTheme.keyDrawable(
                    if (active) palette.shiftActiveBg else Color.TRANSPARENT,
                    0,
                    palette.ripple,
                    dp(16).toFloat(),
                    0,
                    active
                )
                setOnClickListener {
                    vibrate()
                    emojiCategory = idx
                    rebuildKeyboard()
                }
            }
            tabs.addView(tab, LinearLayout.LayoutParams(-2, dp(30)).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        }
        tabsScroll.addView(tabs)
        root.addView(tabsScroll, LinearLayout.LayoutParams(-1, dp(36)))

        val emojis = if (emojiCategory == 0) readJsonList("emoji_recent") else emojiCategories[emojiCategory].second
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (emojis.isEmpty()) {
            grid.addView(TextView(this).apply {
                text = "Здесь появятся недавние эмодзи"
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(palette.hintText)
                layoutParams = LinearLayout.LayoutParams(-1, dp(120))
            })
        } else {
            emojis.chunked(8).forEach { group ->
                val line = row()
                group.forEach { emoji ->
                    val tv = TextView(this).apply {
                        text = emoji
                        textSize = 24f
                        gravity = Gravity.CENTER
                        background = GboardTheme.keyDrawable(0, 0, palette.ripple, dp(8).toFloat(), 0, false)
                        setOnClickListener {
                            vibrate()
                            currentInputConnection?.commitText(emoji, 1)
                            addRecentEmoji(emoji)
                        }
                    }
                    line.addView(tv, LinearLayout.LayoutParams(0, dp(42), 1f))
                }
                repeat(8 - group.size) { addSpacer(line, 1f) }
                grid.addView(line, LinearLayout.LayoutParams(-1, dp(42)))
            }
        }
        val panelH = dp(keyHeight() * 3 + 12)
        root.addView(ScrollView(this).apply { addView(grid) }, LinearLayout.LayoutParams(-1, panelH))

        val bottom = row()
        bottom.addView(makeActionOrFuncKey("АБВ", KeyTone.FUNCTION, 1.4f, 14f, isPill = true) {
            panel = Panel.LETTERS
            rebuildKeyboard()
        }, keyParams(1.4f))
        bottom.addView(makeSpacebar(3.8f), keyParams(3.8f))
        bottom.addView(makeBackspaceKey(1.4f), keyParams(1.4f))
        root.addView(bottom, rowParams())
    }

    private fun buildClipboardPanel(root: LinearLayout) {
        val pinned = readJsonList("clipboard_pinned")
        val items = clipboardHistory()
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4), dp(2), dp(4), dp(2)) }

        if (items.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "Скопируй текст — он появится здесь"
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(palette.hintText)
                layoutParams = LinearLayout.LayoutParams(-1, dp(140))
            })
        } else {
            items.forEach { value ->
                val card = row().apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(10), dp(6), dp(6), dp(6))
                    background = GboardTheme.keyDrawable(palette.keyBg, palette.keyShadow, palette.ripple, dp(12).toFloat(), dp(1), true)
                }
                val preview = TextView(this).apply {
                    text = value.replace("\n", " ").take(140)
                    textSize = 13f
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(palette.keyText)
                    setOnClickListener {
                        vibrate()
                        currentInputConnection?.commitText(value, 1)
                        panel = Panel.LETTERS
                        rebuildKeyboard()
                    }
                }
                card.addView(preview, LinearLayout.LayoutParams(0, -2, 1f))
                val pin = TextView(this).apply {
                    text = if (value in pinned) "★" else "☆"
                    textSize = 18f
                    gravity = Gravity.CENTER
                    setTextColor(if (value in pinned) palette.actionKeyBg else palette.hintText)
                    setOnClickListener { vibrate(); togglePinnedClip(value) }
                }
                card.addView(pin, LinearLayout.LayoutParams(dp(34), dp(36)))
                val del = TextView(this).apply {
                    text = "×"
                    textSize = 20f
                    gravity = Gravity.CENTER
                    setTextColor(palette.hintText)
                    setOnClickListener { vibrate(); deleteClipboardItem(value) }
                }
                card.addView(del, LinearLayout.LayoutParams(dp(30), dp(36)))
                list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(2), dp(3), dp(2), dp(3)) })
            }
        }

        val panelH = dp(keyHeight() * 3 + 38)
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, panelH))

        val bottom = row()
        bottom.addView(makeActionOrFuncKey("АБВ", KeyTone.FUNCTION, 1.4f, 14f, isPill = true) {
            panel = Panel.LETTERS
            rebuildKeyboard()
        }, keyParams(1.4f))
        bottom.addView(makeActionOrFuncKey("Очистить", KeyTone.FUNCTION, 2.2f, 13f) { clearClipboard() }, keyParams(2.2f))
        bottom.addView(makeBackspaceKey(1.4f), keyParams(1.4f))
        root.addView(bottom, rowParams())
    }

    private fun makeLetterKey(spec: KeySpec): View {
        val container = FrameLayout(this).apply {
            background = keyBg(KeyTone.LETTER)
            isClickable = true
            isFocusable = true
            tag = 1f
        }

        val mainTv = TextView(this).apply {
            text = displayLetter(spec.label)
            textSize = if (language == "ru") 20.5f else 22f
            gravity = Gravity.CENTER
            includeFontPadding = false
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            setTextColor(palette.keyText)
        }
        container.addView(mainTv, FrameLayout.LayoutParams(-1, -1))
        letterLabels.add(mainTv to spec.label)

        if (prefs.getBoolean("show_hints", true) && !spec.hint.isNullOrEmpty()) {
            val hintTv = TextView(this).apply {
                text = spec.hint
                textSize = 9.5f
                includeFontPadding = false
                setTextColor(palette.hintText)
                setPadding(0, dp(2), dp(4), 0)
                gravity = Gravity.TOP or Gravity.END
            }
            container.addView(hintTv, FrameLayout.LayoutParams(-1, -1))
        }

        attachGboardTouch(
            view = container,
            previewLabel = { displayLetter(spec.label) },
            altsProvider = {
                spec.alts.map { alt ->
                    if (capsState > 0 && alt.length == 1 && alt[0].isLetter()) alt.uppercase(Locale.getDefault()) else alt
                }
            },
            onTap = {
                val out = displayLetter(spec.label)
                commit(out)
            },
            onAltPicked = { alt -> commit(alt) }
        )
        return container
    }

    private fun makeSpecSymbolKey(
        label: String,
        alts: List<String>,
        weight: Float,
        tone: KeyTone,
        customTap: (() -> Unit)? = null
    ): View {
        val container = FrameLayout(this).apply {
            background = keyBg(tone)
            isClickable = true
            isFocusable = true
            tag = weight
        }
        val tv = TextView(this).apply {
            text = label
            textSize = 21f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextColor(palette.keyText)
        }
        container.addView(tv, FrameLayout.LayoutParams(-1, -1))
        attachGboardTouch(
            view = container,
            previewLabel = { label },
            altsProvider = { alts },
            onTap = { if (customTap != null) customTap() else commit(label) },
            onAltPicked = { commit(it) }
        )
        return container
    }

    private fun attachGboardTouch(
        view: View,
        previewLabel: () -> String,
        altsProvider: () -> List<String>,
        onTap: () -> Unit,
        onAltPicked: (String) -> Unit
    ) {
        var down = false
        var altOpened = false
        var lastRawX = 0f
        val longPressMs = prefs.getInt("long_press_ms", 300).toLong().coerceIn(180L, 600L)

        val openAlt = Runnable {
            val alts = altsProvider()
            if (down && alts.isNotEmpty()) {
                altOpened = true
                vibrate(12)
                popups.showAlternatives(view, alts, palette, lastRawX)
            }
        }

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    down = true
                    altOpened = false
                    lastRawX = event.rawX
                    v.isPressed = true
                    vibrate()
                    if (prefs.getBoolean("key_preview", true)) {
                        popups.showPreview(v, previewLabel(), palette)
                    }
                    if (altsProvider().isNotEmpty()) {
                        handler.postDelayed(openAlt, longPressMs)
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    lastRawX = event.rawX
                    if (altOpened) {
                        popups.updateAltDrag(event.rawX)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    down = false
                    handler.removeCallbacks(openAlt)
                    v.isPressed = false
                    popups.hidePreview()
                    if (altOpened) {
                        val picked = popups.commitSelectedAlternative()
                        if (!picked.isNullOrEmpty()) onAltPicked(picked)
                    } else {
                        val inside = event.x >= -dp(12) && event.x <= v.width + dp(12) &&
                            event.y >= -dp(12) && event.y <= v.height + dp(12)
                        if (inside) onTap()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    down = false
                    handler.removeCallbacks(openAlt)
                    v.isPressed = false
                    popups.dismissAll()
                    true
                }
                else -> true
            }
        }
    }

    private fun makeShiftKey(weight: Float): View {
        val box = FrameLayout(this).apply {
            isClickable = true
            isFocusable = true
            tag = weight
        }
        val icon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        box.addView(icon, FrameLayout.LayoutParams(-1, -1))
        shiftKeyView = box
        shiftIconView = icon
        updateShiftAppearance()
        box.setOnClickListener { vibrate(); cycleShift() }
        return box
    }

    private fun updateShiftAppearance() {
        val box = shiftKeyView ?: return
        val icon = shiftIconView ?: return
        val active = capsState > 0
        val res = when (capsState) {
            2 -> R.drawable.ic_shift_lock
            1 -> R.drawable.ic_shift
            else -> R.drawable.ic_shift_outline
        }
        icon.setImageResource(res)
        icon.imageTintList = ColorStateList.valueOf(if (active) palette.shiftActiveIcon else palette.keyText)
        box.background = GboardTheme.keyDrawable(
            if (active) palette.shiftActiveBg else palette.funcKeyBg,
            palette.keyShadow,
            palette.ripple,
            dp(8).toFloat(),
            if (palette.keyBorders) dp(1) else 0,
            true
        )
    }

    private fun makeGlobeKey(weight: Float): View {
        val box = FrameLayout(this).apply {
            background = keyBg(KeyTone.FUNCTION)
            isClickable = true
            isFocusable = true
            tag = weight
        }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_language)
            imageTintList = ColorStateList.valueOf(palette.keyText)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(9), dp(9), dp(9), dp(9))
        }
        box.addView(icon, FrameLayout.LayoutParams(-1, -1))
        box.setOnClickListener {
            vibrate()
            switchLanguage()
        }
        box.setOnLongClickListener {
            vibrate(14)
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
            true
        }
        return box
    }

    private fun makeEnterKey(weight: Float): View {
        val action = (currentInputEditorInfo?.imeOptions ?: EditorInfo.IME_ACTION_NONE) and EditorInfo.IME_MASK_ACTION
        val iconRes = when (action) {
            EditorInfo.IME_ACTION_SEARCH -> R.drawable.ic_search
            EditorInfo.IME_ACTION_SEND -> R.drawable.ic_send
            EditorInfo.IME_ACTION_DONE -> R.drawable.ic_done
            EditorInfo.IME_ACTION_NEXT, EditorInfo.IME_ACTION_GO -> R.drawable.ic_arrow_forward
            else -> R.drawable.ic_keyboard_return
        }
        val box = FrameLayout(this).apply {
            background = GboardTheme.keyDrawable(
                palette.actionKeyBg,
                palette.keyShadow,
                palette.ripple,
                dp(24).toFloat(),
                if (palette.keyBorders) dp(1) else 0,
                true
            )
            isClickable = true
            isFocusable = true
            tag = weight
        }
        val icon = ImageView(this).apply {
            setImageResource(iconRes)
            imageTintList = ColorStateList.valueOf(palette.actionKeyIcon)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(11), dp(11), dp(11), dp(11))
        }
        box.addView(icon, FrameLayout.LayoutParams(-1, -1))
        box.setOnClickListener { vibrate(); performEnter() }
        return box
    }

    private fun makeBackspaceKey(weight: Float): View {
        val box = FrameLayout(this).apply {
            background = keyBg(KeyTone.FUNCTION)
            isClickable = true
            isFocusable = true
            tag = weight
        }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_backspace)
            imageTintList = ColorStateList.valueOf(palette.keyText)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        box.addView(icon, FrameLayout.LayoutParams(-1, -1))

        var held = false
        var repeated = false
        var swipeDeleting = false
        var downX = 0f
        var lastStepX = 0f
        var repeatCount = 0
        val swipeBuffer = StringBuilder()

        val repeat = object : Runnable {
            override fun run() {
                if (!held || swipeDeleting) return
                deleteOne()
                repeatCount++
                val delay = max(28L, 115L - repeatCount * 6L)
                handler.postDelayed(this, delay)
            }
        }
        val startRepeat = Runnable {
            if (held && !swipeDeleting) {
                repeated = true
                repeatCount = 0
                deleteOne()
                handler.postDelayed(repeat, 115L)
            }
        }

        box.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    held = true
                    repeated = false
                    swipeDeleting = false
                    repeatCount = 0
                    swipeBuffer.clear()
                    downX = event.x
                    lastStepX = event.x
                    v.isPressed = true
                    vibrate()
                    handler.postDelayed(startRepeat, 340L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!swipeDeleting && (downX - event.x) > dp(24)) {
                        swipeDeleting = true
                        handler.removeCallbacks(startRepeat)
                        handler.removeCallbacks(repeat)
                        lastStepX = event.x
                        deleteWordInto(swipeBuffer)
                    } else if (swipeDeleting && (lastStepX - event.x) >= dp(28)) {
                        lastStepX = event.x
                        deleteWordInto(swipeBuffer)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    held = false
                    handler.removeCallbacks(startRepeat)
                    handler.removeCallbacks(repeat)
                    v.isPressed = false
                    if (swipeDeleting) {
                        if (swipeBuffer.isNotEmpty()) {
                            lastDeletedSwipeText = swipeBuffer.toString()
                            forceToolbar = false
                            refreshTopStrip()
                        }
                    } else if (!repeated) {
                        deleteOne()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    held = false
                    handler.removeCallbacks(startRepeat)
                    handler.removeCallbacks(repeat)
                    v.isPressed = false
                    true
                }
                else -> true
            }
        }
        return box
    }

    private fun makeSpacebar(weight: Float): TextView {
        val label = if (language == "ru") "Русский" else "English"
        val tv = TextView(this).apply {
            text = label
            textSize = 12.5f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextColor(palette.hintText)
            background = keyBg(KeyTone.LETTER)
            isClickable = true
            isFocusable = true
            tag = weight
        }
        var downX = 0f
        var lastX = 0f
        var cursorGesture = false
        var longSwitched = false
        val longLangTask = Runnable {
            if (!cursorGesture && tv.isPressed) {
                longSwitched = true
                vibrate(14)
                switchLanguage()
            }
        }

        tv.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    lastX = event.x
                    cursorGesture = false
                    longSwitched = false
                    v.isPressed = true
                    vibrate()
                    handler.postDelayed(longLangTask, 480L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!cursorGesture && abs(event.x - downX) > dp(12)) {
                        cursorGesture = true
                        handler.removeCallbacks(longLangTask)
                    }
                    if (cursorGesture) {
                        val step = dp(16).coerceAtLeast(1)
                        while (abs(event.x - lastX) >= step) {
                            val dir = if (event.x > lastX) 1 else -1
                            moveCursor(dir)
                            lastX += dir * step
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longLangTask)
                    v.isPressed = false
                    if (!cursorGesture && !longSwitched) insertSpace()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longLangTask)
                    v.isPressed = false
                    true
                }
                else -> true
            }
        }
        return tv
    }

    private fun makeActionOrFuncKey(
        label: String,
        tone: KeyTone,
        weight: Float,
        size: Float,
        isPill: Boolean = false,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = label
            textSize = size
            gravity = Gravity.CENTER
            maxLines = 1
            includeFontPadding = false
            typeface = Typeface.create(if (tone == KeyTone.LETTER) "sans-serif" else "sans-serif-medium", Typeface.NORMAL)
            setTextColor(if (tone == KeyTone.ACTION) palette.actionKeyIcon else palette.keyText)
            background = keyBg(tone, if (isPill) dp(22).toFloat() else dp(7).toFloat())
            isClickable = true
            isFocusable = true
            tag = weight
            setOnClickListener { vibrate(); onClick() }
        }
    }

    private fun keyBg(tone: KeyTone, radiusPx: Float = dp(7).toFloat()) = GboardTheme.keyDrawable(
        bgColor = when (tone) {
            KeyTone.LETTER -> palette.keyBg
            KeyTone.FUNCTION -> palette.funcKeyBg
            KeyTone.ACTION -> palette.actionKeyBg
        },
        shadowColor = palette.keyShadow,
        rippleColor = palette.ripple,
        radiusPx = radiusPx,
        shadowPx = if (palette.keyBorders) dp(1) else 0,
        showSurface = palette.keyBorders || tone != KeyTone.LETTER
    )

    private fun addKeyRow(root: LinearLayout, keys: List<View>, heightDp: Int = keyHeight()) {
        val line = row()
        keys.forEach { key ->
            val w = key.tag as? Float ?: 1f
            line.addView(key, keyParams(w, heightDp))
        }
        root.addView(line, rowParams(heightDp))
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

    private fun keyParams(weight: Float, heightDp: Int = keyHeight()) =
        LinearLayout.LayoutParams(0, dp(heightDp), weight).apply {
            val hMargin = if (language == "ru") dp(2) else dp(3)
            setMargins(hMargin, dp(3), hMargin, dp(3))
        }

    private fun rowParams(heightDp: Int = keyHeight()) =
        LinearLayout.LayoutParams(-1, dp(heightDp + 6))

    private fun displayLetter(letter: String): String =
        if (capsState > 0) letter.uppercase(Locale.getDefault()) else letter

    private fun switchLanguage() {
        language = if (language == "ru") "en" else "ru"
        prefs.edit().putString("last_lang", language).apply()
        openSpellChecker()
        suggestions = emptyList()
        rebuildKeyboard()
    }

    private fun cycleShift() {
        val now = System.currentTimeMillis()
        capsState = when {
            capsState == 0 -> 1
            capsState == 1 && now - lastShiftTapAt < 400L -> 2
            else -> 0
        }
        lastShiftTapAt = now
        updateLetterLabels()
    }

    private fun updateLetterLabels() {
        letterLabels.forEach { (view, letter) -> view.text = displayLetter(letter) }
        updateShiftAppearance()
    }

    private fun commit(value: String) {
        currentInputConnection?.commitText(value, 1)
        if (value.length == 1 && value[0].isLetter() && capsState == 1) {
            capsState = 0
            updateLetterLabels()
        } else if (value in listOf(".", "!", "?", "\n") && prefs.getBoolean("auto_caps", true)) {
            capsState = 1
            updateLetterLabels()
        }
        scheduleSuggestions()
    }

    private fun insertSpace() {
        val connection = currentInputConnection ?: return
        val finishedWord = currentWord()
        if (!secureField && finishedWord.length >= 2) {
            KeyMaps.learnWord(finishedWord, language, prefs)
        }
        val before = connection.getTextBeforeCursor(2, 0)?.toString().orEmpty()
        val now = System.currentTimeMillis()
        val previous = before.dropLast(1).lastOrNull()
        val doubleSpace = prefs.getBoolean("double_space_period", true) &&
            now - lastSpaceTapAt < 420L &&
            before.endsWith(" ") && previous?.isLetterOrDigit() == true

        if (doubleSpace) {
            connection.deleteSurroundingText(1, 0)
            connection.commitText(". ", 1)
            if (prefs.getBoolean("auto_caps", true)) {
                capsState = 1
                updateLetterLabels()
            }
        } else {
            connection.commitText(" ", 1)
        }
        lastSpaceTapAt = now
        suggestions = emptyList()
        refreshTopStrip()
    }

    private fun deleteOne() {
        val connection = currentInputConnection ?: return
        val selected = connection.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            connection.commitText("", 1)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            connection.deleteSurroundingTextInCodePoints(1, 0)
        } else {
            connection.deleteSurroundingText(1, 0)
        }
        scheduleSuggestions()
    }

    private fun deleteWordInto(buffer: StringBuilder) {
        val connection = currentInputConnection ?: return
        val before = connection.getTextBeforeCursor(200, 0)?.toString().orEmpty()
        if (before.isEmpty()) return
        var start = before.length
        while (start > 0 && before[start - 1].isWhitespace()) start--
        while (start > 0 && !before[start - 1].isWhitespace()) start--
        val deleted = before.substring(start)
        if (deleted.isEmpty()) return
        connection.deleteSurroundingText(deleted.length, 0)
        buffer.insert(0, deleted)
        vibrate(10)
    }

    private fun moveCursor(direction: Int) {
        val keyCode = if (direction < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        val connection = currentInputConnection ?: return
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun performEnter() {
        val connection = currentInputConnection ?: return
        val finishedWord = currentWord()
        if (!secureField && finishedWord.length >= 2) {
            KeyMaps.learnWord(finishedWord, language, prefs)
        }
        val action = (currentInputEditorInfo?.imeOptions ?: EditorInfo.IME_ACTION_NONE) and EditorInfo.IME_MASK_ACTION
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            connection.performEditorAction(action)
        } else {
            connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
        if (prefs.getBoolean("auto_caps", true)) {
            capsState = 1
            updateLetterLabels()
        }
        suggestions = emptyList()
        refreshTopStrip()
    }

    private fun vibrate(ms: Long = 7L) {
        if (!prefs.getBoolean("haptics", true)) return
        try {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(ms, 28))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(ms)
            }
        } catch (_: Exception) {
        }
    }

    private fun keyHeight() = prefs.getInt("key_height", 47).coerceIn(40, 58)
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun rebuildKeyboard() {
        setInputView(buildKeyboard())
    }

    private fun openSettings() {
        startActivity(
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun translate() {
        if (secureField || numericField) return
        val connection = currentInputConnection ?: return
        val selected = connection.getSelectedText(0)?.toString().orEmpty()
        val before = if (selected.isNotBlank()) "" else connection.getTextBeforeCursor(700, 0)?.toString().orEmpty()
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
            var http: HttpURLConnection? = null
            try {
                http = (URL(endpoint).openConnection() as HttpURLConnection).apply {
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
                http.outputStream.use { it.write(request.toString().toByteArray(Charsets.UTF_8)) }
                val status = http.responseCode
                val stream = if (status in 200..299) http.inputStream else http.errorStream
                val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (status !in 200..299) throw IllegalStateException("HTTP $status")
                translated = JSONObject(response).optString("translatedText").takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Пустой ответ")
            } catch (error: Exception) {
                failure = error.message ?: "Ошибка сети"
            } finally {
                http?.disconnect()
            }

            handler.post {
                if (translated != null) {
                    if (selected.isNotBlank()) {
                        currentInputConnection?.commitText(translated!!, 1)
                    } else {
                        currentInputConnection?.deleteSurroundingText(source.length, 0)
                        currentInputConnection?.commitText(translated!!, 1)
                    }
                } else {
                    Toast.makeText(this, failure ?: "Ошибка перевода", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }
}
