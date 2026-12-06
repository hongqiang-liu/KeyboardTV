package com.keyboardtv.ime.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.View.MeasureSpec
import com.keyboardtv.ime.R
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Dark TV keyboard matching the reference layout:
 * numbers on the left, 7-column letters in the middle, functions on the right,
 * and a QR panel at the far left.
 */
class KeyboardSurface @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class Direction { LEFT, RIGHT, UP, DOWN }

    interface Listener {
        fun onKey(key: TvKey)
    }

    var listener: Listener? = null

    private var mode = KeyboardMode.LETTERS
    private var shift = false
    private var actionLabel = ""
    private var keys: List<TvKey> = emptyList()
    private var focusedId: String? = "letter_k"
    private var initialFocusId: String? = null

    private var keySize = 0f
    private var gap = 0f
    private var blockGap = 0f
    private var qrWidth = 0f
    private var keyboardHeight = 0f

    private val density = resources.displayMetrics.density
    private fun dp(value: Float): Float = value * density

    private val keyBg = context.getColor(R.color.tv_key_bg)
    private val keyText = context.getColor(R.color.tv_key_text)
    private val keyMuted = context.getColor(R.color.tv_key_muted)
    private val focusColor = context.getColor(R.color.tv_key_focus)
    private val qrIconBg = context.getColor(R.color.tv_qr_icon_bg)

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val qrDrawable = context.getDrawable(R.drawable.ic_qr_key)

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        rebuild()
    }

    fun setMode(mode: KeyboardMode) {
        if (this.mode == mode) return
        this.mode = mode
        rebuild()
    }

    fun setShift(shift: Boolean) {
        if (this.shift == shift) return
        this.shift = shift
        rebuild()
    }

    fun setActionLabel(label: String) {
        if (actionLabel == label) return
        actionLabel = label
        rebuild()
    }

    fun focusInitial(id: String) {
        initialFocusId = id
        if (keys.any { it.id == id }) {
            focusedId = id
            invalidate()
        }
    }

    fun focusedKey(): TvKey? = keys.firstOrNull { it.id == focusedId }

    fun commitFocused(): Boolean {
        val key = focusedKey() ?: return false
        listener?.onKey(key)
        return true
    }

    fun moveFocus(direction: Direction): Boolean {
        val current = focusedKey() ?: return false
        var best: TvKey? = null
        var bestScore = Float.MAX_VALUE
        val horizontal = direction == Direction.LEFT || direction == Direction.RIGHT

        keys.forEach { candidate ->
            if (candidate === current) return@forEach

            val dx = candidate.rect.centerX() - current.rect.centerX()
            val dy = candidate.rect.centerY() - current.rect.centerY()

            val primary = when (direction) {
                Direction.LEFT -> if (dx < -1f) -dx else return@forEach
                Direction.RIGHT -> if (dx > 1f) dx else return@forEach
                Direction.UP -> if (dy < -1f) -dy else return@forEach
                Direction.DOWN -> if (dy > 1f) dy else return@forEach
            }
            val secondary = if (horizontal) abs(dy) else abs(dx)
            val overlap = if (horizontal) {
                verticalOverlap(candidate.rect, current.rect)
            } else {
                horizontalOverlap(candidate.rect, current.rect)
            }
            val score = primary + secondary * 1.8f - min(overlap, keySize * 0.5f) * 0.4f

            if (score < bestScore) {
                bestScore = score
                best = candidate
            }
        }

        if (best != null) {
            focusedId = best!!.id
            invalidate()
            @Suppress("DEPRECATION")
            announceForAccessibility(descriptionOf(best!!))
            return true
        }
        return false
    }

    private fun rebuild() {
        val previous = focusedId
        keys = TvKeyboardLayout.build(context, mode, shift, actionLabel)
        layoutKeys(width, height)
        focusedId = when {
            previous != null && keys.any { it.id == previous } -> previous
            initialFocusId != null && keys.any { it.id == initialFocusId } -> initialFocusId
            keys.any { it.id == "letter_k" } -> "letter_k"
            else -> keys.firstOrNull()?.id
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val measuredWidth = MeasureSpec.getSize(widthMeasureSpec)
        computeMetrics(measuredWidth - paddingLeft - paddingRight)
        val desiredHeight = (keyboardHeight + dp(8f) * 2f).toInt()
        setMeasuredDimension(
            measuredWidth,
            resolveSize(desiredHeight, heightMeasureSpec)
        )
        layoutKeys(measuredWidth, desiredHeight)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != oldw || h != oldh) {
            computeMetrics(w - paddingLeft - paddingRight)
            layoutKeys(w, h)
        }
    }

    private fun computeMetrics(availableWidth: Int) {
        // Width in key units:
        // side padding *2, QR panel, 3 block gaps, numpad, letters, functions.
        val widthUnits = 1.0f + 3.0f + 0.8f * 3f + 3.0f + 0.12f * 2f +
            7.0f + 0.12f * 6f + 2.0f + 0.12f
        keySize = (availableWidth / widthUnits).coerceIn(dp(36f), dp(80f))
        gap = keySize * 0.12f
        blockGap = keySize * 0.8f
        qrWidth = keySize * 3.0f
        keyboardHeight = 4f * keySize + 3f * gap
    }

    private fun layoutKeys(viewWidth: Int, viewHeight: Int) {
        if (keySize <= 0f || keys.isEmpty()) return

        val contentWidth = qrWidth + blockGap +
            (3f * keySize + 2f * gap) + blockGap +
            (7f * keySize + 6f * gap) + blockGap +
            (2f * keySize + gap)
        val left = paddingLeft + (viewWidth - paddingLeft - paddingRight - contentWidth) / 2f
        val top = paddingTop + (viewHeight - paddingTop - paddingBottom - keyboardHeight) / 2f

        keys.firstOrNull { it.block == KeyBlock.QR }?.rect?.set(
            left, top, left + qrWidth, top + keyboardHeight
        )

        var x = left + qrWidth + blockGap
        layoutBlock(KeyBlock.NUMBER, x, top)
        x += 3f * keySize + 2f * gap + blockGap
        layoutBlock(KeyBlock.LETTER, x, top)
        x += 7f * keySize + 6f * gap + blockGap
        layoutBlock(KeyBlock.FUNCTION, x, top)
    }

    private fun layoutBlock(block: KeyBlock, x0: Float, y0: Float) {
        keys.forEach { key ->
            if (key.block != block) return@forEach
            val x = x0 + key.col * (keySize + gap)
            val y = y0 + key.row * (keySize + gap)
            val w = key.colSpan * keySize + (key.colSpan - 1) * gap
            val h = key.rowSpan * keySize + (key.rowSpan - 1) * gap
            key.rect.set(x, y, x + w, y + h)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val radius = keySize * 0.14f
        keys.forEach { key ->
            if (key.block == KeyBlock.QR) {
                drawQrPanel(canvas, key, radius)
            } else {
                drawKey(canvas, key, radius)
            }
        }
    }

    private fun drawKey(canvas: Canvas, key: TvKey, radius: Float) {
        val focused = key.id == focusedId
        val active = focused || (key.action == KeyAction.SHIFT && shift)

        fillPaint.style = Paint.Style.FILL
        fillPaint.color = if (active) focusColor else keyBg
        canvas.drawRoundRect(key.rect, radius, radius, fillPaint)

        val color = if (active) Color.WHITE else keyText
        textPaint.color = color
        iconPaint.color = color
        iconPaint.strokeWidth = dp(1.6f)

        when (key.action) {
            KeyAction.SHIFT -> drawShift(canvas, key.rect, active)
            KeyAction.HIDE -> drawHideIcon(canvas, key.rect)
            KeyAction.BACKSPACE -> drawBackspaceIcon(canvas, key.rect)
            KeyAction.LEFT, KeyAction.RIGHT -> drawLabel(canvas, key.displayLabel, key.rect, 0.42f)
            KeyAction.SPACE -> drawLabel(canvas, key.displayLabel, key.rect, 0.24f)
            KeyAction.ACTION -> drawLabel(canvas, key.displayLabel, key.rect, 0.26f)
            else -> drawLabel(canvas, key.displayLabel, key.rect, textFraction(key.displayLabel))
        }
    }

    private fun drawLabel(canvas: Canvas, text: String, rect: RectF, fraction: Float) {
        textPaint.textSize = keySize * fraction
        val metrics = textPaint.fontMetrics
        val baseline = rect.centerY() - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(text, rect.centerX(), baseline, textPaint)
    }

    private fun textFraction(label: String): Float = when (label.length) {
        0, 1 -> 0.36f
        2 -> 0.26f
        3 -> 0.21f
        4 -> 0.18f
        else -> 0.15f
    }

    private fun drawShift(canvas: Canvas, rect: RectF, active: Boolean) {
        textPaint.color = if (active) Color.WHITE else keyText
        textPaint.textSize = keySize * 0.34f
        canvas.drawText("⇧", rect.centerX(), rect.centerY() - keySize * 0.06f, textPaint)
        textPaint.color = if (active) Color.WHITE else keyMuted
        textPaint.textSize = keySize * 0.18f
        canvas.drawText(if (shift) "A" else "a", rect.centerX(), rect.centerY() + keySize * 0.30f, textPaint)
    }

    private fun drawHideIcon(canvas: Canvas, rect: RectF) {
        val width = keySize * 0.52f
        val height = keySize * 0.30f
        val left = rect.centerX() - width / 2f
        val top = rect.centerY() - height / 2f - keySize * 0.05f
        canvas.drawRoundRect(
            RectF(left, top, left + width, top + height),
            dp(2.5f), dp(2.5f), iconPaint
        )

        fillPaint.style = Paint.Style.FILL
        fillPaint.color = iconPaint.color
        for (index in 0..2) {
            canvas.drawCircle(
                left + width * (0.26f + 0.24f * index),
                top + height / 2f,
                dp(0.9f),
                fillPaint
            )
        }

        path.reset()
        val cx = rect.centerX()
        val y = top + height + dp(5f)
        path.moveTo(cx - dp(4f), y)
        path.lineTo(cx, y + dp(4f))
        path.lineTo(cx + dp(4f), y)
        canvas.drawPath(path, iconPaint)
        fillPaint.style = Paint.Style.FILL
    }

    private fun drawBackspaceIcon(canvas: Canvas, rect: RectF) {
        val width = keySize * 0.50f
        val height = keySize * 0.36f
        val left = rect.centerX() - width / 2f
        val top = rect.centerY() - height / 2f
        val right = left + width

        path.reset()
        path.moveTo(right, top)
        path.lineTo(left + width * 0.20f, top)
        path.lineTo(left, rect.centerY())
        path.lineTo(left + width * 0.20f, top + height)
        path.lineTo(right, top + height)
        path.close()
        canvas.drawPath(path, iconPaint)

        val x0 = left + width * 0.40f
        val x1 = left + width * 0.72f
        val y0 = rect.centerY() - height * 0.20f
        val y1 = rect.centerY() + height * 0.20f
        canvas.drawLine(x0, y0, x1, y1, iconPaint)
        canvas.drawLine(x1, y0, x0, y1, iconPaint)
    }

    private fun drawQrPanel(canvas: Canvas, key: TvKey, radius: Float) {
        val focused = key.id == focusedId
        if (focused) {
            fillPaint.style = Paint.Style.STROKE
            fillPaint.strokeWidth = dp(2f)
            fillPaint.color = focusColor
            canvas.drawRoundRect(key.rect, radius, radius, fillPaint)
        }

        val iconSize = keySize * 1.30f
        val cx = key.rect.centerX()
        val top = key.rect.centerY() - iconSize * 0.90f
        val iconRect = RectF(
            cx - iconSize / 2f,
            top,
            cx + iconSize / 2f,
            top + iconSize
        )

        fillPaint.style = Paint.Style.FILL
        fillPaint.color = qrIconBg
        canvas.drawRoundRect(iconRect, keySize * 0.12f, keySize * 0.12f, fillPaint)
        qrDrawable?.let { drawable ->
            drawable.setBounds(
                iconRect.left.toInt(),
                iconRect.top.toInt(),
                iconRect.right.toInt(),
                iconRect.bottom.toInt()
            )
            drawable.draw(canvas)
        }

        textPaint.color = if (focused) Color.WHITE else keyMuted
        textPaint.textSize = keySize * 0.20f
        val line1 = context.getString(R.string.key_qr_line1)
        val line2 = context.getString(R.string.key_qr_line2)
        canvas.drawText(line1, cx, iconRect.bottom + keySize * 0.42f, textPaint)
        canvas.drawText(line2, cx, iconRect.bottom + keySize * 0.68f, textPaint)
    }

    private fun descriptionOf(key: TvKey): String = when (key.action) {
        KeyAction.HIDE -> context.getString(R.string.key_hide)
        KeyAction.BACKSPACE -> context.getString(R.string.key_backspace)
        KeyAction.QR -> context.getString(R.string.key_qr_desc)
        KeyAction.SHIFT -> context.getString(R.string.key_shift)
        KeyAction.SPACE -> context.getString(R.string.key_space)
        else -> key.displayLabel
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val key = findKey(event.x, event.y)
                if (key != null) {
                    focusedId = key.id
                    invalidate()
                    return true
                }
            }
            MotionEvent.ACTION_UP -> {
                val key = findKey(event.x, event.y)
                if (key != null && key.id == focusedId) {
                    listener?.onKey(key)
                    performClick()
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun findKey(x: Float, y: Float): TvKey? =
        keys.firstOrNull { it.rect.contains(x, y) }

    private fun verticalOverlap(a: RectF, b: RectF): Float =
        (min(a.bottom, b.bottom) - max(a.top, b.top)).coerceAtLeast(0f)

    private fun horizontalOverlap(a: RectF, b: RectF): Float =
        (min(a.right, b.right) - max(a.left, b.left)).coerceAtLeast(0f)
}
