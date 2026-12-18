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

    private val fbCamera = RtmpCamera1(preview, dummyChecker)
    private val ytCamera = RtmpCamera1(preview, dummyChecker)
    private val ttCamera = RtmpCamera1(preview, dummyChecker)

    fun start(urls: List<String>) {
        // urls[0]=YouTube, urls[1]=Facebook, urls[2]=TikTok
        urls.forEachIndexed { index, url ->
            if (url.isEmpty()) return@forEachIndexed
            val cam = when(index) {
                0 -> ytCamera
                1 -> fbCamera
                else -> ttCamera
            }
            try {
                cam.prepareVideo(1280, 720, 30)
                cam.prepareAudio()
                cam.startStream(url)
            } catch(e: Exception) {}
        }
    }

    fun stop() {
        try { fbCamera.stopStream() } catch(e: Exception) {}
        try { ytCamera.stopStream() } catch(e: Exception) {}
        try { ttCamera.stopStream() } catch(e: Exception) {}
    }
}
