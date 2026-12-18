package com.jsomi.jstv

import android.view.View
import com.pedro.encoder.input.gl.render.filters.AndroidViewFilterRender

/**
 * Takes your overlay View (Logo + Title + Heading + Scroll)
 * and burns it INTO the RTMP video.
 * Without this, viewers on YouTube / Facebook see plain video only.
 */
class JstvOverlayFilter(view: View) : AndroidViewFilterRender(view) {

    // Call this when title / logo / heading changes, to refresh stream
    fun updateView(newView: View) {
        try {
            setView(newView)
        } catch (_: Throwable) {}
    }
}
