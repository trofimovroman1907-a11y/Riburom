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
    val isDark: Boolean,
    val boardBg: Int,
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
    const val MODE_DYNAMIC = "dynamic"
    const val MODE_AUTO = "auto"
    const val MODE_LIGHT = "light"
    const val MODE_DARK = "dark"
    const val MODE_AMOLED = "amoled"

    fun resolve(context: Context, prefs: SharedPreferences): GboardPalette {
        val mode = prefs.getString("theme_mode", null) ?: if (prefs.getBoolean("dark_theme", false)) MODE_DARK else MODE_DYNAMIC
        val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val keyBorders = prefs.getBoolean("key_borders", true)

        val useDark = when (mode) {
            MODE_DARK, MODE_AMOLED -> true
            MODE_LIGHT -> false
            else -> systemDark
        }

        if (mode == MODE_DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return dynamicPalette(context, useDark, keyBorders)
        }

        if (mode == MODE_AMOLED) {
            return GboardPalette(
                isDark = true,
                boardBg = Color.parseColor("#000000"),
                stripBg = Color.parseColor("#0A0A0A"),
                keyBg = Color.parseColor("#1C1C1E"),
                keyPressedBg = Color.parseColor("#2C2C2E"),
                keyShadow = Color.parseColor("#000000"),
                funcKeyBg = Color.parseColor("#141416"),
                funcKeyPressedBg = Color.parseColor("#242428"),
                actionKeyBg = Color.parseColor("#8AB4F8"),
                actionKeyIcon = Color.parseColor("#062E6F"),
                shiftActiveBg = Color.parseColor("#8AB4F8"),
                shiftActiveIcon = Color.parseColor("#062E6F"),
                keyText = Color.parseColor("#F2F2F7"),
                hintText = Color.parseColor("#8E8E93"),
                toolbarIcon = Color.parseColor("#C7C7CC"),
                toolbarActiveBg = Color.parseColor("#2C2C2E"),
                popupBg = Color.parseColor("#2C2C2E"),
                popupHighlightBg = Color.parseColor("#8AB4F8"),
                popupText = Color.parseColor("#FFFFFF"),
                divider = Color.parseColor("#222224"),
                ripple = Color.argb(60, 255, 255, 255),
                keyBorders = keyBorders
            )
        }

        return if (useDark) {
            GboardPalette(
                isDark = true,
                boardBg = Color.parseColor("#1B1B1F"),
                stripBg = Color.parseColor("#1B1B1F"),
                keyBg = Color.parseColor("#303136"),
                keyPressedBg = Color.parseColor("#45474F"),
                keyShadow = Color.parseColor("#101114"),
                funcKeyBg = Color.parseColor("#25262B"),
                funcKeyPressedBg = Color.parseColor("#383A42"),
                actionKeyBg = Color.parseColor("#A8C7FA"),
                actionKeyIcon = Color.parseColor("#062E6F"),
                shiftActiveBg = Color.parseColor("#D3E3FD"),
                shiftActiveIcon = Color.parseColor("#062E6F"),
                keyText = Color.parseColor("#E3E3E8"),
                hintText = Color.parseColor("#9AA0A6"),
                toolbarIcon = Color.parseColor("#C4C7C5"),
                toolbarActiveBg = Color.parseColor("#393B42"),
                popupBg = Color.parseColor("#3C4043"),
                popupHighlightBg = Color.parseColor("#A8C7FA"),
                popupText = Color.parseColor("#F1F3F4"),
                divider = Color.parseColor("#2F3136"),
                ripple = Color.argb(55, 255, 255, 255),
                keyBorders = keyBorders
            )
        } else {
            GboardPalette(
                isDark = false,
                boardBg = Color.parseColor("#ECEFF4"),
                stripBg = Color.parseColor("#ECEFF4"),
                keyBg = Color.parseColor("#FFFFFF"),
                keyPressedBg = Color.parseColor("#DCE3EE"),
                keyShadow = Color.parseColor("#C5CBD3"),
                funcKeyBg = Color.parseColor("#D7DFEA"),
                funcKeyPressedBg = Color.parseColor("#C2CDE0"),
                actionKeyBg = Color.parseColor("#1A73E8"),
                actionKeyIcon = Color.parseColor("#FFFFFF"),
                shiftActiveBg = Color.parseColor("#D3E3FD"),
                shiftActiveIcon = Color.parseColor("#0B57D0"),
                keyText = Color.parseColor("#1F1F1F"),
                hintText = Color.parseColor("#5F6368"),
                toolbarIcon = Color.parseColor("#444746"),
                toolbarActiveBg = Color.parseColor("#D3E3FD"),
                popupBg = Color.parseColor("#FFFFFF"),
                popupHighlightBg = Color.parseColor("#1A73E8"),
                popupText = Color.parseColor("#1F1F1F"),
                divider = Color.parseColor("#D5DBE3"),
                ripple = Color.argb(45, 26, 115, 232),
                keyBorders = keyBorders
            )
        }
    }

    private fun dynamicPalette(context: Context, dark: Boolean, keyBorders: Boolean): GboardPalette {
        fun sys(resId: Int): Int = context.getColor(resId)
        return if (dark) {
            GboardPalette(
                isDark = true,
                boardBg = sys(android.R.color.system_neutral1_900),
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
                isDark = false,
                boardBg = sys(android.R.color.system_neutral2_100),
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
