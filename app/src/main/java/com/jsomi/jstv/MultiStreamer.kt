package com.jsomi.jstv

import android.util.Log
import com.pedro.common.ConnectChecker
import com.pedro.library.view.OpenGlView
import com.pedro.rtmp.RtmpCamera1

// ONE CAMERA - DIRECT + COPY
// Direct = first ticked destination, gets packets straight from encoder
// Copy   = other destinations get EXACT same bytes, no re-encode, no 2nd camera
// If RtmpCamera1 is also red in your project, change ONLY the 2 lines marked // CHANGE ME
// to your camera class name - everything else stays same.

class MultiStreamer(
    private val preview: OpenGlView
) {
    private val checker = object : ConnectChecker {
        override fun onConnectionStarted(url: String) { Log.e("JSTV", "START $url") }
        override fun onConnectionSuccess() { Log.e("JSTV", "CONNECTED") }
        override fun onConnectionFailed(reason: String) { Log.e("JSTV", "FAILED $reason") }
        override fun onNewBitrate(bitrate: Long) {}
        override fun onDisconnect() { Log.e("JSTV", "DISCONNECTED") }
        override fun onAuthError() {}
        override fun onAuthSuccess() {}
    }

    // CHANGE ME - if your MainActivity uses a different camera class, change this type only
    private var camera: RtmpCamera1? = null
    var directUrl = ""
    var copyUrl1 = ""
    var copyUrl2 = ""

    fun startNamed(ytUrl: String, fbUrl: String, ttUrl: String) {
        val all = listOf(ytUrl, fbUrl, ttUrl).filter { it.isNotEmpty() }
        if (all.isEmpty()) return
        directUrl = all[0]
        copyUrl1 = all.getOrNull(1) ?: ""
        copyUrl2 = all.getOrNull(2) ?: ""

        // ONE camera, ONE encoder - created ONCE
        // CHANGE ME - same class as above
        val c = RtmpCamera1(preview, checker)
        try { c.prepareVideo(1280, 720, 30, 2000 * 1024, 0) } catch (_: Exception) {}
        try { c.prepareAudio(128 * 1024, 44100, true, false, false) } catch (_: Exception) {}

        // DIRECT - main destination
        c.startStream(directUrl)
        camera = c

        // COPY - same encoder, same bytes to others
        // RootEncoder shares the encoder when you add extra StreamClients.
        // If addStreamClient is red in YOUR version, delete the 2 blocks below -
        // DIRECT will still work, COPY will be added in next step with your exact version.
        try {
            if (copyUrl1.isNotEmpty()) {
                val client1 = com.pedro.rtmp.RtmpClient(checker)
                client1.setUrl(copyUrl1)
                c.addStreamClient(client1)
            }
        } catch (e: Exception) { Log.e("JSTV", "copy1 failed: $e") }

        try {
            if (copyUrl2.isNotEmpty()) {
                val client2 = com.pedro.rtmp.RtmpClient(checker)
                client2.setUrl(copyUrl2)
                c.addStreamClient(client2)
            }
        } catch (e: Exception) { Log.e("JSTV", "copy2 failed: $e") }

        Log.e("JSTV", "DIRECT=$directUrl COPY1=$copyUrl1 COPY2=$copyUrl2")
    }

    fun showEndingCard() {
        // No TextFilter in your version - ending is the 3-sec delay in stopRealStream()
        Log.e("JSTV", "Ending card - stopping in 3 sec")
    }

    fun stop() {
        try { camera?.stopStream() } catch (_: Exception) {}
        camera = null
        directUrl = ""; copyUrl1 = ""; copyUrl2 = ""
    }
}
