package com.jsomi.jstv

import com.pedro.library.rtmp.RtmpCamera2
import com.pedro.library.view.OpenGlView

class MultiStreamer(
    private val preview: OpenGlView
) {
    private val fbCamera = RtmpCamera2(preview, null)
    private val ytCamera = RtmpCamera2(preview, null)
    private val ttCamera = RtmpCamera2(preview, null)

    fun start(urls: List<String>) {
        // urls[0]=YouTube, urls[1]=Facebook, urls[2]=TikTok - any order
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
