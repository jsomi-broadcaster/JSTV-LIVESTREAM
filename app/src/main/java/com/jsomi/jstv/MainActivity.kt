package com.jsomi.jstv

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.video.CameraHelper
import com.pedro.library.rtmp.RtmpCamera2
import com.pedro.library.view.OpenGlView

class MainActivity : ComponentActivity(), ConnectChecker {

    private lateinit var webView: WebView
    private lateinit var openGlView: OpenGlView
    private var rtmpCamera: RtmpCamera2? = null
    private var isLive = false
    private var currentFacing = CameraHelper.Facing.BACK

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms.values.all { it }) {
            openGlView.post { startCameraPreview() }
        } else {
            Toast.makeText(this, "Camera & Mic permissions are required", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_FULLSCREEN,
            WindowManager.LayoutParams.FLAG_FULLSCREEN
        )

        val root = FrameLayout(this)

        openGlView = OpenGlView(this)
        openGlView.keepScreenOn = true
        root.addView(
            openGlView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        webView = WebView(this)
        webView.setBackgroundColor(Color.TRANSPARENT)
        webView.keepScreenOn = true
        root.addView(
            webView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        setContentView(root)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
        }
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = WebChromeClient()
        webView.addJavascriptInterface(JsBridge(), "Android")

        rtmpCamera = RtmpCamera2(openGlView, this)

        val perms = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (perms.any { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }) {
            permissionLauncher.launch(perms)
        } else {
            // Wait until OpenGlView is laid out and its internal EGL surface is ready
            openGlView.post { startCameraPreview() }
        }

        val html = """ ... YOUR EXACT HTML STRING HERE ... """.trimIndent()

        // FIX: Provide a valid base URL so localStorage does not throw SecurityError
        webView.loadDataWithBaseURL("https://jstv.local", html, "text/html", "UTF-8", null)
    }

    private fun hasPermissions(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    private fun startCameraPreview() {
        try {
            if (!hasPermissions()) return
            val cam = rtmpCamera ?: return
            if (!cam.isOnPreview) {
                cam.startPreview(currentFacing, 1280, 720)
            }
        } catch (e: Exception) {
            openGlView.postDelayed({ startCameraPreview() }, 500)
        }
    }

    override fun onResume() {
        super.onResume()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        openGlView.post { startCameraPreview() }
    }

    override fun onPause() {
        super.onPause()
        if (!isLive && rtmpCamera?.isOnPreview == true) {
            rtmpCamera?.stopPreview()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            if (isLive) rtmpCamera?.stopStream()
            if (rtmpCamera?.isOnPreview == true) rtmpCamera?.stopPreview()
        } catch (_: Exception) {}
    }

    inner class JsBridge {
        @JavascriptInterface
        fun startLive(ytKey: String, fbKey: String, restreamKey: String) {
            runOnUiThread { startRealStream(ytKey, fbKey, restreamKey) }
        }

        @JavascriptInterface
        fun stopLive() {
            runOnUiThread { stopRealStream() }
        }

        @JavascriptInterface
        fun flipCamera() {
            runOnUiThread {
                try {
                    currentFacing = if (currentFacing == CameraHelper.Facing.BACK)
                        CameraHelper.Facing.FRONT else CameraHelper.Facing.BACK
                    rtmpCamera?.switchCamera()
                } catch (_: Exception) {}
            }
        }

        @JavascriptInterface
        fun restartPreview() {
            runOnUiThread { startCameraPreview() }
        }
    }

    private fun startRealStream(ytKey: String, fbKey: String, restreamKey: String) {
        if (isLive) return
        val cam = rtmpCamera ?: return

        val url = when {
            restreamKey.isNotBlank() -> "rtmp://live.restream.io/live/${restreamKey.trim()}"
            ytKey.isNotBlank() -> "rtmp://a.rtmp.youtube.com/live2/${ytKey.trim()}"
            fbKey.isNotBlank() -> "rtmps://live-api-s.facebook.com:443/rtmp/${fbKey.trim()}"
            else -> {
                Toast.makeText(this, "Paste a Stream Key first", Toast.LENGTH_LONG).show()
                return
            }
        }

        if (!cam.isOnPreview) startCameraPreview()

        val isLand = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val rot = if (isLand) 0 else 90

        if (cam.prepareAudio() && cam.prepareVideo(1280, 720, 30, 2500 * 1024, 2, rot)) {
            cam.startStream(url)
            isLive = true
            Toast.makeText(this, "CONNECTING REAL RTMP...", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Error preparing encoders", Toast.LENGTH_LONG).show()
        }
    }

    private fun stopRealStream() {
        try {
            if (isLive) rtmpCamera?.stopStream()
        } catch (_: Exception) {}
        isLive = false
        openGlView.postDelayed({ startCameraPreview() }, 300)
    }

    override fun onConnectionStarted(url: String) {}

    override fun onConnectionSuccess() {
        runOnUiThread { Toast.makeText(this, "✅ REAL LIVE - ON AIR", Toast.LENGTH_LONG).show() }
    }

    override fun onConnectionFailed(reason: String) {
        runOnUiThread {
            isLive = false
            Toast.makeText(this, "❌ FAILED: $reason", Toast.LENGTH_LONG).show()
            webView.evaluateJavascript(
                "document.getElementById('liveBadge').style.display='none'; document.getElementById('mainBtn').innerText='Ready';",
                null
            )
        }
    }

    override fun onNewBitrate(bitrate: Long) {}

    override fun onDisconnect() {
        runOnUiThread { isLive = false }
    }

    override fun onAuthError() {
        runOnUiThread {
            isLive = false
            Toast.makeText(this, "❌ AUTH ERROR - Wrong Stream Key", Toast.LENGTH_LONG).show()
        }
    }

    override fun onAuthSuccess() {}
}
