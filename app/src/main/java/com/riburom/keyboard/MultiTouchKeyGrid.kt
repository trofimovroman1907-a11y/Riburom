package com.riburom.keyboard

import android.content.Context
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

class MultiTouchKeyGrid(context: Context) : LinearLayout(context) {

    enum class KeyKind { LETTER, SYMBOL, SHIFT, BACKSPACE, SPACE, SIMPLE }

    data class KeyTarget(
        val view: View,
        val kind: KeyKind,
        val previewLabel: (() -> String)? = null,
        val altsProvider: (() -> List<String>)? = null,
        val onTap: (() -> Unit)? = null,
        val onAltPicked: ((String) -> Unit)? = null,
        val onLongPress: (() -> Unit)? = null,
        val onShiftDown: (() -> Unit)? = null,
        val onShiftUp: ((typedWhileHeld: Boolean) -> Unit)? = null,
        val onBackspaceTap: (() -> Unit)? = null,
        val onBackspaceRepeat: (() -> Unit)? = null,
        val onBackspaceSwipeWord: ((StringBuilder) -> Unit)? = null,
        val onBackspaceSwipeEnd: ((String) -> Unit)? = null,
        val onSpaceCursorStep: ((Int) -> Unit)? = null,
        val onSpaceLongPress: (() -> Unit)? = null
    )

    interface HostCallbacks {
        fun currentPalette(): GboardPalette
        fun popupController(): KeyPopupController
        fun isKeyPreviewEnabled(): Boolean
        fun longPressDelayMs(): Long
        fun animationStyle(): String
        fun performKeyFeedback(heavy: Boolean)
    }

    private data class PointerSession(
        val pointerId: Int,
        var target: KeyTarget,
        val downX: Float,
        val downY: Float,
        var lastX: Float,
        var lastRawX: Float,
        var committed: Boolean = false,
        var altOpened: Boolean = false,
        var longTriggered: Boolean = false,
        var bsRepeated: Boolean = false,
        var bsSwipeDeleting: Boolean = false,
        var bsRepeatCount: Int = 0,
        val bsSwipeBuffer: StringBuilder = StringBuilder(),
        var spaceCursorGesture: Boolean = false,
        var typedWhileShiftHeld: Boolean = false,
        var timerA: Runnable? = null,
        var timerB: Runnable? = null
    )

    var host: HostCallbacks? = null

    private val handler = Handler(Looper.getMainLooper())
    private val targets = mutableListOf<KeyTarget>()
    private val sessions = LinkedHashMap<Int, PointerSession>()
    private val tmpRect = Rect()
    private val gridLoc = IntArray(2)
    private val viewLoc = IntArray(2)

    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false
        isMotionEventSplittingEnabled = false
    }

    fun registerTarget(target: KeyTarget) {
        target.view.isClickable = false
        target.view.isFocusable = false
        targets.add(target)
    }

    fun clearAll() {
        cancelAllSessions()
        targets.clear()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

    override fun onTouchEvent(event: MotionEvent): Boolean {
        getLocationOnScreen(gridLoc)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                val id = event.getPointerId(idx)
                val x = event.getX(idx)
                val y = event.getY(idx)
                handlePointerDown(id, x, y, gridLoc[0] + x)
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val id = event.getPointerId(i)
                    val x = event.getX(i)
                    val y = event.getY(i)
                    handlePointerMove(id, x, y, gridLoc[0] + x)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val idx = event.actionIndex
                val id = event.getPointerId(idx)
                val x = event.getX(iOr(idx, event))
                val y = event.getY(idx)
                handlePointerUp(id, x, y)
            }
            MotionEvent.ACTION_CANCEL -> {
                cancelAllSessions()
            }
        }
        return true
    }

    private fun iOr(idx: Int, event: MotionEvent): Int = idx

    private fun handlePointerDown(pointerId: Int, x: Float, y: Float, rawX: Float) {
        val target = findBestTarget(x, y) ?: return
        val h = host ?: return

        if (target.kind != KeyKind.SHIFT) {
            sessions.values.toList().forEach { prev ->
                if (prev.target.kind == KeyKind.SHIFT) {
                    prev.typedWhileShiftHeld = true
                } else if (!prev.committed && !prev.altOpened && !prev.longTriggered &&
                    (prev.target.kind == KeyKind.LETTER || prev.target.kind == KeyKind.SYMBOL || prev.target.kind == KeyKind.SIMPLE)
                ) {
                    clearTimers(prev)
                    prev.committed = true
                    prev.target.view.isPressed = false
                    KeyAnimator.onKeyUp(prev.target.view, h.animationStyle())
                    prev.target.onTap?.invoke()
                }
            }
        }

        val session = PointerSession(
            pointerId = pointerId,
            target = target,
            downX = x,
            downY = y,
            lastX = x,
            lastRawX = rawX
        )
        sessions[pointerId] = session
        target.view.isPressed = true
        KeyAnimator.onKeyDown(target.view, h.animationStyle())
        h.performKeyFeedback(false)

        when (target.kind) {
            KeyKind.LETTER, KeyKind.SYMBOL -> {
                if (h.isKeyPreviewEnabled()) {
                    val lbl = target.previewLabel?.invoke().orEmpty()
                    if (lbl.isNotEmpty()) {
                        h.popupController().showPreview(target.view, lbl, h.currentPalette())
                    }
                }
                val hasAlts = target.altsProvider?.invoke()?.isNotEmpty() == true
                if (hasAlts) {
                    val openAlt = Runnable {
                        val alts = target.altsProvider?.invoke().orEmpty()
                        if (!session.committed && sessions.containsKey(pointerId) && alts.isNotEmpty()) {
                            session.altOpened = true
                            h.performKeyFeedback(true)
                            h.popupController().showAlternatives(target.view, alts, h.currentPalette(), session.lastRawX)
                        }
                    }
                    session.timerA = openAlt
                    handler.postDelayed(openAlt, h.longPressDelayMs())
                }
            }
            KeyKind.SHIFT -> target.onShiftDown?.invoke()
            KeyKind.BACKSPACE -> {
                val repeatTask = object : Runnable {
                    override fun run() {
                        if (!sessions.containsKey(pointerId) || session.bsSwipeDeleting) return
                        target.onBackspaceRepeat?.invoke()
                        session.bsRepeatCount++
                        val delay = max(26L, 110L - session.bsRepeatCount * 6L)
                        handler.postDelayed(this, delay)
                    }
                }
                val startRepeat = Runnable {
                    if (sessions.containsKey(pointerId) && !session.bsSwipeDeleting) {
                        session.bsRepeated = true
                        session.bsRepeatCount = 0
                        target.onBackspaceRepeat?.invoke()
                        session.timerB = repeatTask
                        handler.postDelayed(repeatTask, 110L)
                    }
                }
                session.timerA = startRepeat
                handler.postDelayed(startRepeat, 330L)
            }
            KeyKind.SPACE -> {
                if (target.onSpaceLongPress != null) {
                    val longLang = Runnable {
                        if (sessions.containsKey(pointerId) && !session.spaceCursorGesture) {
                            session.longTriggered = true
                            h.performKeyFeedback(true)
                            target.onSpaceLongPress.invoke()
                        }
                    }
                    session.timerA = longLang
                    handler.postDelayed(longLang, 480L)
                }
            }
            KeyKind.SIMPLE -> {
                if (target.onLongPress != null) {
                    val lp = Runnable {
                        if (sessions.containsKey(pointerId) && !session.committed) {
                            session.longTriggered = true
                            h.performKeyFeedback(true)
                            target.onLongPress.invoke()
                        }
                    }
                    session.timerA = lp
                    handler.postDelayed(lp, 460L)
                }
            }
        }
    }

    private fun handlePointerMove(pointerId: Int, x: Float, y: Float, rawX: Float) {
        val session = sessions[pointerId] ?: return
        val h = host ?: return
        session.lastRawX = rawX

        when (session.target.kind) {
            KeyKind.LETTER, KeyKind.SYMBOL -> {
                if (session.altOpened) {
                    h.popupController().updateAltDrag(rawX)
                } else if (!session.committed) {
                    val movedDist = hypot((x - session.downX).toDouble(), (y - session.downY).toDouble())
                    if (movedDist > dp(16)) {
                        val hovered = findTargetStrict(x, y)
                        if (hovered != null && hovered !== session.target &&
                            (hovered.kind == KeyKind.LETTER || hovered.kind == KeyKind.SYMBOL)
                        ) {
                            clearTimers(session)
                            session.target.view.isPressed = false
                            KeyAnimator.onKeyUp(session.target.view, h.animationStyle())
                            session.target = hovered
                            hovered.view.isPressed = true
                            KeyAnimator.onKeyDown(hovered.view, h.animationStyle())
                            if (h.isKeyPreviewEnabled()) {
                                val lbl = hovered.previewLabel?.invoke().orEmpty()
                                if (lbl.isNotEmpty()) {
                                    h.popupController().showPreview(hovered.view, lbl, h.currentPalette())
                                }
                            }
                        }
                    }
                }
            }
            KeyKind.BACKSPACE -> {
                val dxFromDown = session.downX - x
                if (!session.bsSwipeDeleting && dxFromDown > dp(22)) {
                    session.bsSwipeDeleting = true
                    clearTimers(session)
                    session.lastX = x
                    session.target.onBackspaceSwipeWord?.invoke(session.bsSwipeBuffer)
                } else if (session.bsSwipeDeleting && (session.lastX - x) >= dp(26)) {
                    session.lastX = x
                    session.target.onBackspaceSwipeWord?.invoke(session.bsSwipeBuffer)
                }
            }
            KeyKind.SPACE -> {
                if (!session.spaceCursorGesture && abs(x - session.downX) > dp(12)) {
                    session.spaceCursorGesture = true
                    clearTimers(session)
                }
                if (session.spaceCursorGesture) {
                    val step = dp(15).coerceAtLeast(1)
                    while (abs(x - session.lastX) >= step) {
                        val dir = if (x > session.lastX) 1 else -1
                        session.target.onSpaceCursorStep?.invoke(dir)
                        session.lastX += dir * step
                    }
                }
            }
            else -> {}
        }
    }

    private fun handlePointerUp(pointerId: Int, x: Float, y: Float) {
        val session = sessions.remove(pointerId) ?: return
        val h = host
        clearTimers(session)
        session.target.view.isPressed = false
        if (h != null) KeyAnimator.onKeyUp(session.target.view, h.animationStyle())

        when (session.target.kind) {
            KeyKind.LETTER, KeyKind.SYMBOL -> {
                if (session.altOpened) {
                    val picked = h?.popupController()?.commitSelectedAlternative()
                    if (!picked.isNullOrEmpty()) session.target.onAltPicked?.invoke(picked)
                } else {
                    h?.popupController()?.hidePreview()
                    if (!session.committed) {
                        session.committed = true
                        session.target.onTap?.invoke()
                    }
                }
            }
            KeyKind.SHIFT -> session.target.onShiftUp?.invoke(session.typedWhileShiftHeld)
            KeyKind.BACKSPACE -> {
                if (session.bsSwipeDeleting) {
                    val deleted = session.bsSwipeBuffer.toString()
                    if (deleted.isNotEmpty()) session.target.onBackspaceSwipeEnd?.invoke(deleted)
                } else if (!session.bsRepeated) {
                    session.target.onBackspaceTap?.invoke()
                }
            }
            KeyKind.SPACE -> {
                if (!session.spaceCursorGesture && !session.longTriggered) session.target.onTap?.invoke()
            }
            KeyKind.SIMPLE -> {
                if (!session.committed && !session.longTriggered) {
                    session.committed = true
                    session.target.onTap?.invoke()
                }
            }
        }

        if (sessions.isEmpty()) h?.popupController()?.hidePreview()
    }

    private fun cancelAllSessions() {
        val style = host?.animationStyle() ?: KeyAnimator.STYLE_OFF
        sessions.values.forEach { s ->
            clearTimers(s)
            s.target.view.isPressed = false
            KeyAnimator.onKeyUp(s.target.view, style)
        }
        sessions.clear()
        host?.popupController()?.dismissAll()
    }

    private fun clearTimers(s: PointerSession) {
        s.timerA?.let { handler.removeCallbacks(it) }
        s.timerB?.let { handler.removeCallbacks(it) }
        s.timerA = null
        s.timerB = null
    }

    private fun targetRectInGrid(target: KeyTarget): Rect {
        target.view.getLocationOnScreen(viewLoc)
        val left = viewLoc[0] - gridLoc[0]
        val top = viewLoc[1] - gridLoc[1]
        tmpRect.set(left, top, left + target.view.width, top + target.view.height)
        return tmpRect
    }

    private fun findTargetStrict(x: Float, y: Float): KeyTarget? {
        val ix = x.toInt()
        val iy = y.toInt()
        for (t in targets) {
            if (t.view.visibility != VISIBLE || t.view.width <= 0) continue
            val r = targetRectInGrid(t)
            if (r.contains(ix, iy)) return t
        }
        return null
    }

    private fun findBestTarget(x: Float, y: Float): KeyTarget? {
        findTargetStrict(x, y)?.let { return it }
        var best: KeyTarget? = null
        var bestDist = dp(32).toDouble()
        for (t in targets) {
            if (t.view.visibility != VISIBLE || t.view.width <= 0) continue
            val r = targetRectInGrid(t)
            val cx = x.coerceIn(r.left.toFloat(), r.right.toFloat())
            val cy = y.coerceIn(r.top.toFloat(), r.bottom.toFloat())
            val dist = hypot((x - cx).toDouble(), (y - cy).toDouble())
            if (dist < bestDist) {
                bestDist = dist
                best = t
            }
        }
        return best
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
}
