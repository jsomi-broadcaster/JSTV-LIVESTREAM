package com.jsomi.jstv

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import com.pedro.encoder.input.gl.render.filters.AndroidViewFilterRender

/**
 * JSTV Overlay Filter - Draws JSTV setup INTO the RTMP video
 * Uses Pedro's AndroidViewFilterRender - it renders a real Android View
 * with TextViews on top of the camera, inside the stream.
 * Facebook / YouTube will see Logo + Title + Heading + Scroll together with video.
 * This file is separate so MainActivity.kt does NOT break build.
 */
class JstvOverlayFilter(context: Context) {

    // The View that will be drawn into the stream
    private val container = FrameLayout(context)

    private val logoView = TextView(context).apply {
        text = "JSTV"
        textSize = 28f
        setTextColor(Color.rgb(255, 215, 0))
        setBackgroundColor(Color.argb(200, 255, 215, 0))
        setTextColor(Color.BLACK)
        setPadding(18, 12, 18, 12)
        gravity = Gravity.CENTER
    }

    private val titleView = TextView(context).apply {
        text = "Mtume Kevin Liyayi\nJehovah Shammah TV"
        textSize = 22f
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.argb(180, 0, 0, 0))
        setPadding(18, 12, 18, 12)
    }

    private val headingView = TextView(context).apply {
        text = "SUNDAY SERVICE LIVE"
        textSize = 26f
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.argb(180, 0, 0, 0))
        setPadding(18, 12, 18, 12)
        gravity = Gravity.CENTER
    }

    private val scrollView = TextView(context).apply {
        text = "Jehovah Shammah - The Lord is There - Ezekiel 48:35 - Welcome to JSTV Live"
        textSize = 18f
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.argb(180, 0, 0, 0))
        setPadding(14, 10, 14, 10)
    }

    // This is the Pedro filter that goes into the stream
    val filter = AndroidViewFilterRender()

    init {
        // Layout - same positions as your phone screen
        container.addView(logoView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.START
            setMargins(24, 24, 0, 0)
        })
        container.addView(headingView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            setMargins(0, 24, 0, 0)
        })
        container.addView(titleView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            setMargins(24, 0, 0, 220)
        })
        container.addView(scrollView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM
            setMargins(0, 0, 0, 120)
        })
        // Measure it so Pedro can draw it - 1280x720
        container.measure(
            View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY)
        )
        container.layout(0, 0, 1280, 720)
        hideAll()
    }

    fun setView(view: View) {
        try { filter.setView(view) } catch (e: Exception) {}
    }

    fun getView(): View = container

    fun hideAll() {
        logoView.visibility = View.GONE
        titleView.visibility = View.GONE
        headingView.visibility = View.GONE
        scrollView.visibility = View.GONE
    }

    fun update(logo: String, title: String, sub: String, head: String, scroll: String, showLogo: Boolean, showTitle: Boolean, showHead: Boolean, showScroll: Boolean) {
        try {
            logoView.text = logo
            titleView.text = "$title\n$sub"
            headingView.text = head
            scrollView.text = scroll
            logoView.visibility = if (showLogo) View.VISIBLE else View.GONE
            titleView.visibility = if (showTitle) View.VISIBLE else View.GONE
            headingView.visibility = if (showHead) View.VISIBLE else View.GONE
            scrollView.visibility = if (showScroll) View.VISIBLE else View.GONE
            // Re-measure after text change
            container.measure(
                View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY)
            )
            container.layout(0, 0, 1280, 720)
        } catch (e: Exception) {}
    }
}
