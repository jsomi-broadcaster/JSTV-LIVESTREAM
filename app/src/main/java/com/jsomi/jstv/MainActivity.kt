package com.jsomi.jstv

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.pedro.library.rtmp.RtmpCamera2
import com.pedro.library.rtmp.utils.ConnectCheckerRtmp

class MainActivity : ComponentActivity(), ConnectCheckerRtmp {

    private lateinit var surfaceView: SurfaceView
    private lateinit var rtmpCamera: RtmpCamera2
    private lateinit var statusText: TextView
    private lateinit var youtubeKeyInput: EditText
    private lateinit var facebookKeyInput: EditText
    private lateinit var destSpinner: Spinner
    private var isLive = false
    private var currentUrl = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(android.graphics.Color.BLACK)
        }

        statusText = TextView(this).apply {
            text = "JSTV - REAL RTMP - NOT PREVIEW"
            setTextColor(android.graphics.Color.YELLOW)
            textSize = 16f
            setPadding(20, 20, 20, 10)
        }
        root.addView(statusText)

        surfaceView = SurfaceView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        root.addView(surfaceView)

        destSpinner = Spinner(this)
        val dests = arrayOf("YouTube", "Facebook")
        destSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, dests)
        root.addView(destSpinner)

        youtubeKeyInput = EditText(this).apply {
            hint = "YouTube Stream Key"
            setTextColor(android.graphics.Color.WHITE)
            setHintTextColor(android.graphics.Color.GRAY)
        }
        root.addView(youtubeKeyInput)

        facebookKeyInput = EditText(this).apply {
            hint = "Facebook Stream Key"
            setTextColor(android.graphics.Color.WHITE)
            setHintTextColor(android.graphics.Color.GRAY)
        }
        root.addView(facebookKeyInput)

        val liveBtn = Button(this).apply {
            text = "START REAL LIVE"
            setBackgroundColor(android.graphics.Color.RED)
            setTextColor(android.graphics.Color.WHITE)
            setOnClickListener { toggleLive() }
        }
        root.addView(liveBtn)

        val flipBtn = Button(this).apply {
            text = "FLIP CAMERA"
            setOnClickListener { rtmpCamera.switchCamera() }
        }
        root.addView(flipBtn)

        setContentView(root)

        val perms = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (perms.any { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }) {
            ActivityCompat.requestPermissions(this, perms, 100)
        }

        rtmpCamera = RtmpCamera2(surfaceView, this)
        surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    rtmpCamera.startPreview()
                }
            }
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
            override fun surfaceDestroyed(holder: SurfaceHolder) {
                if (isLive) rtmpCamera.stopStream()
                rtmpCamera.stopPreview()
            }
        })
    }

    private fun toggleLive() {
        if (isLive) {
            rtmpCamera.stopStream()
            isLive = false
            statusText.text = "LIVE ENDED"
            Toast.makeText(this, "LIVE ENDED", Toast.LENGTH_SHORT).show()
            return
        }
        val ytKey = youtubeKeyInput.text.toString().trim()
        val fbKey = facebookKeyInput.text.toString().trim()
        val dest = destSpinner.selectedItem.toString()

        if (dest == "YouTube") {
            if (ytKey.isEmpty()) { Toast.makeText(this, "Paste YouTube Key first", Toast.LENGTH_LONG).show(); return }
            currentUrl = "rtmp://a.rtmp.youtube.com/live2/$ytKey"
        } else {
            if (fbKey.isEmpty()) { Toast.makeText(this, "Paste Facebook Key first", Toast.LENGTH_LONG).show(); return }
            currentUrl = "rtmps://live-api-s.facebook.com:443/rtmp/$fbKey"
        }
        if (!rtmpCamera.isStreaming) rtmpCamera.startStream(currentUrl)
        isLive = true
        statusText.text = "CONNECTING TO: $dest ..."
    }

    override fun onConnectionSuccessRtmp() {
        runOnUiThread {
            statusText.text = "✅ REAL LIVE - ON AIR"
            Toast.makeText(this, "REAL LIVE! Check YouTube / Facebook now", Toast.LENGTH_LONG).show()
        }
    }
    override fun onConnectionFailedRtmp(reason: String) {
        runOnUiThread {
            isLive = false
            statusText.text = "❌ FAILED: $reason"
            Toast.makeText(this, "Failed: $reason", Toast.LENGTH_LONG).show()
        }
    }
    override fun onNewBitrateRtmp(bitrate: Long) {}
    override fun onDisconnectRtmp() {
        runOnUiThread { statusText.text = "Disconnected"; isLive = false }
    }
    override fun onAuthErrorRtmp() {
        runOnUiThread { statusText.text = "❌ AUTH ERROR - Wrong Stream Key"; isLive = false }
    }
    override fun onAuthSuccessRtmp() {}

    override fun onDestroy() {
        super.onDestroy()
        if (isLive) rtmpCamera.stopStream()
        rtmpCamera.stopPreview()
    }
}
