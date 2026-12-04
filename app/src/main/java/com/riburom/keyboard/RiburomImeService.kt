package com.riburom.keyboard

import android.content.Context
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
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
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
import kotlin.math.min

class RiburomImeService : InputMethodService() {

    private enum class Panel { LETTERS, SYMBOLS, EMOJI, CLIPBOARD }
    private enum class KeyTone { LETTER, FUNCTION, ACTION }

    private var panel = Panel.LETTERS
    private var language = "ru"
    private var capsState = 1 // 0 = lowercase, 1 = one-shot shift, 2 = caps lock
    private var lastShiftTapAt = 0L
    private var lastSpaceTapAt = 0L
    private var secureField = false
    private var numericField = false
    private var spellSession: SpellCheckerSession? = null
    private var requestedWord = ""
    private var suggestions = emptyList<String>()
    private var emojiCategory = 1

    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("riburom", Context.MODE_PRIVATE) }

    private val letterLabels = mutableListOf<Pair<TextView, String>>()
    private var shiftKey: TextView? = null
    private var suggestionStrip: LinearLayout? = null
    private val suggestionViews = mutableListOf<TextView>()
    private var clipboardManager: android.content.ClipboardManager? = null
    private var clipboardListener: android.content.ClipboardManager.OnPrimaryClipChangedListener? = null

    private val suggestionRequest = Runnable { requestSystemSuggestions() }

    private val spellListener = object : SpellCheckerSession.SpellCheckerSessionListener {
        override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
            val candidates = mutableListOf<String>()
            results?.forEach { info ->
                for (i in 0 until info.suggestionsCount) {
                    val value = info.getSuggestionAt(i)?.trim().orEmpty()
                    if (value.isNotBlank() && value !in candidates) candidates.add(value)
                    if (candidates.size == 3) break
                }
            }
            handler.post {
                if (!secureField && currentWord().equals(requestedWord, ignoreCase = true)) {
                    suggestions = candidates.take(3)
                    refreshSuggestionStrip()
                }
            }
        }

        override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {
            // Single-word suggestions are used; sentence suggestions are not requested.
        }
    }

    private val emojiCategories = listOf(
        "Недавние" to emptyList(),
        "Смайлы" to listOf(
            "😀","😃","😄","😁","😆","😅","😂","🤣","🥲","☺️","😊","😇","🙂","🙃","😉","😌",
            "😍","🥰","😘","😗","😙","😚","😋","😛","😜","🤪","😝","🤑","🤗","🤭","🫢","🫣",
            "🤫","🤔","🫡","🤐","🤨","😐","😑","😶","🫥","😶‍🌫️","😏","😒","🙄","😬","😮‍💨",
            "🤥","😌","😔","😪","🤤","😴","😷","🤒","🤕","🤢","🤮","🤧","🥵","🥶","🥴","😵‍💫",
            "🤯","🥳","🥸","😎","🤓","🧐","😕","🫤","😟","🙁","☹️","😮","😯","😲","😳","🥺",
            "🥹","😦","😧","😨","😰","😥","😢","😭","😱","😖","😣","😞","😓","😩","😫","🥱",
            "😤","😡","😠","🤬","😈","👿","💀","☠️","💩","🤡","👹","👺","👻","👽","👾","🤖",
            "🎃","😺","😸","😹","😻","😼","😽","🙀","😿","😾"
        ),
        "Люди" to listOf(
            "👋","🤚","🖐️","✋","🖖","🫱","🫲","🫳","🫴","👌","🤌","🤏","✌️","🤞","🫰","🤟",
            "🤘","🤙","👈","👉","👆","👇","☝️","🫵","👍","👎","✊","👊","🤛","🤜","👏","🙌",
            "🫶","🤲","🤝","🙏","✍️","💅","🤳","💪","🦾","🦿","🦵","🦶","👂","🦻","👃","🧠",
            "🫀","🫁","🦷","🦴","👀","👁️","👅","👄","🫦","👶","🧒","👦","👧","🧑","👨","👩",
            "🧔","👱","👴","👵","🙍","🙎","🙅","🙆","💁","🙋","🧏","🙇","🤦","🤷","🧑‍🎓","🧑‍💻"
        ),
        "Животные" to listOf(
            "🐶","🐱","🐭","🐹","🐰","🦊","🐻","🐼","🐻‍❄️","🐨","🐯","🦁","🐮","🐷","🐸","🐵",
            "🙈","🙉","🙊","🐒","🐔","🐧","🐦","🐤","🐣","🐥","🪿","🦆","🦅","🦉","🦇","🐺",
            "🐗","🐴","🦄","🫎","🫏","🐝","🪱","🐛","🦋","🐌","🐞","🐜","🪰","🪲","🪳","🦟",
            "🦗","🕷️","🦂","🐢","🐍","🦎","🦖","🦕","🐙","🦑","🦐","🦞","🦀","🐡","🐠","🐟",
            "🐬","🐳","🐋","🦈","🦭","🐊","🐅","🐆","🦓","🦍","🦧","🦣","🐘","🦛","🦏","🐪",
            "🐫","🦒","🦘","🦬","🐃","🐂","🐄","🐎","🐖","🐏","🐑","🦙","🐐","🦌","🐕","🦮"
        ),
        "Еда" to listOf(
            "🍏","🍎","🍐","🍊","🍋","🍌","🍉","🍇","🍓","🫐","🍈","🍒","🍑","🥭","🍍","🥥",
            "🥝","🍅","🍆","🥑","🥦","🥬","🥒","🌶️","🫑","🌽","🥕","🫒","🧄","🧅","🥔","🍠",
            "🥐","🥯","🍞","🥖","🥨","🧀","🥚","🍳","🧈","🥞","🧇","🥓","🥩","🍗","🍖","🦴",
            "🌭","🍔","🍟","🍕","🫓","🥪","🥙","🧆","🌮","🌯","🫔","🥗","🥘","🫕","🥫","🍝",
            "🍜","🍲","🍛","🍣","🍱","🥟","🦪","🍤","🍙","🍚","🍘","🍥","🥠","🥮","🍢","🍡",
            "🍧","🍨","🍦","🥧","🧁","🍰","🎂","🍮","🍭","🍬","🍫","🍿","🍩","🍪","🌰","🥜",
            "☕","🫖","🍵","🧃","🥤","🧋","🍶","🍺","🥛","🍼"
        ),
        "Путешествия" to listOf(
            "🚗","🚕","🚙","🚌","🚎","🏎️","🚓","🚑","🚒","🚐","🛻","🚚","🚛","🚜","🛵","🏍️",
            "🛺","🚲","🛴","🛹","🛼","🚏","🛣️","🛤️","🚦","🚥","🚧","⚓","🛟","⛵","🚤","🛳️",
            "⛴️","🛥️","🚢","✈️","🛩️","🛫","🛬","🪂","💺","🚁","🚟","🚠","🚡","🛰️","🚀","🛸",
            "🌍","🌎","🌏","🌐","🗺️","🧭","🏔️","⛰️","🌋","🗻","🏕️","🏖️","🏜️","🏝️","🏞️","🏟️"
        ),
        "Активности" to listOf(
            "⚽","🏀","🏈","⚾","🥎","🎾","🏐","🏉","🥏","🎱","🪀","🏓","🏸","🏒","🏑","🥍",
            "🏏","🪃","🥅","⛳","🪁","🏹","🎣","🤿","🥊","🥋","🎽","🛹","🛼","🛷","⛸️","🥌",
            "🎿","⛷️","🏂","🪂","🏋️","🤼","🤸","⛹️","🤺","🤾","🏌️","🏇","🧘","🏄","🏊","🤽",
            "🚣","🧗","🚵","🚴","🏆","🥇","🥈","🥉","🏅","🎖️","🏵️","🎗️","🎫","🎟️","🎪","🤹",
            "🎭","🩰","🎨","🎬","🎤","🎧","🎼","🎹","🥁","🪘","🎷","🎺","🎸","🪕","🎻","🎲"
        ),
        "Предметы" to listOf(
            "⌚","📱","📲","💻","⌨️","🖥️","🖨️","🖱️","🖲️","💽","💾","💿","📀","🎥","🎞️","📷",
            "📸","📹","📼","🔍","🔎","🕯️","💡","🔦","🏮","🪔","📔","📕","📖","📗","📘","📙",
            "📚","📓","📒","📃","📜","📄","📰","🗞️","📑","🔖","🏷️","💰","🪙","💴","💵","💶",
            "💷","💸","💳","🧾","💹","✉️","📧","📨","📩","📤","📥","📦","📫","📪","📬","📭",
            "🔑","🗝️","🔒","🔓","🔏","🔐","🧸","🪆","🎁","🎈","🎉","🎊","🎀","🪄","🪅","🪩"
        ),
        "Символы" to listOf(
            "❤️","🧡","💛","💚","💙","🩵","💜","🖤","🩶","🤍","🤎","💔","❤️‍🔥","❤️‍🩹","💕","💞",
            "💓","💗","💖","💘","💝","💟","❣️","💌","💋","💯","💢","💥","💫","💦","💨","🕳️",
            "💬","🗨️","🗯️","💭","💤","💮","♨️","💈","🛑","⚠️","🚫","✅","☑️","❌","❎","➕",
            "➖","➗","✖️","♾️","‼️","⁉️","❓","❔","❕","❗","〰️","➰","➿","🔱","⚜️","🔰",
            "🔴","🟠","🟡","🟢","🔵","🟣","⚫","⚪","🟤","🔺","🔻","🔸","🔹","🔶","🔷","⭐"
        ),
        "Флаги" to listOf(
            "🏳️","🏴","🏁","🚩","🏳️‍🌈","🏳️‍⚧️","🇷🇺","🇺🇸","🇬🇧","🇫🇮","🇩🇪","🇫🇷","🇮🇹","🇪🇸","🇯🇵","🇰🇷",
            "🇨🇳","🇺🇦","🇧🇷","🇨🇦","🇦🇺","🇳🇱","🇸🇪","🇳🇴","🇩🇰","🇵🇱","🇹🇷","🇮🇳","🇲🇽","🇦🇷","🇪🇺","🇺🇳"
        )
    )

    override fun onCreateInputView(): View = buildKeyboard()

    override fun onStartInput(info: EditorInfo?, restarting: Boolean) {
        super.onStartInput(info, restarting)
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

        suggestions = emptyList()
        requestedWord = ""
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
        removeClipboardObserver()
        handler.removeCallbacks(suggestionRequest)
        super.onFinishInputView(finishingInput)
    }

    override fun onFinishInput() {
        closeSpellChecker()
        super.onFinishInput()
    }

    private fun configureImeWindow() {
        try {
            val imeWindow = window?.window ?: return
            imeWindow.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                imeWindow.setBackgroundBlurRadius(dp(26))
            }
        } catch (_: Exception) {
            // Translucent drawable surfaces are used as fallback when window blur is unavailable.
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
        try {
            spellSession?.close()
        } catch (_: Exception) {
        }
        spellSession = null
    }

    private fun currentWord(): String {
        if (secureField || numericField) return ""
        val before = currentInputConnection?.getTextBeforeCursor(80, 0)?.toString().orEmpty()
        return before.takeLastWhile { it.isLetter() || it == '\'' || it == '’' || it == '-' }
    }

    private fun scheduleSuggestions() {
        if (secureField || numericField || panel != Panel.LETTERS) return
        val word = currentWord()
        if (word.length < 2 || spellSession == null) {
            suggestions = emptyList()
            refreshSuggestionStrip()
            return
        }
        requestedWord = word
        handler.removeCallbacks(suggestionRequest)
        handler.postDelayed(suggestionRequest, 150)
    }

    private fun requestSystemSuggestions() {
        val word = requestedWord
        if (word.length < 2 || secureField) return
        try {
            spellSession?.getSuggestions(TextInfo(word), 3)
        } catch (_: Exception) {
            suggestions = emptyList()
            refreshSuggestionStrip()
        }
    }

    private fun refreshSuggestionStrip() {
        val strip = suggestionStrip ?: return
        val show = suggestions.isNotEmpty() && panel == Panel.LETTERS && !secureField && !numericField
        strip.visibility = if (show) View.VISIBLE else View.GONE
        suggestionViews.forEachIndexed { index, view ->
            val value = suggestions.getOrNull(index).orEmpty()
            view.text = value
            view.visibility = if (value.isBlank()) View.INVISIBLE else View.VISIBLE
        }
    }

    private fun applySuggestion(value: String) {
        val word = currentWord()
        if (word.isBlank() || value.isBlank()) return
        currentInputConnection?.deleteSurroundingText(word.length, 0)
        currentInputConnection?.commitText(value + " ", 1)
        suggestions = emptyList()
        refreshSuggestionStrip()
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
                addClipboardItem(value)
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
    } catch (_: Exception) {
        emptyList()
    }

    private fun writeJsonList(key: String, values: List<String>) {
        val array = JSONArray()
        values.forEach { array.put(it) }
        prefs.edit().putString(key, array.toString()).apply()
    }

    private fun addClipboardItem(value: String) {
        val pinned = readJsonList("clipboard_pinned")
        val history = (listOf(value) + readJsonList("clipboard_history").filterNot { it == value || it in pinned })
            .take(30)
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
        rebuildKeyboard()
    }

    private fun addRecentEmoji(value: String) {
        val recent = (listOf(value) + readJsonList("emoji_recent").filterNot { it == value }).take(36)
        writeJsonList("emoji_recent", recent)
    }

    private fun buildKeyboard(): View {
        letterLabels.clear()
        shiftKey = null
        suggestionViews.clear()
        suggestionStrip = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(5), dp(4), dp(7))
            background = keyboardSurface()
            clipChildren = false
            clipToPadding = false
        }

        root.addView(buildToolbar(), LinearLayout.LayoutParams(-1, dp(40)))
        buildSuggestionStrip(root)

        when {
            numericField -> buildNumberPad(root)
            else -> when (panel) {
                Panel.LETTERS -> buildLetters(root)
                Panel.SYMBOLS -> buildSymbols(root)
                Panel.EMOJI -> buildEmojiPanel(root)
                Panel.CLIPBOARD -> buildClipboardPanel(root)
            }
        }
        return root
    }

    private fun buildToolbar(): View {
        val bar = row().apply {
            gravity = Gravity.CENTER
            setPadding(dp(2), 0, dp(2), 0)
        }
        bar.addView(toolbarIcon(R.drawable.ic_language, "Язык: " + language.uppercase()) {
            language = if (language == "ru") "en" else "ru"
            openSpellChecker()
            suggestions = emptyList()
            rebuildKeyboard()
        }, toolbarParams())
        bar.addView(toolbarIcon(R.drawable.ic_emoji, "Эмодзи") {
            panel = if (panel == Panel.EMOJI) Panel.LETTERS else Panel.EMOJI
            emojiCategory = 1
            rebuildKeyboard()
        }, toolbarParams())
        bar.addView(toolbarIcon(R.drawable.ic_clipboard, "Буфер обмена") {
            if (secureField) {
                Toast.makeText(this, "Буфер отключён в защищённых полях", Toast.LENGTH_SHORT).show()
            } else {
                panel = if (panel == Panel.CLIPBOARD) Panel.LETTERS else Panel.CLIPBOARD
                rebuildKeyboard()
            }
        }, toolbarParams())
        bar.addView(toolbarIcon(R.drawable.ic_translate, "Перевод") { translate() }, toolbarParams())
        bar.addView(toolbarIcon(R.drawable.ic_settings, "Настройки") { openSettings() }, toolbarParams())
        return bar
    }

    private fun buildSuggestionStrip(root: LinearLayout) {
        val strip = row().apply {
            gravity = Gravity.CENTER
            visibility = if (suggestions.isEmpty()) View.GONE else View.VISIBLE
        }
        repeat(3) { index ->
            val chip = TextView(this).apply {
                gravity = Gravity.CENTER
                textSize = 14f
                maxLines = 1
                includeFontPadding = false
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(primaryText())
                background = toolbarCellBackground()
                setOnClickListener { applySuggestion(text.toString()) }
            }
            suggestionViews.add(chip)
            strip.addView(chip, LinearLayout.LayoutParams(0, dp(32), 1f).apply {
                setMargins(dp(2), dp(1), dp(2), dp(2))
            })
        }
        suggestionStrip = strip
        root.addView(strip, LinearLayout.LayoutParams(-1, dp(35)))
        refreshSuggestionStrip()
    }

    private fun toolbarIcon(icon: Int, description: String, action: () -> Unit): ImageView {
        return ImageView(this).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(primaryText())
            contentDescription = description
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(8), dp(7), dp(8), dp(7))
            background = rippleBackground(toolbarCellBackground(), dp(20), if (darkMode()) 38 else 26)
            setOnClickListener {
                vibrate()
                animatePress(this)
                action()
            }
            isClickable = true
            isFocusable = true
        }
    }

    private fun buildLetters(root: LinearLayout) {
        if (prefs.getBoolean("number_row", false)) {
            addKeyRow(root, "1234567890".map { digit ->
                makeKey(digit.toString(), KeyTone.FUNCTION, 1f, 15f) { commit(digit.toString()) }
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

        addKeyRow(root, firstRow.map { makeLetterKey(it) })
        addIndentedLetterRow(root, secondRow, 0.5f)

        val bottom = row()
        shiftKey = makeShiftKey(if (language == "ru") 1.5f else 1.5f)
        bottom.addView(shiftKey, keyParams(1.5f))
        thirdRow.forEach { bottom.addView(makeLetterKey(it), keyParams(1f)) }
        bottom.addView(makeBackspaceKey(), keyParams(1.5f))
        root.addView(bottom, rowParams())

        buildTypingControlsRow(root)
    }

    private fun addIndentedLetterRow(root: LinearLayout, letters: List<String>, indent: Float) {
        val line = row()
        addSpacer(line, indent)
        letters.forEach { line.addView(makeLetterKey(it), keyParams(1f)) }
        addSpacer(line, indent)
        root.addView(line, rowParams())
    }

    private fun buildTypingControlsRow(root: LinearLayout) {
        val line = row()
        val ru = language == "ru"
        line.addView(makeKey("?123", KeyTone.FUNCTION, if (ru) 1.4f else 1.2f, 13f) {
            panel = Panel.SYMBOLS
            rebuildKeyboard()
        }, keyParams(if (ru) 1.4f else 1.2f))
        line.addView(makeKey(",", KeyTone.LETTER, if (ru) 0.8f else 0.7f, 18f, onLongPress = { commit("?") }) {
            commit(",")
        }, keyParams(if (ru) 0.8f else 0.7f))
        line.addView(makeKey("", KeyTone.FUNCTION, if (ru) 0.9f else 0.8f, 18f, icon = R.drawable.ic_emoji) {
            panel = Panel.EMOJI
            emojiCategory = 1
            rebuildKeyboard()
        }, keyParams(if (ru) 0.9f else 0.8f))
        val spaceWeight = if (ru) 6.6f else 4.9f
        line.addView(makeSpacebar(spaceWeight), keyParams(spaceWeight))
        line.addView(makeKey(".", KeyTone.LETTER, if (ru) 0.8f else 0.7f, 18f, onLongPress = { commit("!") }) {
            commit(".")
            capsState = 1
            updateLetterLabels()
        }, keyParams(if (ru) 0.8f else 0.7f))
        line.addView(makeActionKey(if (ru) 1.5f else 1.7f), keyParams(if (ru) 1.5f else 1.7f))
        root.addView(line, rowParams())
    }

    private fun makeActionKey(weight: Float): TextView {
        val action = actionLabel()
        val icon = if (action == "↵") R.drawable.ic_keyboard_return else 0
        return makeKey(action, KeyTone.ACTION, weight, actionTextSize(), icon = icon) { performEnter() }
    }

    private fun buildSymbols(root: LinearLayout) {
        addKeyRow(root, listOf("1","2","3","4","5","6","7","8","9","0").map {
            makeKey(it, KeyTone.LETTER, 1f) { commit(it) }
        })
        addKeyRow(root, listOf("@","#","$","%","&","-","+","(",")","/").map {
            makeKey(it, KeyTone.LETTER, 1f) { commit(it) }
        })
        val third = row()
        addSpacer(third, 0.45f)
        listOf("*","\"","'",":",";","!","?").forEach { symbol ->
            third.addView(makeKey(symbol, KeyTone.LETTER, 1f) { commit(symbol) }, keyParams(1f))
        }
        third.addView(makeBackspaceKey(), keyParams(1.35f))
        addSpacer(third, 0.45f)
        root.addView(third, rowParams())

        val bottom = row()
        bottom.addView(makeKey("ABC", KeyTone.FUNCTION, 1.35f, 13f) {
            panel = Panel.LETTERS
            rebuildKeyboard()
        }, keyParams(1.35f))
        bottom.addView(makeKey("=", KeyTone.LETTER, 0.8f) { commit("=") }, keyParams(0.8f))
        bottom.addView(makeKey("_", KeyTone.LETTER, 0.8f) { commit("_") }, keyParams(0.8f))
        bottom.addView(makeSpacebar(4.5f), keyParams(4.5f))
        bottom.addView(makeKey(".", KeyTone.LETTER, 0.8f) { commit(".") }, keyParams(0.8f))
        bottom.addView(makeActionKey(1.5f), keyParams(1.5f))
        root.addView(bottom, rowParams())
    }

    private fun buildNumberPad(root: LinearLayout) {
        val grid = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("-", "0", ".")
        )
        grid.forEach { values ->
            val line = row()
            addSpacer(line, 1f)
            values.forEach { value ->
                line.addView(makeKey(value, KeyTone.LETTER, 1f, 22f) { commit(value) }, keyParams(1f))
            }
            addSpacer(line, 1f)
            root.addView(line, rowParams())
        }
        val bottom = row()
        bottom.addView(makeBackspaceKey(), keyParams(1.3f))
        bottom.addView(makeActionKey(2.2f), keyParams(2.2f))
        bottom.addView(makeKey("ABC", KeyTone.FUNCTION, 1.3f, 13f) {
            panel = Panel.LETTERS
            rebuildKeyboard()
        }, keyParams(1.3f))
        root.addView(bottom, rowParams())
    }

    private fun buildEmojiPanel(root: LinearLayout) {
        val categoryScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val categoryBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        emojiCategories.forEachIndexed { index, pair ->
            val tab = TextView(this).apply {
                text = pair.first
                textSize = 12f
                includeFontPadding = false
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(7), dp(12), dp(7))
                setTextColor(primaryText())
                background = if (index == emojiCategory) selectedTabBackground() else toolbarCellBackground()
                setOnClickListener {
                    emojiCategory = index
                    rebuildKeyboard()
                }
            }
            categoryBar.addView(tab, LinearLayout.LayoutParams(-2, dp(31)).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            })
        }
        categoryScroll.addView(categoryBar)
        root.addView(categoryScroll, LinearLayout.LayoutParams(-1, dp(37)))

        val emojis = if (emojiCategory == 0) readJsonList("emoji_recent") else emojiCategories[emojiCategory].second
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (emojis.isEmpty()) {
            content.addView(TextView(this).apply {
                text = "Недавно использованные эмодзи появятся здесь"
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(secondaryText())
                layoutParams = LinearLayout.LayoutParams(-1, dp(70))
            })
        } else {
            emojis.chunked(8).forEach { group ->
                val line = row()
                group.forEach { emoji ->
                    line.addView(makeKey(emoji, KeyTone.LETTER, 1f, 22f) {
                        currentInputConnection?.commitText(emoji, 1)
                        addRecentEmoji(emoji)
                        vibrate()
                    }, keyParams(1f))
                }
                repeat(8 - group.size) { addSpacer(line, 1f) }
                content.addView(line, rowParams())
            }
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = row()
        bottom.addView(makeKey("ABC", KeyTone.FUNCTION, 1.35f, 13f) {
            panel = Panel.LETTERS
            rebuildKeyboard()
        }, keyParams(1.35f))
        bottom.addView(makeBackspaceKey(), keyParams(1.2f))
        bottom.addView(makeSpacebar(4.5f), keyParams(4.5f))
        bottom.addView(makeActionKey(1.5f), keyParams(1.5f))
        root.addView(bottom, rowParams())
    }

    private fun buildClipboardPanel(root: LinearLayout) {
        val pinned = readJsonList("clipboard_pinned")
        val items = clipboardHistory()
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        if (items.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "Скопируй текст — он появится здесь"
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(secondaryText())
                layoutParams = LinearLayout.LayoutParams(-1, dp(80))
            })
        }

        items.forEach { value ->
            val itemRow = row().apply {
                gravity = Gravity.CENTER_VERTICAL
                background = clipboardCardBackground()
                setPadding(dp(6), dp(2), dp(6), dp(2))
            }
            val preview = TextView(this).apply {
                text = value.replace("\n", " ").take(130)
                textSize = 13f
                maxLines = 2
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(primaryText())
                setPadding(dp(8), dp(4), dp(8), dp(4))
                setOnClickListener {
                    currentInputConnection?.commitText(value, 1)
                    panel = Panel.LETTERS
                    rebuildKeyboard()
                }
                setOnLongClickListener {
                    togglePinnedClip(value)
                    true
                }
            }
            itemRow.addView(preview, LinearLayout.LayoutParams(0, dp(51), 1f))
            val pin = TextView(this).apply {
                text = if (value in pinned) "★" else "☆"
                textSize = 19f
                gravity = Gravity.CENTER
                setTextColor(if (value in pinned) accentColor() else secondaryText())
                setOnClickListener { togglePinnedClip(value) }
                contentDescription = if (value in pinned) "Открепить" else "Закрепить"
            }
            itemRow.addView(pin, LinearLayout.LayoutParams(dp(38), dp(44)))
            val remove = TextView(this).apply {
                text = "×"
                textSize = 22f
                gravity = Gravity.CENTER
                setTextColor(secondaryText())
                setOnClickListener { deleteClipboardItem(value) }
                contentDescription = "Удалить"
            }
            itemRow.addView(remove, LinearLayout.LayoutParams(dp(34), dp(44)))
            list.addView(itemRow, LinearLayout.LayoutParams(-1, dp(54)).apply {
                setMargins(dp(2), dp(2), dp(2), dp(3))
            })
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(list)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = row()
        bottom.addView(makeKey("Очистить", KeyTone.FUNCTION, 1.5f, 12f) { clearClipboard() }, keyParams(1.5f))
        bottom.addView(makeSpacebar(3.2f), keyParams(3.2f))
        bottom.addView(makeKey("ABC", KeyTone.ACTION, 1.5f, 13f) {
            panel = Panel.LETTERS
            rebuildKeyboard()
        }, keyParams(1.5f))
        root.addView(bottom, rowParams())
    }

    private fun makeLetterKey(letter: String): TextView {
        val alternate: (() -> Unit)? = if (letter == "е") {
            { commit(if (capsState > 0) "Ё" else "ё") }
        } else null
        val view = makeKey(displayLetter(letter), KeyTone.LETTER, 1f, 22f, onLongPress = alternate) {
            val value = if (capsState > 0) letter.uppercase(Locale.getDefault()) else letter
            currentInputConnection?.commitText(value, 1)
            if (capsState == 1) {
                capsState = 0
                updateLetterLabels()
            }
            scheduleSuggestions()
        }
        letterLabels.add(view to letter)
        return view
    }

    private fun makeShiftKey(weight: Float): TextView {
        return makeKey(if (capsState == 2) "⇪" else "⇧", KeyTone.FUNCTION, weight, 22f) {
            cycleShift()
        }
    }

    private fun makeBackspaceKey(): TextView {
        val backspace = makeKey("⌫", KeyTone.FUNCTION, 1.4f, 22f) { }
        var held = false
        var repeated = false
        var repeatCount = 0
        val repeat = object : Runnable {
            override fun run() {
                if (!held) return
                deleteOne()
                repeatCount++
                val delay = max(30L, 125L - repeatCount * 5L)
                handler.postDelayed(this, delay)
            }
        }
        val startRepeat = Runnable {
            if (held) {
                repeated = true
                repeatCount = 0
                deleteOne()
                handler.postDelayed(repeat, 125L)
            }
        }

        backspace.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    held = true
                    repeated = false
                    repeatCount = 0
                    vibrate()
                    animateKeyDown(view)
                    handler.postDelayed(startRepeat, 360L)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    held = false
                    handler.removeCallbacks(startRepeat)
                    handler.removeCallbacks(repeat)
                    animateKeyUp(view)
                    if (!repeated && event.x >= 0 && event.x <= view.width &&
                        event.y >= 0 && event.y <= view.height) {
                        deleteOne()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    held = false
                    handler.removeCallbacks(startRepeat)
                    handler.removeCallbacks(repeat)
                    animateKeyUp(view)
                    true
                }
                else -> true
            }
        }
        return backspace
    }

    private fun makeSpacebar(weight: Float): TextView {
        val label = if (language == "ru") "Русский" else "English"
        val space = makeKey(label, KeyTone.LETTER, weight, 12f) { insertSpace() }
        var downX = 0f
        var lastX = 0f
        var cursorGesture = false

        space.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    lastX = event.x
                    cursorGesture = false
                    vibrate()
                    animateKeyDown(view)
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
                    animateKeyUp(view)
                    if (!cursorGesture && event.x >= 0 && event.x <= view.width) insertSpace()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    animateKeyUp(view)
                    true
                }
                else -> true
            }
        }
        return space
    }

    private fun makeKey(
        label: String,
        tone: KeyTone,
        weight: Float,
        size: Float = if (tone == KeyTone.LETTER) 21f else 16f,
        icon: Int = 0,
        onLongPress: (() -> Unit)? = null,
        action: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = size
            maxLines = 1
            includeFontPadding = false
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(if (tone == KeyTone.ACTION) actionText() else primaryText())
            background = keyBackground(tone)
            minWidth = 0
            minHeight = dp(keyHeight())
            isClickable = true
            isFocusable = true
            setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0)
            if (icon != 0) {
                val d = getDrawable(icon)?.mutate()
                d?.setTint(if (tone == KeyTone.ACTION) actionText() else primaryText())
                setCompoundDrawablesWithIntrinsicBounds(null, null, null, null)
                setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, null, null)
                // Icons are rendered in a small image overlay to keep text measurement stable.
                val image = ImageView(this@RiburomImeService).apply {
                    setImageResource(icon)
                    imageTintList = ColorStateList.valueOf(if (tone == KeyTone.ACTION) actionText() else primaryText())
                    layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
                }
                tag = image
                text = ""
            }
            setOnClickListener {
                vibrate()
                action()
            }
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        animateKeyDown(view)
                        vibrate()
                        if (onLongPress != null) {
                            handler.postDelayed({
                                if (view.isPressed) {
                                    view.tag = "long-pressed"
                                    onLongPress.invoke()
                                }
                            }, 430L)
                        }
                        view.isPressed = true
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        val wasLong = view.tag == "long-pressed"
                        view.isPressed = false
                        animateKeyUp(view)
                        if (onLongPress != null) handler.removeCallbacksAndMessages(null)
                        view.tag = null
                        if (!wasLong && event.x >= 0 && event.x <= view.width &&
                            event.y >= 0 && event.y <= view.height) {
                            view.performClick()
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        view.isPressed = false
                        animateKeyUp(view)
                        if (onLongPress != null) handler.removeCallbacksAndMessages(null)
                        view.tag = null
                        true
                    }
                    else -> true
                }
            }
        }
    }

    private fun toolbarParams() = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
        setMargins(dp(3), dp(1), dp(3), dp(1))
    }

    private fun addKeyRow(root: LinearLayout, keys: List<TextView>) {
        val line = row()
        keys.forEach { key ->
            val weight = key.tag as? Float ?: 1f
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
            setMargins(dp(2), dp(2), dp(2), dp(2))
        }

    private fun rowParams() =
        LinearLayout.LayoutParams(-1, dp(keyHeight() + 4))

    private fun displayLetter(letter: String): String =
        if (capsState > 0) letter.uppercase(Locale.getDefault()) else letter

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

    private fun commit(value: String) {
        currentInputConnection?.commitText(value, 1)
        if (value.length == 1 && value[0].isLetter() && capsState == 1) {
            capsState = 0
            updateLetterLabels()
        } else if (value in listOf(".", "!", "?", "\n")) {
            capsState = 1
            updateLetterLabels()
        }
        scheduleSuggestions()
    }

    private fun insertSpace() {
        val connection = currentInputConnection ?: return
        val before = connection.getTextBeforeCursor(2, 0)?.toString().orEmpty()
        val now = System.currentTimeMillis()
        val previous = before.dropLast(1).lastOrNull()
        val doubleSpace = now - lastSpaceTapAt < 450L &&
            before.endsWith(" ") && previous?.isLetterOrDigit() == true

        if (doubleSpace) {
            connection.deleteSurroundingText(1, 0)
            connection.commitText(". ", 1)
            capsState = 1
            updateLetterLabels()
        } else {
            connection.commitText(" ", 1)
        }
        lastSpaceTapAt = now
        suggestions = emptyList()
        refreshSuggestionStrip()
    }

    private fun deleteOne() {
        val connection = currentInputConnection ?: return
        if (Build.VERSION.SDK_INT >= 24) {
            connection.deleteSurroundingTextInCodePoints(1, 0)
        } else {
            connection.deleteSurroundingText(1, 0)
        }
        scheduleSuggestions()
    }

    private fun deleteWord() {
        val connection = currentInputConnection ?: return
        val before = connection.getTextBeforeCursor(500, 0)?.toString().orEmpty()
        if (before.isEmpty()) return
        var start = before.length
        while (start > 0 && before[start - 1].isWhitespace()) start--
        while (start > 0 && !before[start - 1].isWhitespace()) start--
        connection.deleteSurroundingText(before.length - start, 0)
        scheduleSuggestions()
    }

    private fun moveCursor(direction: Int) {
        val keyCode = if (direction < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        val connection = currentInputConnection ?: return
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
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

    private fun actionTextSize(): Float = when {
        actionLabel().length > 8 -> 9f
        actionLabel().length > 5 -> 10f
        else -> 18f
    }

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

    private fun animatePress(view: View) {
        view.animate().cancel()
        view.scaleX = 1f
        view.scaleY = 1f
        view.animate().scaleX(0.94f).scaleY(0.94f).setDuration(75L).start()
    }

    private fun animateKeyDown(view: View) {
        view.animate().cancel()
        view.animate().scaleX(0.94f).scaleY(0.94f).alpha(0.86f).setDuration(55L).start()
    }

    private fun animateKeyUp(view: View) {
        view.animate().cancel()
        view.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(85L).start()
    }

    private fun vibrate() {
        if (!prefs.getBoolean("haptics", true)) return
        try {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(VibrationEffect.createOneShot(7, 22))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(7)
            }
        } catch (_: Exception) {
        }
    }

    private fun keyboardSurface(): GradientDrawable {
        val colors = if (darkMode()) {
            intArrayOf(Color.argb(230, 34, 39, 46), Color.argb(220, 29, 34, 41))
        } else {
            intArrayOf(Color.argb(214, 218, 225, 233), Color.argb(204, 205, 214, 224))
        }
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors).apply {
            cornerRadius = dp(13).toFloat()
            setStroke(dp(1), if (darkMode()) Color.argb(35, 255, 255, 255) else Color.argb(90, 255, 255, 255))
        }
    }

    private fun keyBackground(tone: KeyTone): RippleDrawable {
        val colors = when {
            darkMode() && tone == KeyTone.LETTER ->
                intArrayOf(Color.argb(228, 70, 78, 88), Color.argb(218, 57, 65, 75))
            darkMode() && tone == KeyTone.FUNCTION ->
                intArrayOf(Color.argb(218, 60, 69, 80), Color.argb(205, 48, 57, 68))
            darkMode() ->
                intArrayOf(Color.argb(238, 95, 116, 137), Color.argb(225, 79, 99, 120))
            tone == KeyTone.LETTER ->
                intArrayOf(Color.argb(239, 252, 253, 255), Color.argb(226, 242, 246, 250))
            tone == KeyTone.FUNCTION ->
                intArrayOf(Color.argb(226, 224, 231, 238), Color.argb(214, 210, 219, 228))
            else ->
                intArrayOf(Color.argb(236, 195, 207, 220), Color.argb(226, 179, 194, 210))
        }
        val shape = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors).apply {
            cornerRadius = dp(8).toFloat()
            setStroke(dp(1), if (darkMode()) Color.argb(48, 255, 255, 255) else Color.argb(90, 255, 255, 255))
        }
        val mask = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = dp(8).toFloat()
        }
        val rippleColor = if (darkMode()) Color.argb(80, 255, 255, 255) else Color.argb(55, 80, 97, 113)
        return RippleDrawable(ColorStateList.valueOf(rippleColor), shape, mask)
    }

    private fun toolbarCellBackground(): GradientDrawable {
        val fill = if (darkMode()) Color.argb(28, 255, 255, 255) else Color.argb(58, 255, 255, 255)
        val edge = if (darkMode()) Color.argb(35, 255, 255, 255) else Color.argb(75, 255, 255, 255)
        return GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), edge)
        }
    }

    private fun selectedTabBackground(): GradientDrawable {
        return GradientDrawable().apply {
            setColor(if (darkMode()) Color.argb(70, 255, 255, 255) else Color.argb(170, 255, 255, 255))
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), if (darkMode()) Color.argb(55, 255, 255, 255) else Color.argb(120, 255, 255, 255))
        }
    }

    private fun clipboardCardBackground(): GradientDrawable {
        return GradientDrawable().apply {
            setColor(if (darkMode()) Color.argb(80, 255, 255, 255) else Color.argb(130, 255, 255, 255))
            cornerRadius = dp(10).toFloat()
        }
    }

    private fun rippleBackground(base: GradientDrawable, radius: Int, alpha: Int): RippleDrawable {
        val mask = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = dp(radius).toFloat()
        }
        return RippleDrawable(ColorStateList.valueOf(Color.argb(alpha, 40, 50, 60)), base, mask)
    }

    private fun toolbarParams() = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
        setMargins(dp(3), dp(1), dp(3), dp(1))
    }

    private fun accentColor() = Color.rgb(94, 116, 135)
    private fun darkMode() = prefs.getBoolean("dark_theme", false)
    private fun primaryText() = if (darkMode()) Color.rgb(245, 247, 250) else Color.rgb(32, 40, 49)
    private fun secondaryText() = if (darkMode()) Color.rgb(174, 184, 195) else Color.rgb(93, 105, 118)
    private fun actionText() = if (darkMode()) Color.WHITE else Color.rgb(29, 44, 58)
    private fun keyHeight() = prefs.getInt("key_height", 48).coerceIn(42, 58)
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun rebuildKeyboard() {
        setInputView(buildKeyboard())
    }

    private fun openSettings() {
        startActivity(
            android.content.Intent(this, MainActivity::class.java)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun translate() {
        if (secureField || numericField) return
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
                    ?: throw IllegalStateException("Сервис не вернул перевод")
            } catch (error: Exception) {
                failure = error.message ?: "Не удалось подключиться"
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
                    Toast.makeText(this, "Готово", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, failure ?: "Ошибка перевода", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun actionTextSize(): Float = when {
        actionLabel().length > 8 -> 9f
        actionLabel().length > 5 -> 10f
        else -> 18f
    }
}
