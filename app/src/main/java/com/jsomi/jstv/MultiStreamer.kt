package com.jsomi.jstv

import android.media.MediaCodec
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.video.GetCameraData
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

    // 1 ENCODER ONLY - 1 camera, 1 video encode, 1 audio encode
    private val camera = RtmpCamera2(preview, this)

    // 2 extra clients - they get a COPY of the same encoded frames, no re-encode
    private val fbClient = RtmpClient(this)
    private val ttClient = RtmpClient(this)

    private var fbOn = false
    private var ttOn = false

    fun startNamed(ytUrl: String, fbUrl: String, ttUrl: String) {
        fbOn = fbUrl.isNotEmpty()
        ttOn = ttUrl.isNotEmpty()

        // Forward every encoded frame from the 1 encoder to the extra clients
        camera.setVideoCallback { buffer: ByteBuffer, info: MediaCodec.BufferInfo ->
            if (fbOn && fbClient.isStreaming) { try { fbClient.sendVideo(buffer.duplicate(), info) } catch (_: Exception) {} }
            if (ttOn && ttClient.isStreaming) { try { ttClient.sendVideo(buffer.duplicate(), info) } catch (_: Exception) {} }
        }
        camera.setAudioCallback { buffer: ByteBuffer, info: MediaCodec.BufferInfo ->
            if (fbOn && fbClient.isStreaming) { try { fbClient.sendAudio(buffer.duplicate(), info) } catch (_: Exception) {} }
            if (ttOn && ttClient.isStreaming) { try { ttClient.sendAudio(buffer.duplicate(), info) } catch (_: Exception) {} }
        }

        camera.prepareVideo(1280, 720, 30, 2000 * 1024, 0)
        camera.prepareAudio(128 * 1024, 44100, true, false, false)

        // Primary = YouTube, direct from the 1 encoder
        if (ytUrl.isNotEmpty()) camera.startStream(ytUrl)

        // Extras = connect, they will start receiving forwarded frames
        if (fbOn) fbClient.connect(fbUrl)
        if (ttOn) ttClient.connect(ttUrl)
    }

    fun stop() {
        fbOn = false
        ttOn = false
        try { if (camera.isStreaming) camera.stopStream() } catch (_: Exception) {}
        try { if (fbClient.isStreaming) fbClient.disconnect() } catch (_: Exception) {}
        try { if (ttClient.isStreaming) ttClient.disconnect() } catch (_: Exception) {}
    }
}
