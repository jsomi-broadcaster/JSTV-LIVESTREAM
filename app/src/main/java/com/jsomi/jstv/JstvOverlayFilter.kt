package com.jsomi.jstv

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.pedro.encoder.input.gl.render.filters.`object`.ImageFilterRender

class JstvOverlayFilter(context: Context, title: String) {
    val filter = ImageFilterRender()
    init {
        // 1280x720 transparent canvas
        val overlay = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(overlay)
        // Logo top-left
        try {
            val logo = BitmapFactory.decodeResource(context.resources, R.drawable.jstv_logo)
            if (logo != null) {
                val scaled = Bitmap.createScaledBitmap(logo, 110, 110, true)
                canvas.drawBitmap(scaled, 16f, 16f, null)
            }
        } catch (_: Exception) {}
        // Title next to logo
        val paint = Paint()
        paint.color = Color.WHITE
        paint.textSize = 56f
        paint.isFakeBoldText = true
        paint.setShadowLayer(8f, 0f, 0f, Color.BLACK)
        canvas.drawText(title, 150f, 90f, paint)
        filter.setImage(overlay)
    }
}
