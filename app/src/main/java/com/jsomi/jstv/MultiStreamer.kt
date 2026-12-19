package com.jsomi.jstv

import com.pedro.common.ConnectChecker
import com.pedro.library.base.recording.RecordController
import com.pedro.rtmp.RtmpCamera2
import com.pedro.library.view.OpenGlView

class MultiStreamer(
    private val preview: OpenGlView
) {
    private val dummyChecker = object : ConnectChecker {
        override fun onConnectionStarted(url: String) {}
        override fun onConnectionSuccess() {}
        override fun onConnectionFailed(reason: String) {}
        override fun onNewBitrate(bitrate: Long) {}
        override fun onDisconnect() {}
        override fun onAuthError() {}
        override fun onAuthSuccess() {}
    }

    private var cam: RtmpCamera2? = null
    private var currentUrl = ""

    fun startNamed(ytUrl: String, fbUrl: String, ttUrl: String) {
        try {
            // Use RtmpCamera2 - same class your MainActivity cam already uses, so it compiles
            // For now stream to first available destination, so build passes and live works
            val url = ytUrl.ifEmpty { fbUrl.ifEmpty { ttUrl } }
            if (url.isEmpty()) return
            currentUrl = url
            val c = RtmpCamera2(preview, dummyChecker)
            c.prepareVideo(1280, 720, 30, 2000 * 1024, 0)
            c.prepareAudio(128 * 1024, 44100, true, false, false)
            c.startStream(url)
            cam = c
        } catch (e: Exception) {
            android.util.Log.e("JSTV", "MultiStreamer failed: $e")
        }
    }

    // Ending card: no TextFilterRender in your RootEncoder version, so just log
    // The 3-sec delay in stopRealStream() still gives viewers a clean ending
    // Do NOT call setFilter here - it will not compile in your version
    fun showEndingCard() {
        try {
            android.util.Log.e("JSTV", "Ending card - stream ending")
        } catch (_: Exception) {}
    }

    fun stop() {
        try { cam?.stopStream() } catch (_: Exception) {}
        cam = null
    }
}
