package com.riburom.keyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("riburom", Context.MODE_PRIVATE) }
    private val palettes = listOf(
        "#607D8B" to "Серо-синий", "#718579" to "Шалфейный", "#8A7B70" to "Тёплый серый",
        "#77839A" to "Стальной", "#8D887B" to "Песочный", "#737B83" to "Графитовый"
    )
    private val ink = Color.rgb(31, 39, 49)
    private val pageColor = Color.rgb(244, 246, 249)
    private var accent = "#607D8B"
    private lateinit var page: LinearLayout
    private lateinit var heightLabel: TextView
    private lateinit var endpoint: EditText
    private lateinit var apiKey: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val storedAccent = prefs.getString("accent", "#607D8B") ?: "#607D8B"
        accent = if (storedAccent == "#6750A4") "#607D8B" else storedAccent
        prefs.edit().putString("accent", accent).apply()
        window.statusBarColor = pageColor
        window.navigationBarColor = pageColor
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(28))
            setBackgroundColor(pageColor)
        }
        setContentView(android.widget.ScrollView(this).apply { addView(page); clipToPadding = false })

        page.addView(label("Riburom", 30f, true, ink))
        page.addView(label("Настройки клавиатуры", 14f, false, Color.DKGRAY))
        page.addView(space(4))

        val connection = card()
        connection.addView(label("Подключение", 18f, true, ink))
        connection.addView(label("Разреши клавиатуру в настройках Android, затем выбери её способом ввода.", 13f, false, Color.DKGRAY))
        connection.addView(button("Включить Riburom") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) })
        connection.addView(button("Выбрать Riburom") {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        })
        page.addView(connection)

        val appearance = card()
        appearance.addView(label("Внешний вид", 18f, true, ink))
        appearance.addView(label("Цвет акцента", 13f, false, Color.DKGRAY))
        val swatches = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        palettes.forEach { (hex, name) ->
            val swatch = TextView(this).apply {
                text = if (accent == hex) "✓" else ""
                textSize = 17f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                contentDescription = name
                background = rounded(Color.parseColor(hex), 24)
                setOnClickListener { accent = hex; prefs.edit().putString("accent", hex).apply(); recreate() }
            }
            swatches.addView(swatch, LinearLayout.LayoutParams(dp(40), dp(40)).apply {
                setMargins(dp(4), dp(8), dp(4), dp(8))
            })
        }
        appearance.addView(swatches)
        appearance.addView(Switch(this).apply {
            text = "Тёмная тема"
            setTextColor(ink)
            isChecked = prefs.getBoolean("dark_theme", false)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("dark_theme", checked).apply() }
        })
        appearance.addView(Switch(this).apply {
            text = "Вибрация клавиш"
            setTextColor(ink)
            isChecked = prefs.getBoolean("haptics", true)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("haptics", checked).apply() }
        })
        appearance.addView(Switch(this).apply {
            text = "Цифровой ряд сверху"
            setTextColor(ink)
            isChecked = prefs.getBoolean("number_row", false)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("number_row", checked).apply() }
        })
        heightLabel = label("Высота клавиш: " + prefs.getInt("key_height", 46), 14f, false, ink)
        appearance.addView(heightLabel)
        appearance.addView(SeekBar(this).apply {
            max = 16
            progress = (prefs.getInt("key_height", 46) - 42).coerceIn(0, 16)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = progress + 42
                    heightLabel.text = "Высота клавиш: " + value
                    if (fromUser) prefs.edit().putInt("key_height", value).apply()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        })
        page.addView(appearance)

        val translation = card()
        translation.addView(label("Переводчик", 18f, true, ink))
        translation.addView(label("Кнопка ⇄ переводит выделенный текст или текущую строку. Отправка происходит только после нажатия кнопки.", 13f, false, Color.DKGRAY))
        endpoint = EditText(this).apply {
            setSingleLine(true); textSize = 14f
            hint = "HTTPS-адрес LibreTranslate"
            setText(prefs.getString("translate_url", "https://libretranslate.de/translate"))
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = rounded(Color.WHITE, 14)
        }
        translation.addView(endpoint, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) })
        apiKey = EditText(this).apply {
            setSingleLine(true); textSize = 14f
            hint = "API-ключ (если требуется)"
            setText(prefs.getString("translate_key", ""))
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = rounded(Color.WHITE, 14)
        }
        translation.addView(apiKey, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) })
        translation.addView(button("Сохранить настройки перевода") {
            val address = endpoint.text.toString().trim()
            if (!address.startsWith("https://")) Toast.makeText(this, "Укажи HTTPS-адрес", Toast.LENGTH_LONG).show()
            else {
                prefs.edit().putString("translate_url", address).putString("translate_key", apiKey.text.toString().trim()).apply()
                Toast.makeText(this, "Сохранено", Toast.LENGTH_SHORT).show()
            }
        })
        page.addView(translation)

        val privacy = card()
        privacy.addView(label("Приватность", 18f, true, ink))
        privacy.addView(label("История буфера хранится на устройстве (до 20 текстовых записей). Набираемый текст не отправляется. Для перевода указанный текст отправляется на выбранный сервер только после нажатия ⇄. Не отправляй пароли и коды подтверждения.", 13f, false, Color.DKGRAY))
        privacy.addView(button("Очистить историю буфера") {
            prefs.edit().remove("clipboard_history").apply()
            Toast.makeText(this, "История очищена", Toast.LENGTH_SHORT).show()
        })
        page.addView(privacy)
        page.addView(label("Riburom 1.2.0 • Android 6.0+", 12f, false, Color.GRAY).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
        })
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(16))
        background = rounded(Color.WHITE, 22)
        elevation = dp(1).toFloat()
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }
    }

    private fun label(value: String, size: Float, bold: Boolean, color: Int) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        typeface = if (bold) Typeface.create("sans-serif-medium", 0) else Typeface.create("sans-serif", 0)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun button(value: String, action: () -> Unit) = Button(this).apply {
        text = value; isAllCaps = false; textSize = 14f
        setTextColor(Color.WHITE)
        background = rounded(Color.parseColor(accent), 18)
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }

    private fun space(height: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(height)) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
}
