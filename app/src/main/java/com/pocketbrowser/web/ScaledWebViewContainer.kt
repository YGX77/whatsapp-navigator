package com.pocketbrowser.web

import android.content.Context
import android.widget.FrameLayout
import kotlin.math.roundToInt

/**
 * Hosts one WebView and, when [cssWidth] is set, lays it out at that many CSS pixels wide
 * and scales it down to fit. The page sees a wider window (e.g. WhatsApp Web's 580 px
 * minimum) without any script injected into it. Touch input is mapped through the
 * child's transform by the standard ViewGroup dispatch.
 */
class ScaledWebViewContainer(context: Context) : FrameLayout(context) {

    /** Target layout width in CSS px; 0 = no scaling. */
    var cssWidth: Int = 0
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }

    var currentScale: Float = 1f
        private set

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val density = resources.displayMetrics.density
        val widthDp = w / density
        currentScale = if (cssWidth <= 0 || widthDp >= cssWidth || w == 0) 1f else widthDp / cssWidth
        val cw = (w / currentScale).roundToInt()
        val ch = (h / currentScale).roundToInt()
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            child.measure(
                MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(ch, MeasureSpec.EXACTLY),
            )
            child.pivotX = 0f
            child.pivotY = 0f
            child.scaleX = currentScale
            child.scaleY = currentScale
        }
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            child.layout(0, 0, child.measuredWidth, child.measuredHeight)
        }
    }
}
