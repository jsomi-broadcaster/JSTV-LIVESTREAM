package com.jsomi.jstv

import android.content.Context
import android.view.SurfaceView
import com.pedro.library.rtmp.RtmpCamera1

class MultiStreamer(
    private val context: Context,
    private val preview: SurfaceView
) {
    // 2 cameras = 2 destinations, same preview
    private val facebookCamera = RtmpCamera1(preview, null)
    private val youtubeCamera = RtmpCamera1(preview, null)
    private var isStreaming = false

    fun start(facebookUrl: String, youtubeUrl: String) {
        if (isStreaming) return
        isStreaming = true

        // Prepare both
        facebookCamera.prepareAudio()
        facebookCamera.prepareVideo(1280, 720, 30)
        youtubeCamera.prepareAudio()
        youtubeCamera.prepareVideo(1280, 720, 30)

        // Facebook goes live
        facebookCamera.startStream(facebookUrl)
        // YouTube goes live - same time
        youtubeCamera.startStream(youtubeUrl)
    }

    fun stop() {
        if (!isStreaming) return
        isStreaming = false
        try { facebookCamera.stopStream() } catch(e: Exception) {}
        try { youtubeCamera.stopStream() } catch(e: Exception) {}
    }

    fun isStreaming(): Boolean = isStreaming
}
