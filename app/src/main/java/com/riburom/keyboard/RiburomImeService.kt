package com.riburom.keyboard

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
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
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

class RiburomImeService : InputMethodService(), MultiTouchKeyGrid.HostCallbacks {

    private enum class Panel { LETTERS, SYMBOLS, EMOJI, CLIPBOARD, TEXT_EDIT, PHRASES }
    private enum class KeyTone { LETTER, FUNCTION, ACTION }
    private enum class OneHanded { OFF, RIGHT, LEFT }

    private data class SuggestionItem(
        val display: String,
        val commitValue: String,
        val replaceToken: Boolean = true,
        val appendSpace: Boolean = true,
        val isUndo: Boolean = false,
        val isMath: Boolean = false
    )

    private var panel = Panel.LETTERS
    private var symbolsPage = 1
    private var language = "ru"
    private var capsState = 1 // 0 = lower, 1 = shift, 2 = caps lock
    private var shiftStateBeforeHold = 0
    private var oneHanded = OneHanded.OFF
    private var textSelectMode = false
    private var translateBarOpen = false
    private var translateSrc = "auto"
    private var translateDst = "en"
    private var lastTranslatePreview = ""
    private var lastTranslateSource = ""
    private val translateSeq = AtomicInteger(0)

    private var lastShiftTapAt = 0L
    private var lastSpaceTapAt = 0L
    private var secureField = false
    private var numericField = false
    private var emojiCategory = 1
    private var lastCommittedWord = ""

    private var spellSession: SpellCheckerSession? = null
    private var requestedWord = ""
    private var suggestions = emptyList<SuggestionItem>()
    private var forceToolbar = false
    private var lastDeletedSwipeText: String? = null
    private var recentClipChip: String? = null
    private var recentClipTime = 0L

    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("riburom", Context.MODE_PRIVATE) }
    private val popups by lazy { KeyPopupController(this) }
    private val audioManager by lazy { getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    private lateinit var palette: GboardPalette

    private val letterLabels = mutableListOf<Pair<TextView, String>>()
    private var shiftKeyView: FrameLayout? = null
    private var shiftIconView: ImageView? = null
    private var topToolbarRow: LinearLayout? = null
    private var topSuggestionRow: LinearLayout? = null
    private val suggestionViews = mutableListOf<TextView>()
    private var clipChipView: TextView? = null
    private var translateStatusTv: TextView? = null
    private var translateApplyBtn: TextView? = null

    private var clipboardManager: ClipboardManager? = null
    private var clipboardListener: ClipboardManager.OnPrimaryClipChangedListener? = null
    private val suggestionRequest = Runnable { requestSystemSuggestions() }
    private val liveTranslateTask = Runnable { runLiveTranslate(applyImmediately = false) }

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
                    val existing = suggestions.map { it.commitValue.lowercase(Locale.getDefault()) }.toSet()
                    val merged = suggestions.toMutableList()
                    for (c in candidates) {
                        if (merged.size >= 3) break
                        if (c.lowercase(Locale.getDefault()) !in existing) {
                            merged.add(SuggestionItem(c, c))
                        }
                    }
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
        ),
        "Каомодзи" to KeyMaps.kaomoji
    )

    // MultiTouchKeyGrid.HostCallbacks
    override fun currentPalette(): GboardPalette = palette
    override fun popupController(): KeyPopupController = popups
    override fun isKeyPreviewEnabled(): Boolean = prefs.getBoolean("key_preview", true)
    override fun longPressDelayMs(): Long = prefs.getInt("long_press_ms", 260).toLong().coerceIn(150L, 600L)
    override fun animationStyle(): String = prefs.getString("anim_style", KeyAnimator.STYLE_SPRING) ?: KeyAnimator.STYLE_SPRING
    override fun performKeyFeedback(heavy: Boolean) {
        vibrate(if (heavy) 14L else 8L)
        if (prefs.getBoolean("sound_on_keypress", false)) {
            try { audioManager?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, 0.35f) } catch (_: Exception) {}
        }
    }

    override fun onCreateInputView(): View = buildKeyboard()

    override fun onStartInput(info: EditorInfo?, restarting: Boolean) {
        super.onStartInput(info, restarting)
        language = prefs.getString("last_lang", "ru") ?: "ru"
        translateSrc = prefs.getString("tr_src", "auto") ?: "auto"
        translateDst = prefs.getString("tr_dst", if (language == "ru") "en" else "ru") ?: "en"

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
        lastCommittedWord = ""
        lastDeletedSwipeText = null
        forceToolbar = false
        textSelectMode = false
        if (secureField) translateBarOpen = false
        handler.removeCallbacks(suggestionRequest)
        handler.removeCallbacks(liveTranslateTask)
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
        handler.removeCallbacks(liveTranslateTask)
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
        } catch (_: Exception) {}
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

    private fun currentRawToken(): String {
        if (secureField || numericField) return ""
        val before = currentInputConnection?.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        return before.takeLastWhile { !it.isWhitespace() }
    }

    private fun currentWord(): String {
        if (secureField || numericField) return ""
        val before = currentInputConnection?.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        return before.takeLastWhile { it.isLetter() || it == '\'' || it == '’' || it == '-' }
    }

    private fun scheduleSuggestions() {
        if (secureField || numericField || panel != Panel.LETTERS) return
        val rawToken = currentRawToken()
        val word = currentWord()
        lastDeletedSwipeText = null

        val mathAns = SmartAssist.evalInlineMath(rawToken)
        if (mathAns != null) {
            forceToolbar = false
            suggestions = listOf(SuggestionItem("= $mathAns", mathAns, replaceToken = true, appendSpace = false, isMath = true))
            refreshTopStrip()
            return
        }

        if (word.isEmpty()) {
            if (prefs.getBoolean("next_word_predict", true) && lastCommittedWord.isNotBlank()) {
                val next = SmartAssist.nextWordSuggestions(lastCommittedWord, language, prefs)
                suggestions = next.map { SuggestionItem(it, it, replaceToken = false, appendSpace = true) }
            } else {
                suggestions = emptyList()
            }
            refreshTopStrip()
            return
        }

        forceToolbar = false
        val list = mutableListOf<SuggestionItem>()

        SmartAssist.matchSnippet(word, prefs)?.let { expanded ->
            list.add(SuggestionItem(expanded, expanded, replaceToken = true, appendSpace = true))
        }

        SmartAssist.emojiForWord(word, prefs)?.let { emo ->
            list.add(SuggestionItem(emo, emo, replaceToken = false, appendSpace = true))
        }

        val dict = KeyMaps.suggest(word, language, prefs)
        for (w in dict) {
            if (list.size >= 3) break
            if (list.none { it.commitValue.equals(w, ignoreCase = true) }) {
                list.add(SuggestionItem(w, w))
            }
        }

        suggestions = list.take(3)
        refreshTopStrip()

        if (word.length >= 2 && spellSession != null && suggestions.size < 3) {
            requestedWord = word
            handler.removeCallbacks(suggestionRequest)
            handler.postDelayed(suggestionRequest, 110L)
        }
    }

    private fun requestSystemSuggestions() {
        val word = requestedWord
        if (word.length < 2 || secureField) return
        try { spellSession?.getSuggestions(TextInfo(word), 3) } catch (_: Exception) {}
    }

    private fun refreshTopStrip() {
        val toolbar = topToolbarRow ?: return
        val sugRow = topSuggestionRow ?: return
        val clipChip = clipChipView

        val now = System.currentTimeMillis()
        val clipValid = !secureField && !numericField && panel == Panel.LETTERS &&
            !recentClipChip.isNullOrBlank() && (now - recentClipTime < 90_000L)
        val hasUndo = !lastDeletedSwipeText.isNullOrEmpty() && panel == Panel.LETTERS
        val hasSuggestions = suggestions.isNotEmpty() && panel == Panel.LETTERS && !secureField && !numericField &&
            prefs.getBoolean("show_suggestions", true)

        val showSuggestions = !forceToolbar && (hasUndo || hasSuggestions)
        toolbar.visibility = if (showSuggestions) View.GONE else View.VISIBLE
        sugRow.visibility = if (showSuggestions) View.VISIBLE else View.GONE

        if (clipChip != null) {
            if (clipValid && !showSuggestions) {
                clipChip.visibility = View.VISIBLE
                clipChip.text = recentClipChip!!.replace("\n", " ").take(24)
            } else {
                clipChip.visibility = View.GONE
            }
        }

        if (showSuggestions) {
            val items = if (hasUndo) {
                listOf(SuggestionItem("↩ " + lastDeletedSwipeText!!.trim().take(18), lastDeletedSwipeText!!, isUndo = true))
            } else suggestions

            val ordered = when (items.size) {
                1 -> listOf(null, items[0], null)
                2 -> listOf(items[1], items[0], null)
                else -> listOf(items[1], items[0], items[2])
            }
            suggestionViews.forEachIndexed { i, tv ->
                val item = ordered.getOrNull(i)
                if (item == null) {
                    tv.text = ""
                    tv.tag = null
                    tv.visibility = View.INVISIBLE
                } else {
                    tv.text = item.display
                    tv.tag = item
                    tv.typeface = if (i == 1) Typeface.create("sans-serif-medium", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
                    tv.setTextColor(if (item.isMath) palette.actionKeyBg else if (i == 1) palette.keyText else palette.hintText)
                    tv.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun applySuggestion(item: SuggestionItem) {
        val conn = currentInputConnection ?: return
        if (item.isUndo) {
            conn.commitText(item.commitValue, 1)
            lastDeletedSwipeText = null
            refreshTopStrip()
            return
        }
        if (item.replaceToken) {
            val token = if (item.isMath) currentRawToken() else currentWord()
            if (token.isNotBlank()) conn.deleteSurroundingText(token.length, 0)
        } else if (item.display.length <= 2 && !item.display[0].isLetterOrDigit()) {
            val before = conn.getTextBeforeCursor(1, 0)?.toString().orEmpty()
            if (before.isNotEmpty() && !before[0].isWhitespace()) conn.commitText(" ", 1)
        }
        val textOut = if (item.appendSpace) item.commitValue + " " else item.commitValue
        conn.commitText(textOut, 1)
        if (item.commitValue.all { it.isLetter() || it == '-' }) {
            if (lastCommittedWord.isNotBlank()) SmartAssist.learnBigram(lastCommittedWord, item.commitValue, language, prefs)
            KeyMaps.learnWord(item.commitValue, language, prefs)
            lastCommittedWord = item.commitValue
        }
        suggestions = emptyList()
        scheduleSuggestions()
        scheduleLiveTranslateIfOpen()
    }

    private fun updateClipboardObserver() {
        if (secureField) { removeClipboardObserver(); return }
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
            } catch (_: Exception) {}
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
        val history = (listOf(value) + readJsonList("clipboard_history").filterNot { it == value || it in pinned }).take(35)
        writeJsonList("clipboard_history", history)
    }

    private fun clipboardHistory(): List<String> {
        val pinned = readJsonList("clipboard_pinned")
        val history = readJsonList("clipboard_history").filterNot { it in pinned }
        return (pinned + history).distinct().take(40)
    }

    private fun togglePinnedClip(value: String) {
        val pinned = readJsonList("clipboard_pinned").toMutableList()
        if (value in pinned) pinned.remove(value) else pinned.add(0, value)
        writeJsonList("clipboard_pinned", pinned.take(10))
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
        translateStatusTv = null
        translateApplyBtn = null

        val boardBgDrawable = GboardTheme.boardDrawable(palette)
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = boardBgDrawable.constantState?.newDrawable() ?: boardBgDrawable
            clipChildren = false
            clipToPadding = false
        }

        val bottomPad = dp(prefs.getInt("bottom_padding_dp", 6).coerceIn(0, 28))
        val board = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(2), dp(2), dp(2), bottomPad)
            background = boardBgDrawable.constantState?.newDrawable() ?: boardBgDrawable
            clipChildren = false
            clipToPadding = false
        }

        if (translateBarOpen && !secureField && !numericField) {
            board.addView(buildTranslateBar(), LinearLayout.LayoutParams(-1, -2))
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
                Panel.PHRASES -> buildPhrasesPanel(board)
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
        KeyAnimator.animatePanelIn(board, animationStyle())
        refreshTopStrip()
        if (translateBarOpen) scheduleLiveTranslateIfOpen()
        return outer
    }

    private fun buildPhrasesPanel(root: LinearLayout) {
        val phrases = SmartAssist.getQuickPhrases(prefs)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4), dp(4), dp(4), dp(4)) }
        phrases.forEach { phrase ->
            val tv = TextView(this).apply {
                text = phrase
                textSize = 14f
                setTextColor(palette.keyText)
                setPadding(dp(14), dp(11), dp(14), dp(11))
                background = GboardTheme.keyDrawable(palette.keyBg, palette.keyShadow, palette.ripple, keyRadiusPx(), borderPx(), true)
                setOnClickListener {
                    performKeyFeedback(false)
                    currentInputConnection?.commitText(phrase, 1)
                    panel = Panel.LETTERS
                    rebuildKeyboard()
                }
            }
            list.addView(tv, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(2), dp(3), dp(2), dp(3)) })
        }
        val panelH = dp(keyHeight() * 3 + 38)
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, panelH))

        val grid = createKeyGrid()
        val bottom = row()
        val abc = makeSimpleKeyView("АБВ", KeyTone.FUNCTION, 14f, isPill = true)
        grid.registerTarget(MultiTouchKeyGrid.KeyTarget(abc, MultiTouchKeyGrid.KeyKind.SIMPLE, onTap = { panel = Panel.LETTERS; rebuildKeyboard() }))
        val editBtn = makeSimpleKeyView("Настроить", KeyTone.FUNCTION, 13f)
        grid.registerTarget(MultiTouchKeyGrid.KeyTarget(editBtn, MultiTouchKeyGrid.KeyKind.SIMPLE, onTap = { openSettings() }))
        bottom.addView(abc, keyParams(1.4f))
        bottom.addView(editBtn, keyParams(2.2f))
        bottom.addView(makeBackspaceKey(grid), keyParams(1.4f))
        grid.addView(bottom, rowParams())
        root.addView(grid, LinearLayout.LayoutParams(-1, -2))
    }

    private fun buildTranslateBar(): View {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
            setBackgroundColor(palette.stripBg)
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        fun pill(text: String, accent: Boolean = false, onClick: () -> Unit) = TextView(this).apply {
            this.text = text
            textSize = 12.5f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            setTextColor(if (accent) palette.actionKeyIcon else palette.keyText)
            background = GboardTheme.keyDrawable(
                if (accent) palette.actionKeyBg else palette.keyBg,
                0,
                palette.ripple,
                dp(14).toFloat(),
                0,
                true
            )
            setOnClickListener { performKeyFeedback(false); onClick() }
        }

        val srcLang = TranslatorEngine.findByCode(translateSrc)
        val dstLang = TranslatorEngine.findByCode(translateDst)

        controls.addView(pill(srcLang.name) {
            val list = TranslatorEngine.languages
            val nextIdx = (list.indexOfFirst { it.code == translateSrc } + 1) % list.size
            translateSrc = list[nextIdx].code
            prefs.edit().putString("tr_src", translateSrc).apply()
            rebuildKeyboard()
        }, LinearLayout.LayoutParams(0, dp(30), 1f))

        controls.addView(pill("⇄") {
            if (translateSrc == "auto") {
                translateDst = if (translateDst == "ru") "en" else "ru"
            } else {
                val tmp = translateSrc
                translateSrc = translateDst
                translateDst = tmp
            }
            prefs.edit().putString("tr_src", translateSrc).putString("tr_dst", translateDst).apply()
            rebuildKeyboard()
        }, LinearLayout.LayoutParams(dp(40), dp(30)).apply { setMargins(dp(4), 0, dp(4), 0) })

        controls.addView(pill(dstLang.name) {
            val list = TranslatorEngine.targetLanguages
            val nextIdx = (list.indexOfFirst { it.code == translateDst } + 1) % list.size
            translateDst = list[nextIdx].code
            prefs.edit().putString("tr_dst", translateDst).apply()
            rebuildKeyboard()
        }, LinearLayout.LayoutParams(0, dp(30), 1f))

        controls.addView(pill("✕") {
            translateBarOpen = false
            rebuildKeyboard()
        }, LinearLayout.LayoutParams(dp(34), dp(30)).apply { leftMargin = dp(4) })

        wrap.addView(controls, LinearLayout.LayoutParams(-1, -2))

        val previewRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, 0)
        }
        val statusTv = TextView(this).apply {
            text = if (lastTranslatePreview.isNotBlank()) lastTranslatePreview else "Пиши текст — Google переведёт автоматически"
            textSize = 13f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(if (lastTranslatePreview.isNotBlank()) palette.keyText else palette.hintText)
            setPadding(dp(8), dp(5), dp(8), dp(5))
            background = GboardTheme.keyDrawable(palette.keyBg, 0, palette.ripple, dp(10).toFloat(), 0, true)
            setOnClickListener { runLiveTranslate(applyImmediately = true) }
        }
        translateStatusTv = statusTv
        previewRow.addView(statusTv, LinearLayout.LayoutParams(0, -2, 1f))

        val applyBtn = pill("Заменить", accent = true) {
            if (lastTranslatePreview.isNotBlank()) {
                replaceWithTranslation(lastTranslateSource, lastTranslatePreview)
            } else {
                runLiveTranslate(applyImmediately = true)
            }
        }
        translateApplyBtn = applyBtn
        previewRow.addView(applyBtn, LinearLayout.LayoutParams(-2, dp(32)).apply { leftMargin = dp(6) })
        wrap.addView(previewRow, LinearLayout.LayoutParams(-1, -2))
        return wrap
    }

    private fun scheduleLiveTranslateIfOpen() {
        if (!translateBarOpen || secureField || numericField) return
        handler.removeCallbacks(liveTranslateTask)
        handler.postDelayed(liveTranslateTask, 420L)
    }

    private fun currentTextForTranslation(): Pair<String, Boolean> {
        val conn = currentInputConnection ?: return "" to false
        val selected = conn.getSelectedText(0)?.toString().orEmpty()
        if (selected.isNotBlank()) return selected to true
        val before = conn.getTextBeforeCursor(500, 0)?.toString().orEmpty()
        val line = before.substringAfterLast('\n').trimEnd()
        return line to false
    }

    private fun runLiveTranslate(applyImmediately: Boolean) {
        val (source, wasSelected) = currentTextForTranslation()
        if (source.isBlank()) {
            lastTranslatePreview = ""
            lastTranslateSource = ""
            translateStatusTv?.text = "Пиши текст — Google переведёт автоматически"
            translateStatusTv?.setTextColor(palette.hintText)
            if (applyImmediately) Toast.makeText(this, "Напиши или выдели текст", Toast.LENGTH_SHORT).show()
            return
        }
        val seq = translateSeq.incrementAndGet()
        translateStatusTv?.text = "Перевод Google…"
        translateStatusTv?.setTextColor(palette.hintText)
        val sl = translateSrc
        val tl = translateDst

        Thread {
            val res = TranslatorEngine.translate(source, sl, tl)
            handler.post {
                if (seq != translateSeq.get()) return@post
                if (!res.text.isNullOrBlank()) {
                    lastTranslateSource = source
                    lastTranslatePreview = res.text
                    translateStatusTv?.text = res.text
                    translateStatusTv?.setTextColor(palette.keyText)
                    if (applyImmediately) {
                        replaceWithTranslation(source, res.text, wasSelected)
                    }
                } else {
                    translateStatusTv?.text = res.error ?: "Ошибка сети"
                    translateStatusTv?.setTextColor(palette.hintText)
                }
            }
        }.start()
    }

    private fun replaceWithTranslation(source: String, translated: String, forceSelected: Boolean = false) {
        val conn = currentInputConnection ?: return
        val selected = conn.getSelectedText(0)?.toString().orEmpty()
        if (forceSelected || selected.isNotBlank()) {
            conn.commitText(translated, 1)
        } else if (source.isNotEmpty()) {
            conn.deleteSurroundingText(source.length, 0)
            conn.commitText(translated, 1)
        } else {
            conn.commitText(translated, 1)
        }
        lastTranslatePreview = ""
        lastTranslateSource = ""
        translateStatusTv?.text = "Готово ✓"
        performKeyFeedback(false)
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
            setOnClickListener { performKeyFeedback(false); onClick() }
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
        toolbar.addView(toolbarIcon(R.drawable.ic_translate, "Google Переводчик", translateBarOpen) {
            if (secureField) {
                Toast.makeText(this, "Переводчик отключён в паролях", Toast.LENGTH_SHORT).show()
            } else {
                translateBarOpen = !translateBarOpen
                rebuildKeyboard()
            }
        }, toolbarItemParams())
        toolbar.addView(toolbarIcon(R.drawable.ic_one_handed, "Одной рукой", oneHanded != OneHanded.OFF) {
            oneHanded = if (oneHanded == OneHanded.OFF) OneHanded.RIGHT else OneHanded.OFF
            rebuildKeyboard()
        }, toolbarItemParams())
        toolbar.addView(toolbarIcon(R.drawable.ic_more, "Фразы", panel == Panel.PHRASES) {
            panel = if (panel == Panel.PHRASES) Panel.LETTERS else Panel.PHRASES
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
                performKeyFeedback(false)
                currentInputConnection?.commitText(textToPaste, 1)
                recentClipChip = null
                refreshTopStrip()
            }
        }
        clipChipView = clipChip
        toolbar.addView(clipChip, LinearLayout.LayoutParams(-2, dp(30)).apply { setMargins(dp(4), 0, dp(4), 0) })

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
                performKeyFeedback(false)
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
                    val item = tag as? SuggestionItem ?: return@setOnClickListener
                    performKeyFeedback(false)
                    applySuggestion(item)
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
            setOnClickListener { performKeyFeedback(false); action() }
        }
    }

    private fun toolbarItemParams() = LinearLayout.LayoutParams(0, dp(34), 1f).apply {
        setMargins(dp(2), dp(2), dp(2), dp(2))
    }

    private fun createKeyGrid(): MultiTouchKeyGrid = MultiTouchKeyGrid(this).apply { host = this@RiburomImeService }

    private fun buildLetters(root: LinearLayout) {
        val grid = createKeyGrid()
        if (prefs.getBoolean("number_row", false)) {
            val numH = (keyHeight() * 0.78f).toInt()
            val numRow = row()
            "1234567890".forEach { ch ->
                val s = ch.toString()
                val v = makeSimpleKeyView(s, KeyTone.LETTER, 18f)
                grid.registerTarget(MultiTouchKeyGrid.KeyTarget(v, MultiTouchKeyGrid.KeyKind.LETTER, previewLabel = { s }, onTap = { commit(s) }))
                numRow.addView(v, keyParams(1f, numH))
            }
            grid.addView(numRow, rowParams(numH))
        }

        val r1 = if (language == "ru") KeyMaps.ruRow1 else KeyMaps.enRow1
        val r2 = if (language == "ru") KeyMaps.ruRow2 else KeyMaps.enRow2
        val r3 = if (language == "ru") KeyMaps.ruRow3 else KeyMaps.enRow3

        val line1 = row()
        r1.forEach { line1.addView(makeLetterKey(grid, it), keyParams(1f)) }
        grid.addView(line1, rowParams())

        val line2 = row()
        if (language != "ru") addSpacer(line2, 0.5f)
        r2.forEach { line2.addView(makeLetterKey(grid, it), keyParams(1f)) }
        if (language != "ru") addSpacer(line2, 0.5f)
        grid.addView(line2, rowParams())

        val line3 = row()
        val sideW = if (language == "ru") 1.25f else 1.5f
        line3.addView(makeShiftKey(grid), keyParams(sideW))
        r3.forEach { line3.addView(makeLetterKey(grid, it), keyParams(1f)) }
        line3.addView(makeBackspaceKey(grid), keyParams(sideW))
        grid.addView(line3, rowParams())

        buildBottomRow(grid, "?123") {
            panel = Panel.SYMBOLS
            symbolsPage = 1
            rebuildKeyboard()
        }
        root.addView(grid, LinearLayout.LayoutParams(-1, -2))
    }

    private fun buildBottomRow(grid: MultiTouchKeyGrid, modeLabel: String, onModeTap: () -> Unit) {
        val line = row()
        val modeView = makeSimpleKeyView(modeLabel, KeyTone.FUNCTION, 14f, isPill = true)
        grid.registerTarget(MultiTouchKeyGrid.KeyTarget(modeView, MultiTouchKeyGrid.KeyKind.SIMPLE, onTap = onModeTap))
        line.addView(modeView, keyParams(1.45f))

        line.addView(makeSpecSymbolKey(grid, ",", KeyMaps.commaAlts, KeyTone.FUNCTION), keyParams(0.9f))
        line.addView(makeGlobeKey(grid), keyParams(0.95f))
        line.addView(makeSpacebar(grid), keyParams(4.3f))
        line.addView(makeSpecSymbolKey(grid, ".", KeyMaps.periodAlts, KeyTone.FUNCTION) {
            commit(".")
            if (prefs.getBoolean("auto_caps", true)) {
                capsState = 1
                updateLetterLabels()
            }
        }, keyParams(0.9f))
        line.addView(makeEnterKey(grid), keyParams(1.5f))
        grid.addView(line, rowParams())
    }

    private fun buildSymbols(root: LinearLayout) {
        val grid = createKeyGrid()
        val r1 = if (symbolsPage == 1) KeyMaps.sym1Row1 else KeyMaps.sym2Row1
        val r2 = if (symbolsPage == 1) KeyMaps.sym1Row2 else KeyMaps.sym2Row2
        val r3 = if (symbolsPage == 1) KeyMaps.sym1Row3 else KeyMaps.sym2Row3

        fun addSymRow(list: List<String>) {
            val line = row()
            list.forEach { s ->
                val v = makeSimpleKeyView(s, KeyTone.LETTER, 20f)
                grid.registerTarget(MultiTouchKeyGrid.KeyTarget(v, MultiTouchKeyGrid.KeyKind.SYMBOL, previewLabel = { s }, onTap = { commit(s) }))
                line.addView(v, keyParams(1f))
            }
            grid.addView(line, rowParams())
        }
        addSymRow(r1)
        addSymRow(r2)

        val third = row()
        val pageBtn = makeSimpleKeyView(if (symbolsPage == 1) "=\\<" else "?123", KeyTone.FUNCTION, 14f)
        grid.registerTarget(MultiTouchKeyGrid.KeyTarget(pageBtn, MultiTouchKeyGrid.KeyKind.SIMPLE, onTap = {
            symbolsPage = if (symbolsPage == 1) 2 else 1
            rebuildKeyboard()
        }))
        third.addView(pageBtn, keyParams(1.45f))
        r3.forEach { s ->
            val v = makeSimpleKeyView(s, KeyTone.LETTER, 20f)
            grid.registerTarget(MultiTouchKeyGrid.KeyTarget(v, MultiTouchKeyGrid.KeyKind.SYMBOL, previewLabel = { s }, onTap = { commit(s) }))
            third.addView(v, keyParams(1f))
        }
        third.addView(makeBackspaceKey(grid), keyParams(1.45f))
        grid.addView(third, rowParams())

        buildBottomRow(grid, "АБВ") {
            panel = Panel.LETTERS
            rebuildKeyboard()
        }
        root.addView(grid, LinearLayout.LayoutParams(-1, -2))
    }

    private fun buildNumberPad(root: LinearLayout) {
        val grid = createKeyGrid()
        val rows = listOf(
            listOf("1", "2", "3", "-"),
            listOf("4", "5", "6", "+"),
            listOf("7", "8", "9", ".")
        )
        rows.forEach { list ->
            val line = row()
            list.forEachIndexed { idx, v ->
                val view = makeSimpleKeyView(v, if (idx == 3) KeyTone.FUNCTION else KeyTone.LETTER, 22f)
                grid.registerTarget(MultiTouchKeyGrid.KeyTarget(view, MultiTouchKeyGrid.KeyKind.SIMPLE, onTap = { commit(v) }))
                line.addView(view, keyParams(1f))
            }
            grid.addView(line, rowParams())
        }
        val bottom = row()
        val commaV = makeSimpleKeyView(",", KeyTone.FUNCTION, 22f)
        grid.registerTarget(MultiTouchKeyGrid.KeyTarget(commaV, MultiTouchKeyGrid.KeyKind.SIMPLE, onTap = { commit(",") }))
        val zeroV = makeSimpleKeyView("0", KeyTone.LETTER, 22f)
        grid.registerTarget(MultiTouchKeyGrid.KeyTarget(zeroV, MultiTouchKeyGrid.KeyKind.SIMPLE, onTap = { commit("0") }))
        bottom.addView(commaV, keyParams(1f))
        bottom.addView(zeroV, keyParams(1f))
        bottom.addView(makeBackspaceKey(grid), keyParams(1f))
        bottom.addView(makeEnterKey(grid), keyParams(1f))
        grid.addView(bottom, rowParams())
        root.addView(grid, LinearLayout.LayoutParams(-1, -2))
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
                background = GboardTheme.keyDrawable(bg, palette.keyShadow, palette.ripple, keyRadiusPx(), borderPx(), true)
                setOnClickListener { performKeyFeedback(false); onTap() }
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
        r3.addView(editBtn("⌫") { deleteOne() }, keyParams(1f))
        root.addView(r3, rowParams(h))

        val grid = createKeyGrid()
        val r4 = row()
        val abc = makeSimpleKeyView("АБВ", KeyTone.FUNCTION, 14f, isPill = true)
        grid.registerTarget(MultiTouchKeyGrid.KeyTarget(abc, MultiTouchKeyGrid.KeyKind.SIMPLE, onTap = {
            panel = Panel.LETTERS
            textSelectMode = false
            rebuildKeyboard()
        }))
        r4.addView(abc, keyParams(1.4f))
        r4.addView(makeSpacebar(grid), keyParams(3.6f))
        r4.addView(makeEnterKey(grid), keyParams(1.5f))
        grid.addView(r4, rowParams(h))
        root.addView(grid, LinearLayout.LayoutParams(-1, -2))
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
                setOnClickListener { performKeyFeedback(false); emojiCategory = idx; rebuildKeyboard() }
            }
            tabs.addView(tab, LinearLayout.LayoutParams(-2, dp(30)).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        }
        tabsScroll.addView(tabs)
        root.addView(tabsScroll, LinearLayout.LayoutParams(-1, dp(36)))

        val isKaomoji = emojiCategory == emojiCategories.lastIndex
        val emojis = if (emojiCategory == 0) readJsonList("emoji_recent") else emojiCategories[emojiCategory].second
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (emojis.isEmpty()) {
            content.addView(TextView(this).apply {
                text = "Здесь появятся недавние эмодзи"
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(palette.hintText)
                layoutParams = LinearLayout.LayoutParams(-1, dp(120))
            })
        } else {
            val cols = if (isKaomoji) 3 else 8
            emojis.chunked(cols).forEach { group ->
                val line = row()
                group.forEach { item ->
                    val tv = TextView(this).apply {
                        text = item
                        textSize = if (isKaomoji) 14f else 24f
                        gravity = Gravity.CENTER
                        setTextColor(palette.keyText)
                        background = GboardTheme.keyDrawable(
                            if (isKaomoji) palette.keyBg else Color.TRANSPARENT,
                            0,
                            palette.ripple,
                            dp(10).toFloat(),
                            0,
                            isKaomoji
                        )
                        setOnClickListener {
                            performKeyFeedback(false)
                            currentInputConnection?.commitText(item, 1)
                            if (!isKaomoji) addRecentEmoji(item)
                        }
                    }
                    line.addView(tv, LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                        if (isKaomoji) setMargins(dp(3), dp(3), dp(3), dp(3))
                    })
                }
                repeat(cols - group.size) { addSpacer(line, 1f) }
                content.addView(line, LinearLayout.LayoutParams(-1, dp(46)))
            }
        }
        val panelH = dp(keyHeight() * 3 + 12)
        root.addView(ScrollView(this).apply { addView(content) }, LinearLayout.LayoutParams(-1, panelH))

        val grid = createKeyGrid()
        val bottom = row()
        val abc = makeSimpleKeyView("АБВ", KeyTone.FUNCTION, 14f, isPill = true)
        grid.registerTarget(MultiTouchKeyGrid.KeyTarget(abc, MultiTouchKeyGrid.KeyKind.SIMPLE, onTap = { panel = Panel.LETTERS; rebuildKeyboard() }))
        bottom.addView(abc, keyParams(1.4f))
        bottom.addView(makeSpacebar(grid), keyParams(3.8f))
        bottom.addView(makeBackspaceKey(grid), keyParams(1.4f))
        grid.addView(bottom, rowParams())
        root.addView(grid, LinearLayout.LayoutParams(-1, -2))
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
                    background = GboardTheme.keyDrawable(palette.keyBg, palette.keyShadow, palette.ripple, keyRadiusPx(), borderPx(), true)
                }
                val preview = TextView(this).apply {
                    text = value.replace("\n", " ").take(140)
                    textSize = 13f
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(palette.keyText)
                    setOnClickListener {
                        performKeyFeedback(false)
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
                    setOnClickListener { performKeyFeedback(false); togglePinnedClip(value) }
                }
                card.addView(pin, LinearLayout.LayoutParams(dp(34), dp(36)))
                val del = TextView(this).apply {
                    text = "×"
                    textSize = 20f
                    gravity = Gravity.CENTER
                    setTextColor(palette.hintText)
                    setOnClickListener { performKeyFeedback(false); deleteClipboardItem(value) }
                }
                card.addView(del, LinearLayout.LayoutParams(dp(30), dp(36)))
                list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(2), dp(3), dp(2), dp(3)) })
            }
        }

        val panelH = dp(keyHeight() * 3 + 38)
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, panelH))

        val grid = createKeyGrid()
        val bottom = row()
        val abc = makeSimpleKeyView("АБВ", KeyTone.FUNCTION, 14f, isPill = true)
        grid.registerTarget(MultiTouchKeyGrid.KeyTarget(abc, MultiTouchKeyGrid.KeyKind.SIMPLE, onTap = { panel = Panel.LETTERS; rebuildKeyboard() }))
        val clearBtn = makeSimpleKeyView("Очистить", KeyTone.FUNCTION, 13f)
        grid.registerTarget(MultiTouchKeyGrid.KeyTarget(clearBtn, MultiTouchKeyGrid.KeyKind.SIMPLE, onTap = { clearClipboard() }))
        bottom.addView(abc, keyParams(1.4f))
        bottom.addView(clearBtn, keyParams(2.2f))
        bottom.addView(makeBackspaceKey(grid), keyParams(1.4f))
        grid.addView(bottom, rowParams())
        root.addView(grid, LinearLayout.LayoutParams(-1, -2))
    }

    private fun makeLetterKey(grid: MultiTouchKeyGrid, spec: KeySpec): View {
        val container = FrameLayout(this).apply { background = keyBg(KeyTone.LETTER) }
        val boldKeys = prefs.getBoolean("bold_keys", false)
        val mainTv = TextView(this).apply {
            text = displayLetter(spec.label)
            textSize = keyFontSize(if (language == "ru") 20.5f else 22f)
            gravity = Gravity.CENTER
            includeFontPadding = false
            typeface = Typeface.create(if (boldKeys) "sans-serif-medium" else "sans-serif", if (boldKeys) Typeface.BOLD else Typeface.NORMAL)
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

        grid.registerTarget(
            MultiTouchKeyGrid.KeyTarget(
                view = container,
                kind = MultiTouchKeyGrid.KeyKind.LETTER,
                previewLabel = { displayLetter(spec.label) },
                altsProvider = {
                    spec.alts.map { alt ->
                        if (capsState > 0 && alt.length == 1 && alt[0].isLetter()) alt.uppercase(Locale.getDefault()) else alt
                    }
                },
                onTap = { commit(displayLetter(spec.label)) },
                onAltPicked = { alt -> commit(alt) }
            )
        )
        return container
    }

    private fun makeSpecSymbolKey(
        grid: MultiTouchKeyGrid,
        label: String,
        alts: List<String>,
        tone: KeyTone,
        customTap: (() -> Unit)? = null
    ): View {
        val container = FrameLayout(this).apply { background = keyBg(tone) }
        val tv = TextView(this).apply {
            text = label
            textSize = 21f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextColor(palette.keyText)
        }
        container.addView(tv, FrameLayout.LayoutParams(-1, -1))
        grid.registerTarget(
            MultiTouchKeyGrid.KeyTarget(
                view = container,
                kind = MultiTouchKeyGrid.KeyKind.SYMBOL,
                previewLabel = { label },
                altsProvider = { alts },
                onTap = { if (customTap != null) customTap() else commit(label) },
                onAltPicked = { commit(it) }
            )
        )
        return container
    }

    private fun makeShiftKey(grid: MultiTouchKeyGrid): View {
        val box = FrameLayout(this)
        val icon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        box.addView(icon, FrameLayout.LayoutParams(-1, -1))
        shiftKeyView = box
        shiftIconView = icon
        updateShiftAppearance()

        grid.registerTarget(
            MultiTouchKeyGrid.KeyTarget(
                view = box,
                kind = MultiTouchKeyGrid.KeyKind.SHIFT,
                onShiftDown = {
                    shiftStateBeforeHold = capsState
                    if (capsState == 0) {
                        capsState = 1
                        updateLetterLabels()
                    }
                },
                onShiftUp = { typedWhileHeld ->
                    if (typedWhileHeld) {
                        capsState = 0
                        updateLetterLabels()
                    } else {
                        val now = System.currentTimeMillis()
                        capsState = when {
                            shiftStateBeforeHold == 0 -> 1
                            shiftStateBeforeHold == 1 && now - lastShiftTapAt < 400L -> 2
                            else -> 0
                        }
                        lastShiftTapAt = now
                        updateLetterLabels()
                    }
                }
            )
        )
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
            keyRadiusPx(),
            borderPx(),
            true
        )
    }

    private fun makeGlobeKey(grid: MultiTouchKeyGrid): View {
        val box = FrameLayout(this).apply { background = keyBg(KeyTone.FUNCTION) }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_language)
            imageTintList = ColorStateList.valueOf(palette.keyText)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(9), dp(9), dp(9), dp(9))
        }
        box.addView(icon, FrameLayout.LayoutParams(-1, -1))
        grid.registerTarget(
            MultiTouchKeyGrid.KeyTarget(
                view = box,
                kind = MultiTouchKeyGrid.KeyKind.SIMPLE,
                onTap = { switchLanguage() },
                onLongPress = { (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker() }
            )
        )
        return box
    }

    private fun makeEnterKey(grid: MultiTouchKeyGrid): View {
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
                (keyRadiusPx() + dp(14)).coerceAtMost(dp(26).toFloat()),
                borderPx(),
                true
            )
        }
        val icon = ImageView(this).apply {
            setImageResource(iconRes)
            imageTintList = ColorStateList.valueOf(palette.actionKeyIcon)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(11), dp(11), dp(11), dp(11))
        }
        box.addView(icon, FrameLayout.LayoutParams(-1, -1))
        grid.registerTarget(
            MultiTouchKeyGrid.KeyTarget(
                view = box,
                kind = MultiTouchKeyGrid.KeyKind.SIMPLE,
                onTap = { performEnter() }
            )
        )
        return box
    }

    private fun makeBackspaceKey(grid: MultiTouchKeyGrid): View {
        val box = FrameLayout(this).apply { background = keyBg(KeyTone.FUNCTION) }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_backspace)
            imageTintList = ColorStateList.valueOf(palette.keyText)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        box.addView(icon, FrameLayout.LayoutParams(-1, -1))
        grid.registerTarget(
            MultiTouchKeyGrid.KeyTarget(
                view = box,
                kind = MultiTouchKeyGrid.KeyKind.BACKSPACE,
                onBackspaceTap = { deleteOne() },
                onBackspaceRepeat = { deleteOne() },
                onBackspaceSwipeWord = { buf ->
                    if (prefs.getBoolean("swipe_delete", true)) deleteWordInto(buf)
                },
                onBackspaceSwipeEnd = { deleted ->
                    lastDeletedSwipeText = deleted
                    forceToolbar = false
                    refreshTopStrip()
                }
            )
        )
        return box
    }

    private fun makeSpacebar(grid: MultiTouchKeyGrid): TextView {
        val label = if (language == "ru") "Русский" else "English"
        val tv = TextView(this).apply {
            text = label
            textSize = 12.5f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextColor(palette.hintText)
            background = keyBg(KeyTone.LETTER)
        }
        grid.registerTarget(
            MultiTouchKeyGrid.KeyTarget(
                view = tv,
                kind = MultiTouchKeyGrid.KeyKind.SPACE,
                onTap = { insertSpace() },
                onSpaceCursorStep = { dir -> if (prefs.getBoolean("space_cursor", true)) moveCursor(dir) },
                onSpaceLongPress = { switchLanguage() }
            )
        )
        return tv
    }

    private fun makeSimpleKeyView(label: String, tone: KeyTone, size: Float, isPill: Boolean = false): TextView {
        return TextView(this).apply {
            text = label
            textSize = keyFontSize(size)
            gravity = Gravity.CENTER
            maxLines = 1
            includeFontPadding = false
            typeface = Typeface.create(if (tone == KeyTone.LETTER) "sans-serif" else "sans-serif-medium", Typeface.NORMAL)
            setTextColor(if (tone == KeyTone.ACTION) palette.actionKeyIcon else palette.keyText)
            background = keyBg(tone, if (isPill) dp(22).toFloat() else keyRadiusPx())
        }
    }

    private fun keyRadiusPx(): Float = dp(prefs.getInt("key_radius_dp", 8).coerceIn(2, 22)).toFloat()
    private fun borderPx(): Int = if (palette.keyBorders) dp(1) else 0
    private fun keyFontSize(baseSp: Float): Float {
        val scale = prefs.getInt("font_scale", 100).coerceIn(85, 125) / 100f
        return baseSp * scale
    }

    private fun keyBg(tone: KeyTone, radiusPx: Float = keyRadiusPx()) = GboardTheme.keyDrawable(
        bgColor = when (tone) {
            KeyTone.LETTER -> palette.keyBg
            KeyTone.FUNCTION -> palette.funcKeyBg
            KeyTone.ACTION -> palette.actionKeyBg
        },
        shadowColor = palette.keyShadow,
        rippleColor = palette.ripple,
        radiusPx = radiusPx,
        shadowPx = borderPx(),
        showSurface = palette.keyBorders || tone != KeyTone.LETTER
    )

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

    private fun updateLetterLabels() {
        letterLabels.forEach { (view, letter) -> view.text = displayLetter(letter) }
        updateShiftAppearance()
    }

    private fun commit(value: String) {
        val conn = currentInputConnection ?: return
        if (prefs.getBoolean("smart_punct", true) && value in listOf(",", ".", "!", "?", ":", ";")) {
            val before = conn.getTextBeforeCursor(2, 0)?.toString().orEmpty()
            if (before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()) {
                conn.deleteSurroundingText(1, 0)
                conn.commitText(value + " ", 1)
                if (value in listOf(".", "!", "?") && prefs.getBoolean("auto_caps", true)) {
                    capsState = 1
                    updateLetterLabels()
                }
                scheduleSuggestions()
                scheduleLiveTranslateIfOpen()
                return
            }
        }
        conn.commitText(value, 1)
        if (value.length == 1 && value[0].isLetter() && capsState == 1) {
            capsState = 0
            updateLetterLabels()
        } else if (value in listOf(".", "!", "?", "\n") && prefs.getBoolean("auto_caps", true)) {
            capsState = 1
            updateLetterLabels()
        }
        scheduleSuggestions()
        scheduleLiveTranslateIfOpen()
    }

    private fun insertSpace() {
        val connection = currentInputConnection ?: return
        val finishedWord = currentWord()
        if (!secureField && finishedWord.length >= 2) {
            if (lastCommittedWord.isNotBlank()) {
                SmartAssist.learnBigram(lastCommittedWord, finishedWord, language, prefs)
            }
            KeyMaps.learnWord(finishedWord, language, prefs)
            lastCommittedWord = finishedWord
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
        scheduleSuggestions()
        scheduleLiveTranslateIfOpen()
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
        scheduleLiveTranslateIfOpen()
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
            lastCommittedWord = ""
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

    private fun vibrate(ms: Long = 8L) {
        if (!prefs.getBoolean("haptics", true)) return
        val strength = prefs.getInt("haptic_strength", 35).coerceIn(5, 100)
        val scaledMs = (ms * (0.6f + strength / 100f)).toLong().coerceIn(4L, 40L)
        val amp = (strength * 2.55f).toInt().coerceIn(10, 255)
        try {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(scaledMs, amp))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(scaledMs)
            }
        } catch (_: Exception) {}
    }

    private fun keyHeight() = prefs.getInt("key_height", 49).coerceIn(40, 62)
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun rebuildKeyboard() { setInputView(buildKeyboard()) }

    private fun openSettings() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
