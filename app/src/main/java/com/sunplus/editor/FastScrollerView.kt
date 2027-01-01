package com.sunplus.editor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.max
import kotlin.math.min

/** Lightweight proportional fast-scroller for very large channel lists. */
class FastScrollerView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {
    private var recycler: RecyclerView? = null
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x557F8C9A
        style = Paint.Style.FILL
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF20B8C5.toInt()
        style = Paint.Style.FILL
    }
    private val thumb = RectF()
    private var dragging = false
    private val density = resources.displayMetrics.density
    private val minThumb = 42f * density

    fun attachTo(target: RecyclerView) {
        recycler = target
        target.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) = refresh()
        })
        refresh()
    }

    fun refresh() = postInvalidateOnAnimation()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val rv = recycler ?: return
        val lm = rv.layoutManager as? LinearLayoutManager ?: return
        val count = rv.adapter?.itemCount ?: 0
        if (count <= 1 || height <= 0) return
        val first = lm.findFirstVisibleItemPosition().coerceAtLeast(0)
        val visible = max(1, lm.childCount)
        val thumbHeight = min(height.toFloat(), max(minThumb, height.toFloat() * visible / count.toFloat()))
        val maxTop = max(0f, height - thumbHeight)
        val top = maxTop * first / max(1, count - visible).toFloat()
        val centerX = width / 2f
        val trackW = 3f * density
        val thumbW = if (dragging) 7f * density else 5f * density
        canvas.drawRoundRect(centerX - trackW / 2, 8f * density, centerX + trackW / 2, height - 8f * density, trackW, trackW, trackPaint)
        thumb.set(centerX - thumbW / 2, top, centerX + thumbW / 2, top + thumbHeight)
        canvas.drawRoundRect(thumb, thumbW, thumbW, thumbPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val rv = recycler ?: return false
        val count = rv.adapter?.itemCount ?: 0
        if (count <= 1) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                dragging = true
                val usableTop = 8f * density
                val usableHeight = (height - 16f * density).coerceAtLeast(1f)
                val fraction = ((event.y - usableTop) / usableHeight).coerceIn(0f, 1f)
                val target = (fraction * (count - 1)).toInt().coerceIn(0, count - 1)
                // A direct jump avoids queuing hundreds of intermediate smooth-scroll frames.
                (rv.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(target, 0)
                parent?.requestDisallowInterceptTouchEvent(true)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                invalidate()
                performClick()
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
