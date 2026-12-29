package com.riburom.keyboard

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class MainActivity : Activity() {

    private enum class Screen { HOME, THEME, PREFS, GESTURES, SMART, SNIPPETS, PHRASES, TRANSLATE, DATA }

    private val prefs by lazy { getSharedPreferences("riburom", Context.MODE_PRIVATE) }
    private lateinit var palette: GboardPalette
    private var screen = Screen.HOME

    private var pageBg = 0
    private var cardBg = 0
    private var chipBg = 0
    private var ink = 0
    private var subInk = 0
    private var accent = 0
    private var accentText = 0
    private var dividerColor = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (screen != Screen.HOME) {
            screen = Screen.HOME
            render()
        } else {
            super.onBackPressed()
        }
    }

    private fun applyColors() {
        palette = GboardTheme.resolve(this, prefs)
        pageBg = if (palette.isDark) Color.parseColor("#121316") else Color.parseColor("#F3F5F9")
        cardBg = if (palette.isDark) Color.parseColor("#1E2025") else Color.WHITE
        chipBg = if (palette.isDark) Color.parseColor("#2C2F36") else Color.parseColor("#E9EEF6")
        ink = palette.keyText
        subInk = palette.hintText
        accent = palette.actionKeyBg
        accentText = palette.actionKeyIcon
        dividerColor = palette.divider

        window.statusBarColor = pageBg
        window.navigationBarColor = pageBg
        @Suppress("DEPRECATION")
        var flags = 0
        if (!palette.isDark) {
            @Suppress("DEPRECATION")
            flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
        }
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = flags
    }

    private fun render() {
        applyColors()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pageBg)
        }

        root.addView(buildHeader(), LinearLayout.LayoutParams(-1, -2))

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(28))
        }

        when (screen) {
            Screen.HOME -> renderHome(body)
            Screen.THEME -> renderThemes(body)
            Screen.PREFS -> renderPrefs(body)
            Screen.GESTURES -> renderGestures(body)
            Screen.SMART -> renderSmart(body)
            Screen.SNIPPETS -> renderSnippets(body)
            Screen.PHRASES -> renderPhrases(body)
            Screen.TRANSLATE -> renderTranslate(body)
            Screen.DATA -> renderData(body)
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(body)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun buildHeader(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(14), dp(16), dp(10))
            setBackgroundColor(pageBg)
        }
        if (screen != Screen.HOME) {
            val back = ImageView(this).apply {
                setImageResource(R.drawable.ic_back)
                imageTintList = ColorStateList.valueOf(ink)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(10), dp(10), dp(10), dp(10))
                background = rounded(chipBg, 22)
                setOnClickListener {
                    screen = Screen.HOME
                    render()
                }
            }
            bar.addView(back, LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(12) })
        }
        val title = when (screen) {
            Screen.HOME -> "Настройки"
            Screen.THEME -> "Тема и анимации"
            Screen.PREFS -> "Настройки ввода"
            Screen.GESTURES -> "Жесты и клавиши"
            Screen.SMART -> "Умный ввод"
            Screen.SNIPPETS -> "Сокращения"
            Screen.PHRASES -> "Быстрые фразы"
            Screen.TRANSLATE -> "Google Переводчик"
            Screen.DATA -> "Данные и сброс"
        }
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(label(title, if (screen == Screen.HOME) 28f else 22f, true, ink))
        if (screen == Screen.HOME) {
            titleCol.addView(label("Riburom 5.0.0 • Hybrid Gboard + Яндекс", 12.5f, false, subInk))
        }
        bar.addView(titleCol, LinearLayout.LayoutParams(0, -2, 1f))
        return bar
    }

    private fun renderHome(body: LinearLayout) {
        val setup = card()
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(button("Включить", accent, accentText) {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { rightMargin = dp(6) })
        btnRow.addView(button("Выбрать", chipBg, ink) {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { leftMargin = dp(6) })
        setup.addView(btnRow)

        val testInput = EditText(this).apply {
            hint = "Проверь анимацию, мультитач и фразы здесь…"
            setHintTextColor(subInk)
            setTextColor(ink)
            textSize = 14f
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(chipBg, 14)
        }
        setup.addView(testInput, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        body.addView(setup)

        val menuCard = card(padV = 6)
        val currentThemeName = palette.title
        val animLabel = when (prefs.getString("anim_style", KeyAnimator.STYLE_SPRING)) {
            KeyAnimator.STYLE_OFF -> "Без анимации"
            KeyAnimator.STYLE_SUBTLE -> "Плавная"
            else -> "Пружина"
        }
        val langName = if ((prefs.getString("last_lang", "ru") ?: "ru") == "ru") "Русский / English" else "English / Русский"
        val srcTitle = TranslatorEngine.findByCode(prefs.getString("tr_src", "auto") ?: "auto").name
        val dstTitle = TranslatorEngine.findByCode(prefs.getString("tr_dst", "en") ?: "en").name
        val snippetCount = SmartAssist.getSnippets(prefs).size
        val phraseCount = SmartAssist.getQuickPhrases(prefs).size

        menuCard.addView(menuRow(R.drawable.ic_palette, "Тема и анимации", "$currentThemeName • $animLabel") { screen = Screen.THEME; render() })
        menuCard.addView(hairline())
        menuCard.addView(menuRow(R.drawable.ic_tune, "Настройки ввода", "Высота, скругление, шрифт, звук") { screen = Screen.PREFS; render() })
        menuCard.addView(hairline())
        menuCard.addView(menuRow(R.drawable.ic_gesture, "Жесты и клавиши", "Свайп ⌫, курсор, мультитач") { screen = Screen.GESTURES; render() })
        menuCard.addView(hairline())
        menuCard.addView(menuRow(R.drawable.ic_spellcheck, "Умный ввод", "Подсказки, эмодзи, калькулятор") { screen = Screen.SMART; render() })
        menuCard.addView(hairline())
        menuCard.addView(menuRow(R.drawable.ic_more, "Быстрые фразы", "$phraseCount фраз • панель как в Яндексе") { screen = Screen.PHRASES; render() })
        menuCard.addView(hairline())
        menuCard.addView(menuRow(R.drawable.ic_language, "Сокращения", "$snippetCount шт. • спс → спасибо") { screen = Screen.SNIPPETS; render() })
        menuCard.addView(hairline())
        menuCard.addView(menuRow(R.drawable.ic_translate, "Google Переводчик", "$srcTitle → $dstTitle • бесплатно") { screen = Screen.TRANSLATE; render() })
        menuCard.addView(hairline())
        menuCard.addView(menuRow(R.drawable.ic_clipboard, "Данные и сброс", "Языки: $langName • буфер и словарь") { screen = Screen.DATA; render() })
        body.addView(menuCard)
    }

    private fun renderThemes(body: LinearLayout) {
        val currentMode = prefs.getString("theme_mode", null) ?: GboardTheme.MODE_YANDEX
        val borders = prefs.getBoolean("key_borders", true)

        val animCard = card()
        animCard.addView(label("Анимация клавиш и панелей", 14f, true, ink))
        val animRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        }
        val currentAnim = prefs.getString("anim_style", KeyAnimator.STYLE_SPRING) ?: KeyAnimator.STYLE_SPRING
        listOf(
            KeyAnimator.STYLE_SPRING to "Пружина",
            KeyAnimator.STYLE_SUBTLE to "Плавная",
            KeyAnimator.STYLE_OFF to "Выкл"
        ).forEachIndexed { idx, (id, title) ->
            val active = currentAnim == id
            val pill = button(title, if (active) accent else chipBg, if (active) accentText else ink) {
                prefs.edit().putString("anim_style", id).apply()
                render()
            }
            pill.layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                if (idx > 0) leftMargin = dp(6)
            }
            animRow.addView(pill)
        }
        animCard.addView(animRow)
        body.addView(animCard)

        val gridCard = card()
        gridCard.addView(label("12 тем (Яндекс + Gboard)", 14f, true, ink))
        gridCard.addView(label("Яркие светлые, градиенты, Material You и тёмные", 12.5f, false, subInk))

        GboardTheme.allThemeIds.chunked(2).forEach { pair ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
            }
            pair.forEachIndexed { idx, themeId ->
                val preview = buildThemeCard(themeId, currentMode == themeId, borders)
                row.addView(preview, LinearLayout.LayoutParams(0, -2, 1f).apply {
                    if (idx == 0) rightMargin = dp(5) else leftMargin = dp(5)
                })
            }
            if (pair.size == 1) {
                row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { leftMargin = dp(5) })
            }
            gridCard.addView(row)
        }
        body.addView(gridCard)

        val opts = card()
        opts.addView(toggleRow("Границы клавиш", "Рамки и тени", "key_borders", true) { render() })
        opts.addView(hairline())
        opts.addView(toggleRow("Всплывающие клавиши", "Анимированное превью над пальцем", "key_preview", true))
        opts.addView(hairline())
        opts.addView(toggleRow("Подсказки символов", "Цифры и знаки в углу клавиш", "show_hints", true))
        body.addView(opts)
    }

    private fun buildThemeCard(themeId: String, selected: Boolean, borders: Boolean): View {
        val p = GboardTheme.resolveById(this, themeId, borders)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = GradientDrawable().apply {
                if (p.boardBg == p.boardBgEnd) setColor(p.boardBg)
                else {
                    orientation = GradientDrawable.Orientation.TOP_BOTTOM
                    colors = intArrayOf(p.boardBg, p.boardBgEnd)
                }
                cornerRadius = dp(16).toFloat()
                setStroke(dp(if (selected) 2 else 1), if (selected) accent else dividerColor)
            }
            setOnClickListener {
                prefs.edit()
                    .putString("theme_mode", themeId)
                    .putBoolean("dark_theme", p.isDark)
                    .apply()
                render()
            }
        }

        fun miniRow(counts: Int, hasAction: Boolean = false) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(-1, dp(13)).apply { topMargin = dp(3) }
            for (i in 0 until counts) {
                val color = when {
                    hasAction && i == counts - 1 -> p.actionKeyBg
                    hasAction && i == 0 -> p.funcKeyBg
                    else -> if (borders) p.keyBg else Color.TRANSPARENT
                }
                val weight = if (hasAction && i == 2) 2.6f else 1f
                addView(View(this@MainActivity).apply {
                    background = rounded(color, 3)
                }, LinearLayout.LayoutParams(0, -1, weight).apply {
                    setMargins(dp(1), 0, dp(1), 0)
                })
            }
        }
        card.addView(miniRow(7))
        card.addView(miniRow(6))
        card.addView(miniRow(4, hasAction = true))

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }
        }
        footer.addView(label(p.title, 12.5f, true, p.keyText), LinearLayout.LayoutParams(0, -2, 1f))
        if (selected) {
            val badge = TextView(this).apply {
                text = "✓"
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(accentText)
                background = rounded(accent, 10)
            }
            footer.addView(badge, LinearLayout.LayoutParams(dp(18), dp(18)))
        }
        card.addView(footer)
        return card
    }

    private fun renderPrefs(body: LinearLayout) {
        val layoutCard = card()
        layoutCard.addView(toggleRow("Цифровой ряд сверху", "Отдельная строка 1–0 над буквами", "number_row", false))
        layoutCard.addView(hairline())
        layoutCard.addView(toggleRow("Жирный шрифт клавиш", "Чёткие буквы как в Яндексе", "bold_keys", false))
        layoutCard.addView(hairline())
        layoutCard.addView(sliderRow("Высота клавиш", "key_height", 40, 62, 49, "dp"))
        layoutCard.addView(hairline())
        layoutCard.addView(sliderRow("Скругление клавиш", "key_radius_dp", 2, 22, 8, "dp"))
        layoutCard.addView(hairline())
        layoutCard.addView(sliderRow("Размер шрифта", "font_scale", 85, 125, 100, "%", step = 5))
        layoutCard.addView(hairline())
        layoutCard.addView(sliderRow("Отступ снизу", "bottom_padding_dp", 0, 28, 6, "dp"))
        body.addView(layoutCard)

        val fbCard = card()
        fbCard.addView(toggleRow("Вибрация при нажатии", "Тактильный отклик клавиш", "haptics", true))
        fbCard.addView(hairline())
        fbCard.addView(sliderRow("Сила вибрации", "haptic_strength", 5, 100, 35, "%"))
        fbCard.addView(hairline())
        fbCard.addView(toggleRow("Звук нажатия клавиш", "Системный клик при печати", "sound_on_keypress", false))
        body.addView(fbCard)
    }

    private fun renderGestures(body: LinearLayout) {
        val c = card()
        c.addView(toggleRow("Удаление слов свайпом", "Свайп влево от ⌫ с откатом", "swipe_delete", true))
        c.addView(hairline())
        c.addView(toggleRow("Курсор свайпом по пробелу", "Води пальцем по пробелу", "space_cursor", true))
        c.addView(hairline())
        c.addView(sliderRow("Задержка долгого нажатия", "long_press_ms", 150, 600, 260, "мс", step = 10))
        body.addView(c)
    }

    private fun renderSmart(body: LinearLayout) {
        val c = card()
        c.addView(toggleRow("Подсказки и автоисправление", "Словарь + правка опечаток", "show_suggestions", true))
        c.addView(hairline())
        c.addView(toggleRow("Предсказание следующего слова", "Обучается на парах слов", "next_word_predict", true))
        c.addView(hairline())
        c.addView(toggleRow("Подсказки эмодзи", "Пишешь «огонь» → 🔥", "emoji_suggestions", true))
        c.addView(hairline())
        c.addView(toggleRow("Автозаглавная буква", "Заглавная в начале фразы", "auto_caps", true))
        c.addView(hairline())
        c.addView(toggleRow("Умная пунктуация", "Убирает лишний пробел перед знаками", "smart_punct", true))
        c.addView(hairline())
        c.addView(toggleRow("Точка двойным пробелом", "Быстрая точка в конце", "double_space_period", true))
        c.addView(hairline())
        c.addView(toggleRow("Текстовые сокращения", "спс → спасибо в подсказках", "snippets_enabled", true))
        body.addView(c)
    }

    private fun renderPhrases(body: LinearLayout) {
        val top = card()
        top.addView(label("Панель быстрых фраз", 14f, true, ink))
        top.addView(label("Открывается иконкой «•••» на верхней панели клавиатуры.", 12.5f, false, subInk))
        top.addView(button("+ Добавить фразу", accent, accentText) {
            val et = EditText(this).apply { hint = "Напр. Буду через 5 минут" }
            AlertDialog.Builder(this)
                .setTitle("Новая фраза")
                .setView(et)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Добавить") { _, _ ->
                    val txt = et.text.toString().trim()
                    if (txt.isNotEmpty()) {
                        SmartAssist.saveQuickPhrases(prefs, SmartAssist.getQuickPhrases(prefs) + txt)
                        render()
                    }
                }.show()
        })
        body.addView(top)

        val phrases = SmartAssist.getQuickPhrases(prefs)
        val list = card(padV = 6)
        phrases.forEachIndexed { idx, phrase ->
            if (idx > 0) list.addView(hairline())
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(10), dp(4), dp(10))
            }
            row.addView(label(phrase, 14f, false, ink), LinearLayout.LayoutParams(0, -2, 1f))
            val del = TextView(this).apply {
                text = "×"
                textSize = 22f
                gravity = Gravity.CENTER
                setTextColor(subInk)
                setOnClickListener {
                    SmartAssist.saveQuickPhrases(prefs, phrases.filterNot { it == phrase })
                    render()
                }
            }
            row.addView(del, LinearLayout.LayoutParams(dp(40), dp(40)))
            list.addView(row)
        }
        body.addView(list)
    }

    private fun renderSnippets(body: LinearLayout) {
        val topCard = card()
        topCard.addView(label("Быстрые сокращения", 14f, true, ink))
        topCard.addView(button("+ Добавить сокращение", accent, accentText) { showAddSnippetDialog() })
        body.addView(topCard)

        val map = SmartAssist.getSnippets(prefs)
        val listCard = card(padV = 6)
        map.entries.forEachIndexed { idx, (k, v) ->
            if (idx > 0) listCard.addView(hairline())
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(10), dp(4), dp(10))
            }
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(label(k, 15f, true, accent))
            col.addView(label(v, 13.5f, false, ink))
            row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
            val del = TextView(this).apply {
                text = "×"
                textSize = 22f
                gravity = Gravity.CENTER
                setTextColor(subInk)
                setOnClickListener {
                    val copy = LinkedHashMap(map)
                    copy.remove(k)
                    SmartAssist.saveSnippets(prefs, copy)
                    render()
                }
            }
            row.addView(del, LinearLayout.LayoutParams(dp(40), dp(40)))
            listCard.addView(row)
        }
        body.addView(listCard)
    }

    private fun showAddSnippetDialog() {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }
        val triggerEt = EditText(this).apply { hint = "Сокращение (напр. дс)"; setSingleLine(true) }
        val phraseEt = EditText(this).apply { hint = "Полный текст (напр. до связи!)" }
        wrap.addView(triggerEt)
        wrap.addView(phraseEt)

        AlertDialog.Builder(this)
            .setTitle("Новое сокращение")
            .setView(wrap)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить") { _, _ ->
                val k = triggerEt.text.toString().trim().lowercase(Locale.getDefault())
                val v = phraseEt.text.toString().trim()
                if (k.isNotEmpty() && v.isNotEmpty()) {
                    val copy = LinkedHashMap(SmartAssist.getSnippets(prefs))
                    copy[k] = v
                    SmartAssist.saveSnippets(prefs, copy)
                    render()
                } else {
                    Toast.makeText(this, "Заполни оба поля", Toast.LENGTH_SHORT).show()
                }
            }.show()
    }

    private fun renderTranslate(body: LinearLayout) {
        val info = card()
        info.addView(label("Бесплатный Google Переводчик", 15f, true, ink))
        info.addView(label("Без API-ключей и лимитов, с резервным зеркалом и MyMemory.", 13f, false, subInk))
        body.addView(info)

        val langCard = card()
        val srcCode = prefs.getString("tr_src", "auto") ?: "auto"
        val dstCode = prefs.getString("tr_dst", "en") ?: "en"

        langCard.addView(menuRow(R.drawable.ic_translate, "Язык оригинала", TranslatorEngine.findByCode(srcCode).name) {
            showLangPicker("Язык оригинала", TranslatorEngine.languages, srcCode) { chosen ->
                prefs.edit().putString("tr_src", chosen).apply()
                render()
            }
        })
        langCard.addView(hairline())
        langCard.addView(menuRow(R.drawable.ic_language, "Переводить на", TranslatorEngine.findByCode(dstCode).name) {
            showLangPicker("Язык перевода", TranslatorEngine.targetLanguages, dstCode) { chosen ->
                prefs.edit().putString("tr_dst", chosen).apply()
                render()
            }
        })
        body.addView(langCard)
    }

    private fun showLangPicker(title: String, list: List<TranslateLang>, current: String, onPick: (String) -> Unit) {
        val names = list.map { if (it.code == current) "✓ ${it.name}" else it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(names) { _, which -> onPick(list[which].code) }
            .show()
    }

    private fun renderData(body: LinearLayout) {
        val c = card()
        c.addView(button("Очистить буфер обмена", chipBg, ink) {
            prefs.edit().remove("clipboard_history").remove("clipboard_pinned").apply()
            Toast.makeText(this, "Буфер очищен", Toast.LENGTH_SHORT).show()
        })
        c.addView(button("Сбросить выученные слова и биграммы", chipBg, ink) {
            prefs.edit().remove("user_dict_ru").remove("user_dict_en").remove("bigrams_ru").remove("bigrams_en").apply()
            Toast.makeText(this, "Словарь сброшен", Toast.LENGTH_SHORT).show()
        })
        c.addView(button("Вернуть стандартные настройки", Color.parseColor("#D93025"), Color.WHITE) {
            prefs.edit().clear().apply()
            Toast.makeText(this, "Настройки сброшены", Toast.LENGTH_SHORT).show()
            screen = Screen.HOME
            render()
        })
        body.addView(c)
    }

    private fun menuRow(iconRes: Int, title: String, subtitle: String, onClick: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(12), dp(4), dp(12))
            setOnClickListener { onClick() }
        }
        val iconWrap = FrameLayout(this).apply { background = rounded(chipBg, 14) }
        val iv = ImageView(this).apply {
            setImageResource(iconRes)
            imageTintList = ColorStateList.valueOf(accent)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        iconWrap.addView(iv, FrameLayout.LayoutParams(-1, -1))
        row.addView(iconWrap, LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(14) })

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(label(title, 15.5f, true, ink))
        col.addView(label(subtitle, 12.5f, false, subInk))
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))

        val chevron = TextView(this).apply {
            text = "›"
            textSize = 22f
            setTextColor(subInk)
            setPadding(dp(6), 0, dp(4), 0)
        }
        row.addView(chevron)
        return row
    }

    private fun toggleRow(
        title: String,
        subtitle: String,
        key: String,
        defaultVal: Boolean,
        onChanged: ((Boolean) -> Unit)? = null
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(label(title, 14.5f, true, ink))
        col.addView(label(subtitle, 12f, false, subInk))
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(10) })

        val sw = Switch(this).apply {
            isChecked = prefs.getBoolean(key, defaultVal)
            thumbTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(accent, if (palette.isDark) Color.parseColor("#9AA0A6") else Color.WHITE)
            )
            trackTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(Color.argb(110, Color.red(accent), Color.green(accent), Color.blue(accent)), chipBg)
            )
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(key, checked).apply()
                onChanged?.invoke(checked)
            }
        }
        row.addView(sw)
        row.setOnClickListener { sw.toggle() }
        return row
    }

    private fun sliderRow(
        title: String,
        key: String,
        minVal: Int,
        maxVal: Int,
        defaultVal: Int,
        unit: String,
        step: Int = 1
    ): View {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(6))
        }
        val current = prefs.getInt(key, defaultVal).coerceIn(minVal, maxVal)
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        head.addView(label(title, 14.5f, true, ink), LinearLayout.LayoutParams(0, -2, 1f))
        val valueTv = label("$current $unit", 13.5f, true, accent)
        head.addView(valueTv)
        wrap.addView(head)

        val seek = SeekBar(this).apply {
            max = ((maxVal - minVal) / step).coerceAtLeast(1)
            progress = ((current - minVal) / step).coerceIn(0, max)
            progressTintList = ColorStateList.valueOf(accent)
            thumbTintList = ColorStateList.valueOf(accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = minVal + p * step
                    valueTv.text = "$v $unit"
                    if (fromUser) prefs.edit().putInt(key, v).apply()
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        wrap.addView(seek, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        return wrap
    }

    private fun card(padV: Int = 14) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(padV), dp(16), dp(padV))
        background = rounded(cardBg, 22)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
    }

    private fun hairline() = View(this).apply {
        setBackgroundColor(dividerColor)
        layoutParams = LinearLayout.LayoutParams(-1, dp(1)).apply { setMargins(0, dp(2), 0, dp(2)) }
    }

    private fun label(value: String, size: Float, bold: Boolean, color: Int) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.create("sans-serif", Typeface.NORMAL)
        setPadding(0, dp(1), 0, dp(1))
    }

    private fun button(value: String, bg: Int, fg: Int, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        textSize = 14f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(fg)
        background = rounded(bg, 22)
        stateListAnimator = null
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(10) }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
}
