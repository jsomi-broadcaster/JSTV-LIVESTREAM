package com.jsomi.jstv

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.pedro.encoder.input.gl.render.filters.ViewFilterRender

class JstvOverlayFilter(context: Context, title: String) {
    val filter = ViewFilterRender()
    private val view: View
    init {
        view = LayoutInflater.from(context).inflate(R.layout.view_stream_overlay, null, false)
        val tv = view.findViewById<TextView>(R.id.overlayTitle)
        val logo = view.findViewById<ImageView>(R.id.overlayLogo)
        tv.text = title
        try {
            val bmp: Bitmap? = BitmapFactory.decodeResource(context.resources, R.drawable.jstv_logo)
            if (bmp != null) logo.setImageBitmap(bmp)
        } catch (_: Exception) {}
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, 1280, 720)
        filter.setView(view)
    }
}
