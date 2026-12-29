package com.riburom.keyboard

import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator

object KeyAnimator {
    const val STYLE_SPRING = "spring"
    const val STYLE_SUBTLE = "subtle"
    const val STYLE_OFF = "off"

    private val overshoot = OvershootInterpolator(2.2f)
    private val decel = DecelerateInterpolator(1.6f)

    fun onKeyDown(view: View, style: String) {
        if (style == STYLE_OFF) return
        view.animate().cancel()
        val scale = if (style == STYLE_SPRING) 0.90f else 0.95f
        val dur = if (style == STYLE_SPRING) 45L else 35L
        view.animate()
            .scaleX(scale)
            .scaleY(scale)
            .setDuration(dur)
            .setInterpolator(decel)
            .start()
    }

    fun onKeyUp(view: View, style: String) {
        if (style == STYLE_OFF) {
            view.scaleX = 1f
            view.scaleY = 1f
            return
        }
        view.animate().cancel()
        if (style == STYLE_SPRING) {
            view.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(150L)
                .setInterpolator(overshoot)
                .start()
        } else {
            view.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(90L)
                .setInterpolator(decel)
                .start()
        }
    }

    fun animatePanelIn(view: View, style: String) {
        if (style == STYLE_OFF) return
        view.alpha = 0f
        view.translationY = 14f
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(130L)
            .setInterpolator(decel)
            .start()
    }

    fun animatePopupIn(view: View) {
        view.animate().cancel()
        view.scaleX = 0.82f
        view.scaleY = 0.82f
        view.alpha = 0.4f
        view.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(90L)
            .setInterpolator(overshoot)
            .start()
    }
}
