package com.riburom.keyboard

import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build

data class GboardPalette(
    val id: String,
    val title: String,
    val isDark: Boolean,
    val boardBg: Int,
    val boardBgEnd: Int,
    val stripBg: Int,
    val keyBg: Int,
    val keyPressedBg: Int,
    val keyShadow: Int,
    val funcKeyBg: Int,
    val funcKeyPressedBg: Int,
    val actionKeyBg: Int,
    val actionKeyIcon: Int,
    val shiftActiveBg: Int,
    val shiftActiveIcon: Int,
    val keyText: Int,
    val hintText: Int,
    val toolbarIcon: Int,
    val toolbarActiveBg: Int,
    val popupBg: Int,
    val popupHighlightBg: Int,
    val popupText: Int,
    val divider: Int,
    val ripple: Int,
    val keyBorders: Boolean
)

object GboardTheme {
    const val MODE_YANDEX = "yandex"
    const val MODE_SKY = "sky"
    const val MODE_MINT = "mint"
    const val MODE_PEACH = "peach"
    const val MODE_LAVENDER = "lavender"
    const val MODE_DYNAMIC = "dynamic"
    const val MODE_LIGHT = "light"
    const val MODE_AUTO = "auto"
    const val MODE_DARK = "dark"
    const val MODE_OCEAN = "ocean"
    const val MODE_GRAPHITE = "graphite"
    const val MODE_AMOLED = "amoled"

    val allThemeIds = listOf(
        MODE_YANDEX, MODE_SKY, MODE_MINT, MODE_PEACH,
        MODE_LAVENDER, MODE_DYNAMIC, MODE_LIGHT, MODE_AUTO,
        MODE_DARK, MODE_OCEAN, MODE_GRAPHITE, MODE_AMOLED
    )

    fun resolve(context: Context, prefs: SharedPreferences): GboardPalette {
        val mode = prefs.getString("theme_mode", null) ?: MODE_YANDEX
        val keyBorders = prefs.getBoolean("key_borders", true)
        return resolveById(context, mode, keyBorders)
    }

    fun boardDrawable(p: GboardPalette): Drawable {
        return if (p.boardBg == p.boardBgEnd) {
            GradientDrawable().apply { setColor(p.boardBg) }
        } else {
            GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(p.boardBg, p.boardBgEnd))
        }
    }

    fun resolveById(context: Context, mode: String, keyBorders: Boolean = true): GboardPalette {
        val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val useDark = when (mode) {
            MODE_DARK, MODE_AMOLED, MODE_OCEAN, MODE_GRAPHITE -> true
            MODE_YANDEX, MODE_SKY, MODE_MINT, MODE_PEACH, MODE_LAVENDER, MODE_LIGHT -> false
            else -> systemDark
        }

        if (mode == MODE_DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return dynamicPalette(context, useDark, keyBorders)
        }

        return when (mode) {
            MODE_YANDEX -> GboardPalette(
                MODE_YANDEX, "Яндекс Солнце", false,
                boardBg = Color.parseColor("#F4F5F7"), boardBgEnd = Color.parseColor("#ECEEF2"),
                stripBg = Color.parseColor("#F4F5F7"),
                keyBg = Color.parseColor("#FFFFFF"), keyPressedBg = Color.parseColor("#FFF2B2"),
                keyShadow = Color.parseColor("#D3D7DF"), funcKeyBg = Color.parseColor("#E3E6EC"),
                funcKeyPressedBg = Color.parseColor("#D4D8E2"), actionKeyBg = Color.parseColor("#FFCC00"),
                actionKeyIcon = Color.parseColor("#1A1A1A"), shiftActiveBg = Color.parseColor("#FFE066"),
                shiftActiveIcon = Color.parseColor("#1A1A1A"), keyText = Color.parseColor("#1C1E21"),
                hintText = Color.parseColor("#757B85"), toolbarIcon = Color.parseColor("#4A4F57"),
                toolbarActiveBg = Color.parseColor("#FFF0A6"), popupBg = Color.parseColor("#FFFFFF"),
                popupHighlightBg = Color.parseColor("#FFCC00"), popupText = Color.parseColor("#1C1E21"),
                divider = Color.parseColor("#DCE0E8"), ripple = Color.argb(65, 255, 204, 0), keyBorders = keyBorders
            )
            MODE_SKY -> GboardPalette(
                MODE_SKY, "Небесная", false,
                boardBg = Color.parseColor("#E6F2FF"), boardBgEnd = Color.parseColor("#D6E8FF"),
                stripBg = Color.parseColor("#E6F2FF"),
                keyBg = Color.parseColor("#FFFFFF"), keyPressedBg = Color.parseColor("#CDE4FF"),
                keyShadow = Color.parseColor("#B8D2F0"), funcKeyBg = Color.parseColor("#CBE1FA"),
                funcKeyPressedBg = Color.parseColor("#B4D4F7"), actionKeyBg = Color.parseColor("#0077FF"),
                actionKeyIcon = Color.parseColor("#FFFFFF"), shiftActiveBg = Color.parseColor("#BBD9FF"),
                shiftActiveIcon = Color.parseColor("#004EA8"), keyText = Color.parseColor("#142438"),
                hintText = Color.parseColor("#5A7494"), toolbarIcon = Color.parseColor("#2F4F75"),
                toolbarActiveBg = Color.parseColor("#C2DEFF"), popupBg = Color.parseColor("#FFFFFF"),
                popupHighlightBg = Color.parseColor("#0077FF"), popupText = Color.parseColor("#142438"),
                divider = Color.parseColor("#C3DAF5"), ripple = Color.argb(50, 0, 119, 255), keyBorders = keyBorders
            )
            MODE_MINT -> GboardPalette(
                MODE_MINT, "Мята", false,
                boardBg = Color.parseColor("#E5F6EE"), boardBgEnd = Color.parseColor("#D5EFE3"),
                stripBg = Color.parseColor("#E5F6EE"),
                keyBg = Color.parseColor("#FFFFFF"), keyPressedBg = Color.parseColor("#C6ECD9"),
                keyShadow = Color.parseColor("#B5DBC8"), funcKeyBg = Color.parseColor("#C7E8D8"),
                funcKeyPressedBg = Color.parseColor("#B0DEC8"), actionKeyBg = Color.parseColor("#00A86B"),
                actionKeyIcon = Color.parseColor("#FFFFFF"), shiftActiveBg = Color.parseColor("#B6EAD2"),
                shiftActiveIcon = Color.parseColor("#005C3A"), keyText = Color.parseColor("#142B21"),
                hintText = Color.parseColor("#4E7866"), toolbarIcon = Color.parseColor("#2D5C48"),
                toolbarActiveBg = Color.parseColor("#BCE6D2"), popupBg = Color.parseColor("#FFFFFF"),
                popupHighlightBg = Color.parseColor("#00A86B"), popupText = Color.parseColor("#142B21"),
                divider = Color.parseColor("#C2E3D3"), ripple = Color.argb(50, 0, 168, 107), keyBorders = keyBorders
            )
            MODE_PEACH -> GboardPalette(
                MODE_PEACH, "Персик", false,
                boardBg = Color.parseColor("#FFF0E8"), boardBgEnd = Color.parseColor("#FFE2D4"),
                stripBg = Color.parseColor("#FFF0E8"),
                keyBg = Color.parseColor("#FFFFFF"), keyPressedBg = Color.parseColor("#FFD7C2"),
                keyShadow = Color.parseColor("#E8C6B5"), funcKeyBg = Color.parseColor("#FCDCC9"),
                funcKeyPressedBg = Color.parseColor("#F7CBB2"), actionKeyBg = Color.parseColor("#FF6B35"),
                actionKeyIcon = Color.parseColor("#FFFFFF"), shiftActiveBg = Color.parseColor("#FFD2BD"),
                shiftActiveIcon = Color.parseColor("#9E330D"), keyText = Color.parseColor("#2E1C14"),
                hintText = Color.parseColor("#8C6352"), toolbarIcon = Color.parseColor("#6E4535"),
                toolbarActiveBg = Color.parseColor("#FFD6C2"), popupBg = Color.parseColor("#FFFFFF"),
                popupHighlightBg = Color.parseColor("#FF6B35"), popupText = Color.parseColor("#2E1C14"),
                divider = Color.parseColor("#F0D0C0"), ripple = Color.argb(50, 255, 107, 53), keyBorders = keyBorders
            )
            MODE_LAVENDER -> GboardPalette(
                MODE_LAVENDER, "Лаванда", false,
                boardBg = Color.parseColor("#F1ECFF"), boardBgEnd = Color.parseColor("#E4DCFF"),
                stripBg = Color.parseColor("#F1ECFF"),
                keyBg = Color.parseColor("#FFFFFF"), keyPressedBg = Color.parseColor("#DCD0FF"),
                keyShadow = Color.parseColor("#CBC0EB"), funcKeyBg = Color.parseColor("#DDD3FA"),
                funcKeyPressedBg = Color.parseColor("#CCC0F5"), actionKeyBg = Color.parseColor("#7C4DFF"),
                actionKeyIcon = Color.parseColor("#FFFFFF"), shiftActiveBg = Color.parseColor("#D4C4FF"),
                shiftActiveIcon = Color.parseColor("#4520B0"), keyText = Color.parseColor("#221A38"),
                hintText = Color.parseColor("#6D618C"), toolbarIcon = Color.parseColor("#4D4070"),
                toolbarActiveBg = Color.parseColor("#D8CCFA"), popupBg = Color.parseColor("#FFFFFF"),
                popupHighlightBg = Color.parseColor("#7C4DFF"), popupText = Color.parseColor("#221A38"),
                divider = Color.parseColor("#D5CBF0"), ripple = Color.argb(50, 124, 77, 255), keyBorders = keyBorders
            )
            MODE_AMOLED -> GboardPalette(
                MODE_AMOLED, "AMOLED", true,
                boardBg = Color.parseColor("#000000"), boardBgEnd = Color.parseColor("#000000"),
                stripBg = Color.parseColor("#050505"),
                keyBg = Color.parseColor("#1B1C1E"), keyPressedBg = Color.parseColor("#2E3035"),
                keyShadow = Color.parseColor("#000000"), funcKeyBg = Color.parseColor("#121315"),
                funcKeyPressedBg = Color.parseColor("#25272B"), actionKeyBg = Color.parseColor("#8AB4F8"),
                actionKeyIcon = Color.parseColor("#062E6F"), shiftActiveBg = Color.parseColor("#8AB4F8"),
                shiftActiveIcon = Color.parseColor("#062E6F"), keyText = Color.parseColor("#F2F2F7"),
                hintText = Color.parseColor("#8E8E93"), toolbarIcon = Color.parseColor("#C7C7CC"),
                toolbarActiveBg = Color.parseColor("#2A2C30"), popupBg = Color.parseColor("#2C2E33"),
                popupHighlightBg = Color.parseColor("#8AB4F8"), popupText = Color.parseColor("#FFFFFF"),
                divider = Color.parseColor("#222428"), ripple = Color.argb(65, 255, 255, 255), keyBorders = keyBorders
            )
            MODE_OCEAN -> GboardPalette(
                MODE_OCEAN, "Океан", true,
                boardBg = Color.parseColor("#0F1D2C"), boardBgEnd = Color.parseColor("#14283D"),
                stripBg = Color.parseColor("#0F1D2C"),
                keyBg = Color.parseColor("#1C3147"), keyPressedBg = Color.parseColor("#2B4866"),
                keyShadow = Color.parseColor("#08111A"), funcKeyBg = Color.parseColor("#152638"),
                funcKeyPressedBg = Color.parseColor("#233C56"), actionKeyBg = Color.parseColor("#4FC3F7"),
                actionKeyIcon = Color.parseColor("#052438"), shiftActiveBg = Color.parseColor("#81D4FA"),
                shiftActiveIcon = Color.parseColor("#052438"), keyText = Color.parseColor("#EAF4FF"),
                hintText = Color.parseColor("#8FB2D1"), toolbarIcon = Color.parseColor("#B8D4EE"),
                toolbarActiveBg = Color.parseColor("#233E5A"), popupBg = Color.parseColor("#25405C"),
                popupHighlightBg = Color.parseColor("#4FC3F7"), popupText = Color.parseColor("#FFFFFF"),
                divider = Color.parseColor("#20374F"), ripple = Color.argb(60, 79, 195, 247), keyBorders = keyBorders
            )
            MODE_GRAPHITE -> GboardPalette(
                MODE_GRAPHITE, "Графит", true,
                boardBg = Color.parseColor("#222428"), boardBgEnd = Color.parseColor("#1C1E22"),
                stripBg = Color.parseColor("#222428"),
                keyBg = Color.parseColor("#373A40"), keyPressedBg = Color.parseColor("#4C5058"),
                keyShadow = Color.parseColor("#141619"), funcKeyBg = Color.parseColor("#2C2F34"),
                funcKeyPressedBg = Color.parseColor("#3F434A"), actionKeyBg = Color.parseColor("#FFCC00"),
                actionKeyIcon = Color.parseColor("#1A1C1E"), shiftActiveBg = Color.parseColor("#FFE066"),
                shiftActiveIcon = Color.parseColor("#1A1C1E"), keyText = Color.parseColor("#F0F2F5"),
                hintText = Color.parseColor("#A0A6B0"), toolbarIcon = Color.parseColor("#C6CBD2"),
                toolbarActiveBg = Color.parseColor("#41454D"), popupBg = Color.parseColor("#464A52"),
                popupHighlightBg = Color.parseColor("#FFCC00"), popupText = Color.parseColor("#FFFFFF"),
                divider = Color.parseColor("#34373D"), ripple = Color.argb(55, 255, 204, 0), keyBorders = keyBorders
            )
            else -> if (useDark) {
                GboardPalette(
                    mode, if (mode == MODE_AUTO) "Системная" else if (mode == MODE_DYNAMIC) "Material You" else "Тёмная", true,
                    boardBg = Color.parseColor("#1B1B1F"), boardBgEnd = Color.parseColor("#1B1B1F"),
                    stripBg = Color.parseColor("#1B1B1F"),
                    keyBg = Color.parseColor("#303136"), keyPressedBg = Color.parseColor("#45474F"),
                    keyShadow = Color.parseColor("#101114"), funcKeyBg = Color.parseColor("#25262B"),
                    funcKeyPressedBg = Color.parseColor("#383A42"), actionKeyBg = Color.parseColor("#A8C7FA"),
                    actionKeyIcon = Color.parseColor("#062E6F"), shiftActiveBg = Color.parseColor("#D3E3FD"),
                    shiftActiveIcon = Color.parseColor("#062E6F"), keyText = Color.parseColor("#E3E3E8"),
                    hintText = Color.parseColor("#9AA0A6"), toolbarIcon = Color.parseColor("#C4C7C5"),
                    toolbarActiveBg = Color.parseColor("#393B42"), popupBg = Color.parseColor("#3C4043"),
                    popupHighlightBg = Color.parseColor("#A8C7FA"), popupText = Color.parseColor("#F1F3F4"),
                    divider = Color.parseColor("#2F3136"), ripple = Color.argb(55, 255, 255, 255), keyBorders = keyBorders
                )
            } else {
                GboardPalette(
                    mode, if (mode == MODE_AUTO) "Системная" else if (mode == MODE_DYNAMIC) "Material You" else "Светлая", false,
                    boardBg = Color.parseColor("#ECEFF4"), boardBgEnd = Color.parseColor("#ECEFF4"),
                    stripBg = Color.parseColor("#ECEFF4"),
                    keyBg = Color.parseColor("#FFFFFF"), keyPressedBg = Color.parseColor("#DCE3EE"),
                    keyShadow = Color.parseColor("#C5CBD3"), funcKeyBg = Color.parseColor("#D7DFEA"),
                    funcKeyPressedBg = Color.parseColor("#C2CDE0"), actionKeyBg = Color.parseColor("#1A73E8"),
                    actionKeyIcon = Color.parseColor("#FFFFFF"), shiftActiveBg = Color.parseColor("#D3E3FD"),
                    shiftActiveIcon = Color.parseColor("#0B57D0"), keyText = Color.parseColor("#1F1F1F"),
                    hintText = Color.parseColor("#5F6368"), toolbarIcon = Color.parseColor("#444746"),
                    toolbarActiveBg = Color.parseColor("#D3E3FD"), popupBg = Color.parseColor("#FFFFFF"),
                    popupHighlightBg = Color.parseColor("#1A73E8"), popupText = Color.parseColor("#1F1F1F"),
                    divider = Color.parseColor("#D5DBE3"), ripple = Color.argb(45, 26, 115, 232), keyBorders = keyBorders
                )
            }
        }
    }

    private fun dynamicPalette(context: Context, dark: Boolean, keyBorders: Boolean): GboardPalette {
        fun sys(resId: Int): Int = context.getColor(resId)
        return if (dark) {
            GboardPalette(
                MODE_DYNAMIC, "Material You", true,
                boardBg = sys(android.R.color.system_neutral1_900),
                boardBgEnd = sys(android.R.color.system_neutral1_900),
                stripBg = sys(android.R.color.system_neutral1_900),
                keyBg = sys(android.R.color.system_neutral2_800),
                keyPressedBg = sys(android.R.color.system_neutral2_700),
                keyShadow = sys(android.R.color.system_neutral1_1000),
                funcKeyBg = sys(android.R.color.system_accent2_800),
                funcKeyPressedBg = sys(android.R.color.system_accent2_700),
                actionKeyBg = sys(android.R.color.system_accent1_200),
                actionKeyIcon = sys(android.R.color.system_accent1_900),
                shiftActiveBg = sys(android.R.color.system_accent1_200),
                shiftActiveIcon = sys(android.R.color.system_accent1_900),
                keyText = sys(android.R.color.system_neutral1_50),
                hintText = sys(android.R.color.system_neutral2_300),
                toolbarIcon = sys(android.R.color.system_neutral2_200),
                toolbarActiveBg = sys(android.R.color.system_accent2_700),
                popupBg = sys(android.R.color.system_neutral2_700),
                popupHighlightBg = sys(android.R.color.system_accent1_200),
                popupText = sys(android.R.color.system_neutral1_50),
                divider = sys(android.R.color.system_neutral2_800),
                ripple = Color.argb(55, 255, 255, 255),
                keyBorders = keyBorders
            )
        } else {
            GboardPalette(
                MODE_DYNAMIC, "Material You", false,
                boardBg = sys(android.R.color.system_neutral2_100),
                boardBgEnd = sys(android.R.color.system_neutral2_100),
                stripBg = sys(android.R.color.system_neutral2_100),
                keyBg = sys(android.R.color.system_neutral1_0),
                keyPressedBg = sys(android.R.color.system_accent2_100),
                keyShadow = sys(android.R.color.system_neutral2_200),
                funcKeyBg = sys(android.R.color.system_accent2_100),
                funcKeyPressedBg = sys(android.R.color.system_accent2_200),
                actionKeyBg = sys(android.R.color.system_accent1_600),
                actionKeyIcon = sys(android.R.color.system_neutral1_0),
                shiftActiveBg = sys(android.R.color.system_accent1_100),
                shiftActiveIcon = sys(android.R.color.system_accent1_800),
                keyText = sys(android.R.color.system_neutral1_900),
                hintText = sys(android.R.color.system_neutral2_600),
                toolbarIcon = sys(android.R.color.system_neutral2_700),
                toolbarActiveBg = sys(android.R.color.system_accent1_100),
                popupBg = sys(android.R.color.system_neutral1_0),
                popupHighlightBg = sys(android.R.color.system_accent1_600),
                popupText = sys(android.R.color.system_neutral1_900),
                divider = sys(android.R.color.system_neutral2_200),
                ripple = Color.argb(40, 0, 0, 0),
                keyBorders = keyBorders
            )
        }
    }

    fun keyDrawable(
        bgColor: Int,
        shadowColor: Int,
        rippleColor: Int,
        radiusPx: Float,
        shadowPx: Int,
        showSurface: Boolean
    ): Drawable {
        val mask = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = radiusPx
        }
        if (!showSurface) {
            return RippleDrawable(ColorStateList.valueOf(rippleColor), null, mask)
        }
        val face = GradientDrawable().apply {
            setColor(bgColor)
            cornerRadius = radiusPx
        }
        val content: Drawable = if (shadowPx > 0) {
            val shadow = GradientDrawable().apply {
                setColor(shadowColor)
                cornerRadius = radiusPx
            }
            LayerDrawable(arrayOf(shadow, face)).apply {
                setLayerInset(1, 0, 0, 0, shadowPx)
            }
        } else {
            face
        }
        return RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask)
    }
}
