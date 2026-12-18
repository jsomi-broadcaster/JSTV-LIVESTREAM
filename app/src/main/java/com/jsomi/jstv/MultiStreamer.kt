package com.jsomi.jstv

import com.pedro.common.ConnectChecker
import com.pedro.library.rtmp.RtmpCamera1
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

    // 1 CAMERA ONLY - streams to 1 restream URL, restream splits to YT + FB + TikTok
    private val camera = RtmpCamera1(preview, dummyChecker)
    private var overlayTitle: String = "JSTV LIVE"

    fun setTitle(title: String) { overlayTitle = title }

    fun start(urls: List<String>) {
        // urls[0] = single Restream.io URL (or single destination if you only tick 1)
        val url = urls.firstOrNull { it.isNotEmpty() } ?: return
        try {
            if (!camera.isOnPreview) camera.startPreview()
            camera.prepareVideo(1280, 720, 30, 2000 * 1024, 0)
            camera.prepareAudio(128 * 1024, 44100, true, false, false)
            // Overlay on THE camera that actually streams
            try { camera.getGlInterface()?.setFilter(JstvOverlayFilter(preview.context, overlayTitle).filter) } catch (_: Exception) {}
            camera.startStream(url)
        } catch (e: Exception) {}
    }

    fun stop() {
        try { camera.getGlInterface()?.setFilter(com.pedro.encoder.input.gl.render.filters.NoFilterRender()) } catch (_: Exception) {}
        try { camera.stopStream() } catch (_: Exception) {}
        try { if (camera.isOnPreview) camera.stopPreview() } catch (_: Exception) {}
    }
}
