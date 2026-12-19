package com.jsomi.jstv

import com.pedro.common.ConnectChecker
import com.pedro.library.rtmp.RtmpCamera2
import com.pedro.library.view.OpenGlView
import android.util.Log

class MultiStreamer(
    private val view: OpenGlView
) : ConnectChecker {

    private var camera: RtmpCamera2? = null
    private var urls: List<String> = emptyList()

    fun start(urls: List<String>) {
        this.urls = urls.filter { it.isNotBlank() }
        if (this.urls.isEmpty()) return
        if (camera == null) {
            camera = RtmpCamera2(view, this)
        }
        val cam = camera ?: return
        if (cam.isStreaming) return
        // 1. Direct - first URL
        cam.startStream(this.urls[0])
        // 2. Copies - rest of destinations
        for (i in 1 until this.urls.size) {
            try {
                cam.streamClient.addConnection(this.urls[i])
            } catch (e: Exception) {
                Log.e("JSTV", "addConnection failed: ${e.message}")
            }
        }
    }

    fun stop() {
        try { camera?.stopStream() } catch (e: Exception) {}
        camera = null
        urls = emptyList()
    }

    override fun onConnectionStartedRtmp(rtmpUrl: String) {}
    override fun onConnectionSuccessRtmp() {}
    override fun onConnectionFailedRtmp(reason: String) {}
    override fun onNewBitrateRtmp(bitrate: Long) {}
    override fun onDisconnectRtmp() {}
    override fun onAuthErrorRtmp() {}
    override fun onAuthSuccessRtmp() {}
}
