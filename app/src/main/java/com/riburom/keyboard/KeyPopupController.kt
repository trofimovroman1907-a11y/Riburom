package com.riburom.keyboard

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import kotlin.math.max

class KeyPopupController(private val context: Context) {
    private var previewPopup: PopupWindow? = null
    private var previewText: TextView? = null
    private var altPopup: PopupWindow? = null
    private var altItems: List<String> = emptyList()
    private var altViews: List<TextView> = emptyList()
    private var altSelectedIndex = 0
    private var altAnchorX = 0f
    private var altStepPx = 1
    private var currentPalette: GboardPalette? = null

    val isAltShowing: Boolean
        get() = altPopup?.isShowing == true

    fun showPreview(anchor: View, label: String, palette: GboardPalette) {
        if (label.isBlank() || isAltShowing || !anchor.isAttachedToWindow) return
        val dm = context.resources.displayMetrics
        val w = max(anchor.width + dp(14), dp(48))
        val h = dp(58)

        val tv = previewText ?: TextView(context).apply {
            gravity = Gravity.CENTER
            includeFontPadding = false
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }.also { previewText = it }

        tv.text = label
        tv.textSize = 27f
        tv.setTextColor(palette.popupText)
        tv.background = GradientDrawable().apply {
            setColor(palette.popupBg)
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1), palette.divider)
        }
        tv.elevation = dp(8).toFloat()

        val popup = previewPopup ?: PopupWindow(tv, w, h, false).apply {
            isTouchable = false
            isClippingEnabled = false
            animationStyle = 0
        }.also { previewPopup = it }

        val loc = IntArray(2)
        anchor.getLocationInWindow(loc)
        val x = (loc[0] + anchor.width / 2 - w / 2).coerceIn(dp(4), dm.widthPixels - w - dp(4))
        val y = max(0, loc[1] - h - dp(4))

        try {
            if (popup.isShowing) {
                popup.update(x, y, w, h)
            } else {
                popup.width = w
                popup.height = h
                popup.showAtLocation(anchor, Gravity.NO_GRAVITY, x, y)
                KeyAnimator.animatePopupIn(tv)
            }
        } catch (_: Exception) {
        }
    }

    fun hidePreview() {
        try {
            if (previewPopup?.isShowing == true) previewPopup?.dismiss()
        } catch (_: Exception) {
        }
    }

    fun showAlternatives(anchor: View, options: List<String>, palette: GboardPalette, startRawX: Float) {
        hidePreview()
        hideAlternatives()
        if (options.isEmpty() || !anchor.isAttachedToWindow) return
        currentPalette = palette
        altItems = options
        altSelectedIndex = 0
        altAnchorX = startRawX
        val cellW = dp(42)
        val cellH = dp(46)
        altStepPx = cellW

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply {
                setColor(palette.popupBg)
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), palette.divider)
            }
            elevation = dp(10).toFloat()
        }

        val views = mutableListOf<TextView>()
        options.forEach { item ->
            val tv = TextView(context).apply {
                text = item
                textSize = 20f
                gravity = Gravity.CENTER
                includeFontPadding = false
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            }
            views.add(tv)
            container.addView(tv, LinearLayout.LayoutParams(cellW, cellH))
        }
        altViews = views
        updateAltSelection(0)

        val totalW = options.size * cellW + dp(8)
        val totalH = cellH + dp(8)
        val dm = context.resources.displayMetrics
        val loc = IntArray(2)
        anchor.getLocationInWindow(loc)
        val x = (loc[0] + anchor.width / 2 - totalW / 2).coerceIn(dp(4), dm.widthPixels - totalW - dp(4))
        val y = max(0, loc[1] - totalH - dp(8))

        val popup = PopupWindow(container, totalW, totalH, false).apply {
            isTouchable = false
            isClippingEnabled = false
            animationStyle = 0
        }
        altPopup = popup
        try {
            popup.showAtLocation(anchor, Gravity.NO_GRAVITY, x, y)
            KeyAnimator.animatePopupIn(container)
        } catch (_: Exception) {
        }
    }

    fun updateAltDrag(rawX: Float) {
        if (!isAltShowing || altItems.isEmpty()) return
        val delta = ((rawX - altAnchorX) / altStepPx).toInt()
        val idx = delta.coerceIn(0, altItems.lastIndex)
        if (idx != altSelectedIndex) {
            updateAltSelection(idx)
        }
    }

    fun commitSelectedAlternative(): String? {
        if (!isAltShowing || altItems.isEmpty()) return null
        val picked = altItems.getOrNull(altSelectedIndex)
        hideAlternatives()
        return picked
    }

    fun hideAlternatives() {
        try {
            if (altPopup?.isShowing == true) altPopup?.dismiss()
        } catch (_: Exception) {
        }
        altPopup = null
        altItems = emptyList()
        altViews = emptyList()
    }

    fun dismissAll() {
        hidePreview()
        hideAlternatives()
    }

    private fun updateAltSelection(index: Int) {
        altSelectedIndex = index
        val p = currentPalette ?: return
        altViews.forEachIndexed { i, tv ->
            if (i == index) {
                tv.background = GradientDrawable().apply {
                    setColor(p.popupHighlightBg)
                    cornerRadius = dp(12).toFloat()
                }
                tv.setTextColor(p.actionKeyIcon)
            } else {
                tv.background = null
                tv.setTextColor(p.popupText)
            }
        }
    }

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density + 0.5f).toInt()
}
