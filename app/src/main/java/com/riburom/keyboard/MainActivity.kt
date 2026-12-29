package com.riburom.keyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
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
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("riburom", Context.MODE_PRIVATE) }
    private lateinit var palette: GboardPalette

    private val themeModes = listOf(
        GboardTheme.MODE_DYNAMIC to "Material You",
        GboardTheme.MODE_AUTO to "Системная",
        GboardTheme.MODE_LIGHT to "Светлая",
        GboardTheme.MODE_DARK to "Тёмная",
        GboardTheme.MODE_AMOLED to "AMOLED"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        palette = GboardTheme.resolve(this, prefs)

        val pageBg = if (palette.isDark) Color.parseColor("#121316") else Color.parseColor("#F3F5F9")
        val cardBg = if (palette.isDark) Color.parseColor("#1E2025") else Color.WHITE
        val ink = palette.keyText
        val subInk = palette.hintText
        val accent = palette.actionKeyBg
        val accentText = palette.actionKeyIcon

        window.statusBarColor = pageBg
        window.navigationBarColor = pageBg
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (!palette.isDark) {
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            } else 0
        }

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(28))
            setBackgroundColor(pageBg)
        }
        setContentView(ScrollView(this).apply { addView(page); clipToPadding = false })

        page.addView(label("Riburom", 28f, true, ink))
        page.addView(label("Клавиатура в стиле Gboard", 13.5f, false, subInk))

        // Подключение + тест
        val setupCard = card(cardBg)
        setupCard.addView(label("Подключение и тест", 17f, true, ink))
        setupCard.addView(button("1. Включить Riburom", accent, accentText) {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        setupCard.addView(button("2. Выбрать Riburom", accent, accentText) {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        })
        val testInput = EditText(this).apply {
            hint = "Нажми сюда, чтобы сразу проверить клаву…"
            setHintTextColor(subInk)
            setTextColor(ink)
            textSize = 14.5f
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(if (palette.isDark) Color.parseColor("#2B2D33") else Color.parseColor("#EEF2F7"), 14)
        }
        setupCard.addView(testInput, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        page.addView(setupCard)

        // Тема
        val themeCard = card(cardBg)
        themeCard.addView(label("Тема и вид", 17f, true, ink))
        val currentMode = prefs.getString("theme_mode", GboardTheme.MODE_DYNAMIC) ?: GboardTheme.MODE_DYNAMIC
        val themeScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val themeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        themeModes.forEach { (id, title) ->
            val active = currentMode == id
            val chip = TextView(this).apply {
                text = title
                textSize = 13f
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setTextColor(if (active) accentText else ink)
                background = rounded(if (active) accent else if (palette.isDark) Color.parseColor("#2B2D33") else Color.parseColor("#E7ECF4"), 20)
                setOnClickListener {
                    prefs.edit()
                        .putString("theme_mode", id)
                        .putBoolean("dark_theme", id == GboardTheme.MODE_DARK || id == GboardTheme.MODE_AMOLED)
                        .apply()
                    recreate()
                }
            }
            themeRow.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(3), dp(6), dp(3), dp(6)) })
        }
        themeScroll.addView(themeRow)
        themeCard.addView(themeScroll)
        themeCard.addView(toggle("Границы клавиш", "key_borders", true, ink))
        themeCard.addView(toggle("Всплывающие клавиши", "key_preview", true, ink))
        themeCard.addView(toggle("Подсказки символов на клавишах", "show_hints", true, ink))
        themeCard.addView(toggle("Цифровой ряд сверху", "number_row", false, ink))

        val heightLabel = label("Высота клавиш: " + prefs.getInt("key_height", 47) + " dp", 14f, false, ink)
        themeCard.addView(heightLabel)
        themeCard.addView(SeekBar(this).apply {
            max = 18
            progress = (prefs.getInt("key_height", 47) - 40).coerceIn(0, 18)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = p + 40
                    heightLabel.text = "Высота клавиш: $v dp"
                    if (fromUser) prefs.edit().putInt("key_height", v).apply()
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
        page.addView(themeCard)

        // Набор текста
        val typingCard = card(cardBg)
        typingCard.addView(label("Набор и жесты", 17f, true, ink))
        typingCard.addView(toggle("Вибрация клавиш", "haptics", true, ink))
        typingCard.addView(toggle("Автозаглавная буква", "auto_caps", true, ink))
        typingCard.addView(toggle("Точка двойным пробелом", "double_space_period", true, ink))

        val delayLabel = label("Задержка долгого нажатия: " + prefs.getInt("long_press_ms", 300) + " мс", 14f, false, ink)
        typingCard.addView(delayLabel)
        typingCard.addView(SeekBar(this).apply {
            max = 42
            progress = ((prefs.getInt("long_press_ms", 300) - 180) / 10).coerceIn(0, 42)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = 180 + p * 10
                    delayLabel.text = "Задержка долгого нажатия: $v мс"
                    if (fromUser) prefs.edit().putInt("long_press_ms", v).apply()
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
        typingCard.addView(label("Жесты: свайп по пробелу двигает курсор • удержание пробела меняет язык • свайп влево от ⌫ удаляет слова (с кнопкой возврата).", 12.5f, false, subInk))
        page.addView(typingCard)

        // Переводчик
        val translateCard = card(cardBg)
        translateCard.addView(label("Переводчик", 17f, true, ink))
        val endpoint = EditText(this).apply {
            setSingleLine(true); textSize = 14f; setTextColor(ink); setHintTextColor(subInk)
            hint = "HTTPS-адрес LibreTranslate"
            setText(prefs.getString("translate_url", "https://libretranslate.de/translate"))
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = rounded(if (palette.isDark) Color.parseColor("#2B2D33") else Color.parseColor("#EEF2F7"), 12)
        }
        translateCard.addView(endpoint, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(8) })
        val apiKey = EditText(this).apply {
            setSingleLine(true); textSize = 14f; setTextColor(ink); setHintTextColor(subInk)
            hint = "API-ключ (опционально)"
            setText(prefs.getString("translate_key", ""))
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = rounded(if (palette.isDark) Color.parseColor("#2B2D33") else Color.parseColor("#EEF2F7"), 12)
        }
        translateCard.addView(apiKey, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(8) })
        translateCard.addView(button("Сохранить переводчик", accent, accentText) {
            val addr = endpoint.text.toString().trim()
            if (!addr.startsWith("https://")) Toast.makeText(this, "Нужен HTTPS-адрес", Toast.LENGTH_SHORT).show()
            else {
                prefs.edit().putString("translate_url", addr).putString("translate_key", apiKey.text.toString().trim()).apply()
                Toast.makeText(this, "Сохранено", Toast.LENGTH_SHORT).show()
            }
        })
        page.addView(translateCard)

        // Данные
        val dataCard = card(cardBg)
        dataCard.addView(label("Приватность и данные", 17f, true, ink))
        dataCard.addView(button("Очистить буфер обмена", if (palette.isDark) Color.parseColor("#353840") else Color.parseColor("#E2E7F0"), ink) {
            prefs.edit().remove("clipboard_history").remove("clipboard_pinned").apply()
            Toast.makeText(this, "Буфер очищен", Toast.LENGTH_SHORT).show()
        })
        dataCard.addView(button("Сбросить выученные слова", if (palette.isDark) Color.parseColor("#353840") else Color.parseColor("#E2E7F0"), ink) {
            prefs.edit().remove("user_dict_ru").remove("user_dict_en").apply()
            Toast.makeText(this, "Словарь очищен", Toast.LENGTH_SHORT).show()
        })
        page.addView(dataCard)

        page.addView(label("Riburom 3.0.0 • Gboard Edition • Android 6.0+", 12f, false, subInk).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, 0)
        })
    }

    private fun toggle(title: String, key: String, def: Boolean, ink: Int) = Switch(this).apply {
        text = title
        textSize = 14.5f
        setTextColor(ink)
        setPadding(0, dp(8), 0, dp(8))
        isChecked = prefs.getBoolean(key, def)
        setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(key, checked).apply() }
    }

    private fun card(bg: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = rounded(bg, 22)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
    }

    private fun label(value: String, size: Float, bold: Boolean, color: Int) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.create("sans-serif", Typeface.NORMAL)
        setPadding(0, dp(3), 0, dp(3))
    }

    private fun button(value: String, bg: Int, fg: Int, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        textSize = 14f
        setTextColor(fg)
        background = rounded(bg, 20)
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
