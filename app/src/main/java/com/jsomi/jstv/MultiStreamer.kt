package com.jsomi.jstv

import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.gl.render.filters.TextFilterRender
import com.pedro.encoder.input.sources.audio.MicrophoneSource
import com.pedro.encoder.input.sources.video.Camera2Source
import com.pedro.library.generic.GenericStream
import com.pedro.library.util.streamclient.RtmpStreamClient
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

    // 1 ENCODER ONLY - GenericStream in 2.8.2
    private var stream: GenericStream? = null

    fun startNamed(ytUrl: String, fbUrl: String, ttUrl: String) {
        try {
            val s = GenericStream(preview.context, dummyChecker)
            s.setVideoSource(Camera2Source(preview.context))
            s.setAudioSource(MicrophoneSource())
            s.setVideoCodec(com.pedro.encoder.utils.CodecUtil.H264)
            s.setAudioCodec(com.pedro.encoder.utils.CodecUtil.AAC)

            // 1 camera, 1 encode, 3 clients = split to 3 destinations
            if (ytUrl.isNotEmpty()) s.addStreamClient(RtmpStreamClient(dummyChecker).apply { setUrl(ytUrl) })
            if (fbUrl.isNotEmpty()) s.addStreamClient(RtmpStreamClient(dummyChecker).apply { setUrl(fbUrl) })
            if (ttUrl.isNotEmpty()) s.addStreamClient(RtmpStreamClient(dummyChecker).apply { setUrl(ttUrl) })

            s.prepareVideo(1280, 720, 30, 2000 * 1024, 0)
            s.prepareAudio(128 * 1024, 44100, true, false, false)
            s.startStream()
            stream = s
        } catch (e: Exception) {
            android.util.Log.e("JSTV", "GenericStream failed: $e")
        }
    }

    // Show ending message ON the stream - viewers see it
    fun showEndingCard() {
        try {
            val textFilter = TextFilterRender(preview.context)
            textFilter.setText("Livestreaming has ended\nThanks for watching")
            textFilter.setTextSize(48f)
            // Center it - 50% x, 50% y
            textFilter.setTextPosition(50f, 50f)
            stream?.getGlInterface()?.setFilter(textFilter)
        } catch (e: Exception) {
            android.util.Log.e("JSTV", "showEndingCard failed: $e")
        }
    }

    fun stop() {
        try { stream?.stopStream() } catch (_: Exception) {}
        stream = null
    }
}
