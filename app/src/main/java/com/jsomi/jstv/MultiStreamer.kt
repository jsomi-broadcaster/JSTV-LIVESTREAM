package com.jsomi.jstv

import android.media.MediaCodec
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.decoder.AudioDecoder
import com.pedro.encoder.input.decoder.VideoDecoder
import com.pedro.encoder.utils.CodecUtil
import com.pedro.library.rtmp.RtmpCamera2
import com.pedro.library.view.OpenGlView
import com.pedro.rtmp.rtmp.RtmpClient
import java.nio.ByteBuffer

class MultiStreamer(
    private val preview: OpenGlView
) : ConnectChecker {

    override fun onConnectionStarted(url: String) {}
    override fun onConnectionSuccess() {}
    override fun onConnectionFailed(reason: String) {}
    override fun onNewBitrate(bitrate: Long) {}
    override fun onDisconnect() {}
    override fun onAuthError() {}
    override fun onAuthSuccess() {}

    // 1 camera = 1 encoder
    private val camera = RtmpCamera2(preview, this)

    // 2 extra clients - they get COPIES of the same frames
    private val fbClient = RtmpClient(this)
    private val ttClient = RtmpClient(this)

    private var fbUrl = ""
    private var ttUrl = ""

    fun startNamed(ytUrl: String, fbUrl: String, ttUrl: String) {
        this.fbUrl = fbUrl
        this.ttUrl = ttUrl

        // Hook: every encoded frame from camera -> forward to fb + tt
        camera.setVideoCallback { buffer, info ->
            try {
                if (fbClient.isStreaming) fbClient.sendVideo(buffer, info)
            } catch (_: Exception) {}
            try {
                if (ttClient.isStreaming) ttClient.sendVideo(buffer, info)
            } catch (_: Exception) {}
        }
        camera.setAudioCallback { buffer, info ->
            try {
                if (fbClient.isStreaming) fbClient.sendAudio(buffer, info)
            } catch (_: Exception) {}
            try {
                if (ttClient.isStreaming) ttClient.sendAudio(buffer, info)
            } catch (_: Exception) {}
        }

        camera.prepareVideo(1280, 720, 30, 2000 * 1024, 0)
        camera.prepareAudio(128 * 1024, 44100, true, false, false)

        // Primary = YouTube, direct from camera
        if (ytUrl.isNotEmpty()) camera.startStream(ytUrl)

        // Extras = connect, THEN they start receiving forwarded frames
        if (fbUrl.isNotEmpty()) fbClient.connect(fbUrl)
        if (ttUrl.isNotEmpty()) ttClient.connect(ttUrl)
    }

    fun stop() {
        try { if (camera.isStreaming) camera.stopStream() } catch (_: Exception) {}
        try { if (fbClient.isStreaming) fbClient.disconnect() } catch (_: Exception) {}
        try { if (ttClient.isStreaming) ttClient.disconnect() } catch (_: Exception) {}
    }
}
