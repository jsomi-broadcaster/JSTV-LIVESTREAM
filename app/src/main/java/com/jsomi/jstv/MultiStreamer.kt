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

    // 1 physical camera, 3 encoders - direct, no overlay, no server
    private val ytCamera = RtmpCamera1(preview, dummyChecker)
    private val fbCamera = RtmpCamera1(preview, dummyChecker)
    private val ttCamera = RtmpCamera1(preview, dummyChecker)

    fun startNamed(ytUrl: String, fbUrl: String, ttUrl: String) {
        if (ytUrl.isNotEmpty()) startOne(ytCamera, ytUrl)
        if (fbUrl.isNotEmpty()) startOne(fbCamera, fbUrl)
        if (ttUrl.isNotEmpty()) startOne(ttCamera, ttUrl)
    }

    private fun startOne(cam: RtmpCamera1, url: String) {
        try {
            cam.prepareVideo(1280, 720, 30, 2000 * 1024, 0)
            cam.prepareAudio(128 * 1024, 44100, true, false, false)
            cam.startStream(url)
        } catch (_: Exception) {}
    }

    fun stop() {
        try { ytCamera.stopStream() } catch (_: Exception) {}
        try { fbCamera.stopStream() } catch (_: Exception) {}
        try { ttCamera.stopStream() } catch (_: Exception) {}
    }
}
