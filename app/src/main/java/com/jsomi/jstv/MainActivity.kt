package com.jsomi.jstv
import android.Manifest
import android.content.ClipboardManager
import com.facebook.login.LoginManager
import com.facebook.AccessToken
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.browser.customtabs.CustomTabsIntent
import android.webkit.WebView
import android.webkit.WebResourceRequest
import android.webkit.WebViewClient
import android.webkit.PermissionRequest
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.pedro.common.ConnectChecker
import com.pedro.library.multiple.MultiStream
import com.pedro.library.multiple.MultiType
import com.pedro.encoder.input.video.CameraHelper
import com.pedro.library.view.OpenGlView
import com.pedro.encoder.input.gl.render.filters.`object`.ImageObjectFilterRender
import org.json.JSONObject
import org.json.JSONArray
import android.app.AlertDialog
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class MainActivity : ComponentActivity(), ConnectChecker {
    private lateinit var webView: WebView
    private lateinit var openGlView: OpenGlView
    private var multiStream: MultiStream? = null
   
private val ytChecker = object : ConnectChecker {
override fun onConnectionStarted(url: String) { runOnUiThread { Toast.makeText(this@MainActivity, "YT CONNECTING...", Toast.LENGTH_SHORT).show() } }
override fun onConnectionSuccess() { runOnUiThread { ytConnected = true; Toast.makeText(this@MainActivity, "YT REAL CONNECTED", Toast.LENGTH_LONG).show(); onAnyRealConnected() } }
    override fun onConnectionFailed(reason: String) { runOnUiThread { ytConnected = false; Toast.makeText(this@MainActivity, "YT REAL FAILED: $reason", Toast.LENGTH_LONG).show(); if (!isLive && !fbConnected) { pendingLive = false; safeJs("onRealFailed();") } } }
    override fun onNewBitrate(bitrate: Long) {
    safeUi {
        if (bitrate > 0 && !ytHasVideo) {
            ytHasVideo = true
            Toast.makeText(this@MainActivity, "YT VIDEO FLOWING - bitrate $bitrate", Toast.LENGTH_LONG).show()
        }
    }
}
    override fun onDisconnect() { runOnUiThread { ytConnected = false; Toast.makeText(this@MainActivity, "YT DISCONNECTED", Toast.LENGTH_LONG).show() } }
    override fun onAuthError() { runOnUiThread { pendingLive = false; Toast.makeText(this@MainActivity, "YT AUTH ERROR - Login again", Toast.LENGTH_LONG).show(); safeJs("onRealFailed();") } }
    override fun onAuthSuccess() { runOnUiThread { Toast.makeText(this@MainActivity, "YT AUTH OK - waiting for REAL CONNECTED", Toast.LENGTH_LONG).show() } }
}

private val fbChecker = object : ConnectChecker {
override fun onConnectionStarted(url: String) { runOnUiThread { Toast.makeText(this@MainActivity, "FB CONNECTING...", Toast.LENGTH_SHORT).show() } }
override fun onConnectionSuccess() { runOnUiThread { fbConnected = true; Toast.makeText(this@MainActivity, "FB REAL CONNECTED", Toast.LENGTH_LONG).show(); onAnyRealConnected() } }
    override fun onConnectionFailed(reason: String) { runOnUiThread { fbConnected = false; Toast.makeText(this@MainActivity, "FB REAL FAILED: $reason", Toast.LENGTH_LONG).show(); if (!isLive && !ytConnected) { pendingLive = false; safeJs("onRealFailed();") } } }
       override fun onNewBitrate(bitrate: Long) {
    safeUi {
        if (bitrate > 0 && !fbHasVideo) {
            fbHasVideo = true
            Toast.makeText(this@MainActivity, "FB VIDEO FLOWING - bitrate $bitrate", Toast.LENGTH_LONG).show()
        }
    }
}
    override fun onDisconnect() { runOnUiThread { fbConnected = false; Toast.makeText(this@MainActivity, "FB DISCONNECTED", Toast.LENGTH_LONG).show() } }
    override fun onAuthError() { runOnUiThread { pendingLive = false; Toast.makeText(this@MainActivity, "FB AUTH ERROR - Login again", Toast.LENGTH_LONG).show(); safeJs("onRealFailed();") } }
    override fun onAuthSuccess() { runOnUiThread { Toast.makeText(this@MainActivity, "FB AUTH OK - waiting for REAL CONNECTED", Toast.LENGTH_LONG).show() } }
}

    private var isLive = false
    private var pendingLive = false
    private var ytHasVideo = false
    private var fbHasVideo = false
    private var isStartingPreview = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private var jstvTimeoutRunnable: Runnable? = null
    private var currentFacing = CameraHelper.Facing.BACK
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var jstvUserId = ""
    private var jstvUserEmail = ""
    private var jstvUserName = ""
    private val firebaseAuth: FirebaseAuth? by lazy { try { FirebaseAuth.getInstance() } catch (e: Exception) { null } }
    private lateinit var studioWebView: WebView
    private lateinit var studioContainer: FrameLayout
    private lateinit var studioKeyInput: EditText
    private var studioPendingPlatform = ""
    private var streamLogo = "JSTV"
    private var streamTitle = "Mtume Kevin Liyayi"
    private var streamSubtitle = "Jehovah Shalom TV"
    private var streamHeading = "SUNDAY SERVICE LIVE"
    private var streamScroll = "Jehovah Shalom - The Lord is Peace - Judges 6:24 - Welcome to JSTV Live"
    private var showLogoOnStream = true
    private var showTitleOnStream = true
    private var showHeadingOnStream = true
    private var showScrollOnStream = true
    private var overlayView: LinearLayout? = null
    private var overlayLogoTv: TextView? = null
    private var overlayTitleTv: TextView? = null
    private var overlayHeadingTv: TextView? = null
    private var overlayScrollTv: TextView? = null
    private var overlayFilter: ImageObjectFilterRender? = null; private var overlayTickerOn = false
    private var isEncoderPrepared = false
    private val FACEBOOK_APP_ID = "1144892621848858"
    private val GOOGLE_CLIENT_ID = "963989598148-7d0dspfualn2dm9b47eru19lhp0s5dpt.apps.googleusercontent.com"
    private val FB_REDIRECT = "https://jsomi-broadcaster.github.io/JSTV-LIVESTREAM/login_success.html"
    private val GOOGLE_REDIRECT = "https://jsomi-broadcaster.github.io/JSTV-LIVESTREAM/login_success.html"
    private var fbPageId = ""
    private var fbPageToken = ""
    private var fbUserToken = ""
    private var ytAccessToken = ""
    private var ytChannelId = ""
    private var fbJstvUrl = ""
    private var fbLiveVideoId = ""
    private var ytJstvUrl = ""
    private var wantFb = false
    private var wantYt = false
    private var fbConnected = false
    private var ytConnected = false

    private fun safeUi(block: () -> Unit) { if (isFinishing || isDestroyed) return; runOnUiThread { if (isFinishing || isDestroyed) return@runOnUiThread; try { block() } catch (_: Exception) {} } }
    private fun safeJs(js: String) { safeUi { if (::webView.isInitialized) webView.evaluateJavascript(js, null) } }

    private fun httpGet(urlStr: String, token: String, onDone: (String) -> Unit) {
        Thread {
            try {
                val c = URL(urlStr).openConnection() as HttpURLConnection
                c.requestMethod = "GET"; c.connectTimeout = 15000; c.readTimeout = 15000
                if (token.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $token")
                val code = c.responseCode
                val body = try { if (code in 200..299) c.inputStream.bufferedReader().readText() else c.errorStream?.bufferedReader()?.readText() ?: "" } catch (e: Exception) { "" }
                c.disconnect(); runOnUiThread { onDone(body) }
            } catch (e: Exception) { runOnUiThread { Toast.makeText(this, "Network failed: ${e.message}", Toast.LENGTH_LONG).show(); if (pendingLive) { pendingLive = false; if (::webView.isInitialized) webView.evaluateJavascript("onRealFailed();", null) } } }
        }.start()
    }
    private fun httpPost(urlStr: String, bodyStr: String, token: String, isForm: Boolean, onDone: (String) -> Unit) {
        Thread {
            try {
                val c = URL(urlStr).openConnection() as HttpURLConnection
                c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 15000; c.readTimeout = 15000
                c.setRequestProperty("Content-Type", if (isForm) "application/x-www-form-urlencoded" else "application/json")
                if (token.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $token")
                c.outputStream.write(bodyStr.toByteArray()); c.outputStream.flush()
                val body = try { c.inputStream.bufferedReader().readText() } catch (e: Exception) { c.errorStream?.bufferedReader()?.readText() ?: "" }
                c.disconnect(); runOnUiThread { onDone(body) }
            } catch (e: Exception) { runOnUiThread { Toast.makeText(this, "Network failed: ${e.message}", Toast.LENGTH_LONG).show(); if (pendingLive) { pendingLive = false; if (::webView.isInitialized) webView.evaluateJavascript("onRealFailed();", null) } } }
        }.start()
    }
    private fun prefs() = getSharedPreferences("jstv_users", MODE_PRIVATE)
    private fun buildOverlayView(): LinearLayout {
        if (overlayView != null) return overlayView!!
        val layout = LinearLayout(this); layout.orientation = LinearLayout.VERTICAL; layout.setBackgroundColor(Color.TRANSPARENT)
        val logo = TextView(this); logo.text = streamLogo; logo.textSize = 28f; logo.setTypeface(null, Typeface.BOLD); logo.setTextColor(Color.YELLOW); logo.setPadding(20, 10, 20, 10)
        val title = TextView(this); title.text = streamTitle + "\n" + streamSubtitle; title.textSize = 20f; title.setTypeface(null, Typeface.BOLD); title.setTextColor(Color.WHITE); title.setBackgroundColor(Color.argb(150, 0, 0, 0)); title.setPadding(20, 10, 20, 10)
        val head = TextView(this); head.text = streamHeading; head.textSize = 22f; head.setTypeface(null, Typeface.BOLD); head.setTextColor(Color.WHITE); head.setBackgroundColor(Color.argb(150, 0, 0, 0)); head.gravity = Gravity.CENTER; head.setPadding(20, 10, 20, 10)
        val scroll = TextView(this); scroll.text = streamScroll; scroll.textSize = 16f; scroll.setTextColor(Color.WHITE); scroll.setBackgroundColor(Color.argb(150, 0, 0, 0)); scroll.setPadding(20, 8, 20, 8); scroll.setSingleLine(true); scroll.ellipsize = null
         overlayLogoTv = logo; overlayTitleTv = title; overlayHeadingTv = head; overlayScrollTv = scroll
        logo.visibility = View.GONE; title.visibility = View.GONE; head.visibility = View.GONE; scroll.visibility = View.GONE
          layout.addView(logo); layout.addView(head); val spacer = View(this); layout.addView(spacer, LinearLayout.LayoutParams(-1, 0, 1f)); layout.addView(title); layout.addView(scroll); layout.measure(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT); layout.layout(0, 0, 720, 1280); overlayView = layout; return layout
    }
    private fun refreshOverlayView() {
    try {
        if (overlayView == null) buildOverlayView()
        val view = overlayView ?: return

        if (overlayLogoTv?.text != streamLogo) {
            overlayLogoTv?.text = streamLogo
        }
        val combinedTitle = if (streamSubtitle.isBlank()) streamTitle else "$streamTitle\n$streamSubtitle"
                if (overlayTitleTv?.text != combinedTitle) {
            overlayTitleTv?.text = combinedTitle
        }
        if (overlayHeadingTv?.text != streamHeading) {
            overlayHeadingTv?.text = streamHeading
        }
        if (overlayScrollTv?.text != streamScroll) {
            overlayScrollTv?.text = streamScroll
        }

       val anyShow = showLogoOnStream || showTitleOnStream || showHeadingOnStream || showScrollOnStream
        overlayLogoTv?.visibility = if (showLogoOnStream) View.VISIBLE else View.GONE
        overlayTitleTv?.visibility = if (showTitleOnStream || !anyShow) View.VISIBLE else View.GONE
        overlayHeadingTv?.visibility = if (showHeadingOnStream) View.VISIBLE else View.GONE
        overlayScrollTv?.visibility = if (showScrollOnStream || !anyShow) View.VISIBLE else View.GONE

                val isLand = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val ow = if (isLand) 1280 else 720
        val oh = if (isLand) 720 else 1280
        val stv = overlayScrollTv; if (stv != null && stv.visibility == View.VISIBLE) { val tw = stv.paint.measureText(streamScroll).toInt(); val cycle = (ow + tw).coerceAtLeast(1); val off = ((System.currentTimeMillis() / 8) % cycle).toInt(); stv.setPadding(ow - off, 8, 0, 8) }
        view.measure(View.MeasureSpec.makeMeasureSpec(ow, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(oh, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, ow, oh)
        view.invalidate()
            try { val bmp = android.graphics.Bitmap.createBitmap(ow, oh, android.graphics.Bitmap.Config.ARGB_8888); view.draw(android.graphics.Canvas(bmp)); overlayFilter?.setImage(bmp) } catch (_: Exception) {}; if (!overlayTickerOn && overlayFilter != null) { overlayTickerOn = true; android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(object : Runnable { override fun run() { if (overlayFilter == null) { overlayTickerOn = false; return }; refreshOverlayView(); android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(this, 50) } }, 50) }
    } catch (e: Exception) {
        android.util.Log.e("StreamOverlay", "Failed to refresh overlay view", e)
    }
}
    
// GENERIC CHECKER - UNUSED - MultiStream uses fbChecker / ytChecker
override fun onConnectionStarted(url: String) { Log.e("JSTV_STREAM", "Generic checker started (ignored): $url") }
override fun onConnectionSuccess() { runOnUiThread {
    Log.e("JSTV_STREAM", "Generic checker success IGNORED - waiting for per-destination checker")
} }
override fun onConnectionFailed(reason: String) { runOnUiThread {
    Log.e("JSTV_STREAM", "Generic checker failed (ignored): $reason")
} }
override fun onNewBitrate(bitrate: Long) {}
override fun onDisconnect() { runOnUiThread {
    Log.e("JSTV_STREAM", "Generic checker disconnect IGNORED")
} }
override fun onAuthError() { runOnUiThread {
    Log.e("JSTV_STREAM", "Generic checker auth error IGNORED")
        // DO NOT call onRealFailed() here
} }
override fun onAuthSuccess() {}
    // REAL ORDER: CONNECTING -> CONNECTED -> LIVE - NO FAKE DELAY
    private fun onAnyRealConnected() {
    if (isLive) {
        val d2 = mutableListOf<String>()
        if (wantFb && fbConnected) d2.add("Facebook")
        if (wantYt && ytConnected) d2.add("YouTube")
        safeUi { Toast.makeText(this, "LATE JOIN - " + d2.joinToString(" + ") + " - ON AIR", Toast.LENGTH_LONG).show() }
        safeJs("onLateLive('" + d2.joinToString(" • ") + "');")
        return
    }
    if (!pendingLive) return
    val anyConnected = (wantFb && fbConnected) || (wantYt && ytConnected)
    if (!anyConnected) return
    jstvTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
    jstvTimeoutRunnable = null
    pendingLive = false
    isLive = true
    val dests = mutableListOf<String>()
    if (wantFb && fbConnected) dests.add("Facebook")
    if (wantYt && ytConnected) dests.add("YouTube")
    if (dests.isEmpty()) {
        pendingLive = false
        isLive = false
        safeJs("onRealFailed();")
        return
    }
    safeUi { Toast.makeText(this, "LIVE - " + dests.joinToString(" + ") + " - ON AIR", Toast.LENGTH_LONG).show() }
    safeJs("onRealLive();")
}
        private val filePickerLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri -> fileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null); fileCallback = null }
    private val cameraPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) else Toast.makeText(this, "Camera DENIED - Go to Settings > Apps > JSTV > Permissions > Camera > Allow", Toast.LENGTH_LONG).show() }
    private val micPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) { if (android.os.Build.VERSION.SDK_INT >= 33) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else openGlView.post { startCameraPreview() } } else Toast.makeText(this, "Mic DENIED - Go to Settings > JSTV > Permissions > Microphone > Allow", Toast.LENGTH_LONG).show() }
    private val notificationPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { openGlView.post { startCameraPreview() } }
    private fun askPermissionsInOrder() {
        val needCamera = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        val needMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        val needNotif = android.os.Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (!needCamera && !needMic && !needNotif) { openGlView.post { startCameraPreview() }; return }
        AlertDialog.Builder(this)
            .setTitle("Please grant the following permission to use JSTV app.")
            .setMessage("1. Camera (Required)\n\nPermission required for live streaming, video recording, and photo shoots.\n\n2. Microphone (Required)\n\nPermission required for voice recording during live streaming and video shoots.\n\n3. Files and media (Required)\n\nPermission required for the necessity of saving live streaming videos on the device or to load video from the device.\n\n4. Notifications\n\nPermission required for the indication of information related to Live Streaming.")
            .setCancelable(false)
            .setPositiveButton("OK") { d, _ ->
                d.dismiss()
                if (needCamera) cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                else if (needMic) micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                else if (needNotif) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                else openGlView.post { startCameraPreview() }
            }
            .show()
    }
    private fun saveLastLogin() { prefs().edit().putString("last_jstv_uid", jstvUserId).putString("last_jstv_email", jstvUserEmail).putString("last_jstv_name", jstvUserName).apply() }
    private fun isValidEmail(e: String): Boolean = e.contains("@") && e.contains(".") && e.length > 5
       private fun syncUserToFirestore() {
        val u = firebaseAuth?.currentUser ?: return
        val db = try { FirebaseFirestore.getInstance() } catch (e: Exception) { return }
        val ref = db.collection("users").document(u.uid)
        ref.get().addOnSuccessListener { doc ->
            if (!doc.exists()) {
                          val exp = System.currentTimeMillis() + 14L * 24 * 60 * 60 * 1000; ref.set(mapOf("name" to jstvUserName, "email" to (u.email ?: jstvUserEmail), "plan" to "trial", "planExpiry" to exp, "banned" to false, "createdAt" to System.currentTimeMillis(), "lastSeen" to System.currentTimeMillis())).addOnSuccessListener { safeJs("if(window.onMyPlan)onMyPlan('trial',$exp,false);") }
            } else {
                ref.set(mapOf("name" to jstvUserName, "email" to (u.email ?: jstvUserEmail), "lastSeen" to System.currentTimeMillis()), SetOptions.merge())
                val plan = doc.getString("plan") ?: "free"
                val expiry = doc.getLong("planExpiry") ?: 0L
                val banned = doc.getBoolean("banned") ?: false
                                 if ((plan == "free" || plan == "trial") && expiry == 0L && !banned) { val exp = System.currentTimeMillis() + 14L * 24 * 60 * 60 * 1000; ref.update(mapOf("plan" to "trial", "planExpiry" to exp)); safeJs("if(window.onMyPlan)onMyPlan('trial',$exp,false);") } else safeJs("if(window.onMyPlan)onMyPlan(${JSONObject.quote(plan)},$expiry,$banned);")
            }
        }
    }
    private fun doEmailAuth(mode: String, name: String, email: String, pass: String) {
        val auth = firebaseAuth
        if (auth == null) { Toast.makeText(this, "Login not configured - Firebase missing", Toast.LENGTH_LONG).show(); return }
        if (!isValidEmail(email)) { Toast.makeText(this, "Enter valid email", Toast.LENGTH_LONG).show(); return }
        if (pass.length < 6) { Toast.makeText(this, "Password must be 6+ characters", Toast.LENGTH_LONG).show(); return }
        if (mode == "signup" && name.isBlank()) { Toast.makeText(this, "Enter your name for Sign Up", Toast.LENGTH_LONG).show(); return }
        if (mode == "signup") {
            auth.createUserWithEmailAndPassword(email, pass).addOnSuccessListener { r ->
                val u = r.user ?: return@addOnSuccessListener; jstvUserId = u.uid; jstvUserEmail = u.email ?: email; jstvUserName = name.ifBlank { email.substringBefore("@") }
                              prefs().edit().putBoolean("registered_${u.uid}", true).apply(); saveLastLogin(); syncUserToFirestore()
                val a = listOf(jstvUserName, jstvUserEmail, "signup", "true", "false").joinToString(",") { JSONObject.quote(it) }
              webView.evaluateJavascript("onGoogleLogin($a);", null); Toast.makeText(this, "Welcome back $jstvUserEmail", Toast.LENGTH_SHORT).show()
            }.addOnFailureListener { e -> val m = e.message ?: ""; if (m.contains("already in use")) Toast.makeText(this, "You already have an account - Tap Sign In with Email", Toast.LENGTH_LONG).show() else Toast.makeText(this, "Sign Up failed: $m", Toast.LENGTH_LONG).show() }
        } else {
            auth.signInWithEmailAndPassword(email, pass).addOnSuccessListener { r ->
                             val u = r.user ?: return@addOnSuccessListener; jstvUserId = u.uid; jstvUserEmail = u.email ?: email; jstvUserName = u.displayName ?: email.substringBefore("@"); saveLastLogin(); syncUserToFirestore()
                val a = listOf(jstvUserName, jstvUserEmail, "signin", "false", "false").joinToString(",") { JSONObject.quote(it) }
                webView.evaluateJavascript("onGoogleLogin($a);", null); Toast.makeText(this, "Welcome back $jstvUserEmail", Toast.LENGTH_SHORT).show()
            }.addOnFailureListener { e -> val m = e.message ?: ""; if (m.contains("incorrect") || m.contains("invalid") || m.contains("credential")) Toast.makeText(this, "Wrong password - Tap Forgot Password", Toast.LENGTH_LONG).show() else Toast.makeText(this, "Sign In failed: $m", Toast.LENGTH_LONG).show() }
        }
    }
    private fun doForgotPassword(email: String) { val auth = firebaseAuth; if (auth == null) { Toast.makeText(this, "Login not configured - Firebase missing", Toast.LENGTH_LONG).show(); return }; if (!isValidEmail(email)) { Toast.makeText(this, "Enter your email first", Toast.LENGTH_LONG).show(); return }; auth.sendPasswordResetEmail(email).addOnSuccessListener { Toast.makeText(this, "Reset link sent to $email", Toast.LENGTH_LONG).show() }.addOnFailureListener { Toast.makeText(this, "Reset failed: ${it.message}", Toast.LENGTH_LONG).show() } }
    private fun doSignOut() { try { firebaseAuth?.signOut() } catch (e: Exception) {}; jstvUserId = ""; jstvUserEmail = ""; jstvUserName = ""; prefs().edit().remove("last_jstv_uid").remove("last_jstv_email").remove("last_jstv_name").apply(); webView.evaluateJavascript("onLoggedOut();", null); Toast.makeText(this, "Signed out", Toast.LENGTH_SHORT).show() }
    private fun restoreLoginSession() {
        val auth = firebaseAuth; val u = auth?.currentUser
              if (u != null) { jstvUserId = u.uid; jstvUserEmail = u.email ?: prefs().getString("last_jstv_email", "") ?: ""; jstvUserName = u.displayName ?: prefs().getString("last_jstv_name", "") ?: jstvUserEmail.substringBefore("@"); saveLastLogin(); syncUserToFirestore(); val a = listOf(jstvUserName, jstvUserEmail, "signin", "false", "false").joinToString(",") { JSONObject.quote(it) }; webView.evaluateJavascript("onGoogleLogin($a);", null); return }
        val lastEmail = prefs().getString("last_jstv_email", "") ?: ""; val lastName = prefs().getString("last_jstv_name", "") ?: ""; val lastUid = prefs().getString("last_jstv_uid", "") ?: ""
        if (lastEmail.isNotBlank() && lastUid.isNotBlank()) { jstvUserId = lastUid; jstvUserEmail = lastEmail; jstvUserName = lastName.ifBlank { lastEmail.substringBefore("@") }; val a = listOf(jstvUserName, jstvUserEmail, "signin", "false", "false").joinToString(",") { JSONObject.quote(it) }; webView.evaluateJavascript("onGoogleLogin($a);", null) }
    }
    private fun normPlatform(p: String): String { val s = p.trim().lowercase(); return when (s) { "fb", "facebook", "facebook studio", "face", "f" -> "fb"; "yt", "youtube", "youtube studio", "you", "y" -> "yt"; else -> "fb" } }
    private fun openStudioInChrome(platform: String) { val np = normPlatform(platform); studioPendingPlatform = np; val url = if (np == "yt") "https://studio.youtube.com" else "https://www.facebook.com/live/producer"; studioContainer.visibility = View.VISIBLE; studioWebView.visibility = View.VISIBLE; studioWebView.loadUrl(url); studioContainer.bringToFront(); Toast.makeText(this, "Studio opened inside JSTV - BACK TO JSTV LIVE to return", Toast.LENGTH_LONG).show() }
    private fun pasteKeyFromClipboard() { try { val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager; val txt = cm.primaryClip?.getItemAt(0)?.text?.toString()?.trim() ?: ""; if (txt.isBlank()) { Toast.makeText(this, "Clipboard empty", Toast.LENGTH_LONG).show(); return }; studioKeyInput.setText(txt); studioKeyInput.setSelection(txt.length); Toast.makeText(this, "Pasted", Toast.LENGTH_LONG).show() } catch (e: Exception) { Toast.makeText(this, "Paste failed", Toast.LENGTH_LONG).show() } }
    private fun addStudioKeyNow() { val k = studioKeyInput.text.toString().trim(); if (k.isBlank()) { Toast.makeText(this, "Paste Stream Key first", Toast.LENGTH_LONG).show(); return }; val p = normPlatform(studioPendingPlatform.ifBlank { "fb" }); studioContainer.visibility = View.GONE; webView.evaluateJavascript("setPlatformKeyFromStudio('${p}','${k.replace("'", "")}');", null); Toast.makeText(this, "Key Added", Toast.LENGTH_LONG).show() }
    private fun showStudioHelp() { val p = normPlatform(studioPendingPlatform.ifBlank { "fb" }); val msg = if (p == "fb") "FACEBOOK - DIRECT\n\nTap + Add Facebook in JSTV, login, pick your Page. No Studio, no key copy." else "YOUTUBE - DIRECT\n\nTap + Add YouTube in JSTV, login with Google. No Studio, no key copy."; AlertDialog.Builder(this).setTitle("Direct - No Studio Needed").setMessage(msg).setPositiveButton("GOT IT") { d, _ -> d.dismiss() }.show() }
    private var ytBroadcastIdForTransition = ""
    private fun createYtLiveJstv(onReady: () -> Unit) {
    ytJstvUrl = ""
    ytBroadcastIdForTransition = ""
    val now = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date())
    val bJson = JSONObject()
        .put("snippet", JSONObject().put("title", "JSTV Live").put("scheduledStartTime", now))
        .put("status", JSONObject().put("privacyStatus", "public"))
        .put("contentDetails", JSONObject().put("enableAutoStart", true).put("enableAutoStop", true).put("recordFromStart", true).put("enableDvr", true).put("monitorStream", JSONObject().put("enableMonitorStream", true).put("broadcastStreamDelayMs", 0)))
    httpPost("https://www.googleapis.com/youtube/v3/liveBroadcasts?part=snippet,status,contentDetails", bJson.toString(), ytAccessToken, false) { body1 ->
        val bId = try { JSONObject(body1).optString("id") } catch (e: Exception) { "" }
        ytBroadcastIdForTransition = bId
        if (bId.isEmpty()) {
            Toast.makeText(this, "YouTube rejected: $body1", Toast.LENGTH_LONG).show()
            ytJstvUrl = ""
            onReady()
            return@httpPost
        }
        val sJson = JSONObject()
            .put("snippet", JSONObject().put("title", "JSTV Stream"))
            .put("cdn", JSONObject().put("ingestionType", "rtmp").put("resolution", "variable").put("frameRate", "variable"))
        httpPost("https://www.googleapis.com/youtube/v3/liveStreams?part=snippet,cdn,status", sJson.toString(), ytAccessToken, false) { body2 ->
            val j = try { JSONObject(body2) } catch (e: Exception) { JSONObject() }
            val sId = j.optString("id")
            val ing = j.optJSONObject("cdn")?.optJSONObject("ingestionInfo")
            if (sId.isEmpty() || ing == null) {
                Toast.makeText(this, "YouTube stream rejected: $body2", Toast.LENGTH_LONG).show()
                ytJstvUrl = ""
                onReady()
                return@httpPost
            }
            val ingAddr = ing.optString("ingestionAddress")
            val streamName = ing.optString("streamName")
            if (ingAddr.isBlank() || streamName.isBlank()) {
                Toast.makeText(this, "YouTube stream rejected - no ingestion: $body2", Toast.LENGTH_LONG).show()
                ytJstvUrl = ""
                onReady()
                return@httpPost
            }
            ytJstvUrl = "$ingAddr/$streamName"
            httpPost("https://www.googleapis.com/youtube/v3/liveBroadcasts/bind?id=$bId&part=id,contentDetails&streamId=$sId", "{}", ytAccessToken, false) { body3 ->
                if (body3.contains("\"error\"")) {
                    Toast.makeText(this, "YT BIND FAILED: $body3", Toast.LENGTH_LONG).show()
                    ytJstvUrl = ""
                } else {
                    Toast.makeText(this, "YT READY - LIVE_NOW", Toast.LENGTH_LONG).show()
                }
                onReady()
            }
        }
    }
}
    
     private fun endYtAndFbLive() {
        val bId = if (wantYt) ytBroadcastIdForTransition else ""
ytBroadcastIdForTransition = ""
if (bId.isNotEmpty()) Thread { try {
            val c = java.net.URL("https://www.googleapis.com/youtube/v3/liveBroadcasts/transition?broadcastStatus=complete&id=$bId&part=id,status").openConnection() as java.net.HttpURLConnection
            c.requestMethod = "POST"; c.setRequestProperty("Authorization", "Bearer $ytAccessToken"); c.setRequestProperty("Content-Type", "application/json"); c.doOutput = true
            c.outputStream.write("{}".toByteArray())
            val body = try { c.inputStream.bufferedReader().readText() } catch (e: Exception) { c.errorStream?.bufferedReader()?.readText() ?: "" }
            runOnUiThread { Toast.makeText(this, "YT SAVED: $body", Toast.LENGTH_LONG).show() }
        } catch (e: Exception) { runOnUiThread { Toast.makeText(this, "YT SAVE FAILED: ${e.message}", Toast.LENGTH_LONG).show() } } }.start()
        val fId = if (wantFb) fbLiveVideoId else ""
fbLiveVideoId = ""
if (fId.isNotEmpty()) httpPost("https://graph.facebook.com/v18.0/$fId", "end_live_video=true&access_token=$fbPageToken", "", true) { body ->
            Toast.makeText(this, "FB SAVED: $body", Toast.LENGTH_LONG).show()
        }
    }
    private fun cleanStreamKey(raw: String, isFacebook: Boolean): String { var k = raw.trim().replace(" ", "").replace("\n", "").replace("\r", "").replace("\t", ""); if (k.isBlank()) return ""; if (k.contains("://")) { k = when { k.contains("/rtmp/") -> k.substringAfter("/rtmp/"); k.contains("/live2/") -> k.substringAfter("/live2/"); else -> k.substringAfterLast("/") } }; if (!isFacebook && k.contains("?")) k = k.substringBefore("?"); k = k.replace("\"", "").replace("'", ""); return k.trim() }
    private fun tryPauseResume(pause: Boolean) { Log.e("JSTV_STREAM", "mute not in MultiStream yet: $pause") }
    private fun hasPermissions(): Boolean { return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }
    private fun doFlipCamera() { runOnUiThread { try { (multiStream?.videoSource as? com.pedro.encoder.input.sources.video.Camera2Source)?.switchCamera() } catch (e: Exception) { Toast.makeText(this, "Flip failed: ${e.message}", Toast.LENGTH_LONG).show() } } }
    private fun showOAuth(url: String, onToken: (String) -> Unit) {
        val dialogView = WebView(this)
        dialogView.settings.javaScriptEnabled = true
        dialogView.settings.domStorageEnabled = true
        dialogView.settings.databaseEnabled = true
        dialogView.settings.javaScriptCanOpenWindowsAutomatically = true
        dialogView.settings.loadWithOverviewMode = true
        dialogView.settings.useWideViewPort = true
        dialogView.settings.userAgentString = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        try { android.webkit.CookieManager.getInstance().setAcceptCookie(true); android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(dialogView, true) } catch (e: Exception) {}
        dialogView.isFocusable = true; dialogView.isFocusableInTouchMode = true
        val dlg = android.app.Dialog(this, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen)
        val container = LinearLayout(this); container.orientation = LinearLayout.VERTICAL; container.layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
        val title = TextView(this); title.text = "Login - Pick YOUR Account"; title.textSize = 18f; title.setPadding(40, 40, 40, 20); container.addView(title)
        val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f); container.addView(dialogView, params)
        val cancel = Button(this); cancel.text = "CANCEL"; cancel.setOnClickListener { dlg.dismiss() }; container.addView(cancel)
        dlg.setContentView(container)
        var tokenHandled = false
        fun handleUrl(u: String): Boolean {
            if (tokenHandled) return true
            if (u.startsWith(FB_REDIRECT) || u.startsWith(GOOGLE_REDIRECT) || u.contains("access_token=")) { tokenHandled = true; try { dlg.dismiss() } catch (e: Exception) {}; onToken(u.substringAfter("#", u)); return true }
            return false
        }
        dialogView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean { return handleUrl(request?.url.toString()) }
            @Deprecated("Deprecated") override fun shouldOverrideUrlLoading(view: WebView?, u: String?): Boolean { return handleUrl(u ?: "") }
            override fun onPageStarted(view: WebView?, u: String?, fav: android.graphics.Bitmap?) { if (u != null) handleUrl(u) }
            override fun doUpdateVisitedHistory(view: WebView?, u: String?, isReload: Boolean) { if (u != null) handleUrl(u) }
        }
        dialogView.webChromeClient = WebChromeClient(); dialogView.loadUrl(url); dlg.show()
    }
    private fun loginFacebookJstv() {
                val url = "https://www.facebook.com/v18.0/dialog/oauth?client_id=$FACEBOOK_APP_ID&redirect_uri=https%3A%2F%2Fjsomi-broadcaster.github.io%2FJSTV-LIVESTREAM%2Flogin_success.html&display=popup&response_type=token&scope=public_profile,email,pages_show_list,pages_manage_posts,pages_read_engagement,publish_video"
        showOAuth(url) { frag -> val token = frag.substringAfter("access_token=").substringBefore("&"); if (token.isNotEmpty()) { fbUserToken = token; prefs().edit().putString("fb_user_token", token).apply(); fetchFbPagesJstv(token) } }
    }
        private fun fetchYtChannelsJstv() {
        httpGet("https://www.googleapis.com/youtube/v3/channels?part=snippet&mine=true&access_token=$ytAccessToken", ytAccessToken) { body ->
            try {
                val items = JSONObject(body).optJSONArray("items") ?: return@httpGet
                val names = mutableListOf<String>(); val ids = mutableListOf<String>()
                for (i in 0 until items.length()) {
                                        val o = items.getJSONObject(i)
                    names.add(o.getJSONObject("snippet").optString("title"))
                    ids.add(o.optString("id"))
                }
                if (names.isEmpty()) { Toast.makeText(this, "No YouTube Channel found. Create a Channel first.", Toast.LENGTH_LONG).show(); return@httpGet }
                AlertDialog.Builder(this).setTitle("Pick YOUR YouTube Channel").setItems(names.toTypedArray()) { _, which ->
                    ytChannelId = ids[which]
                    prefs().edit().putString("yt_channel_id", ytChannelId).putString("yt_channel_name", names[which]).apply()
                    val safe = names[which].replace("'", "")
                    webView.evaluateJavascript("onJstvYtAdded('$safe');", null)
                    Toast.makeText(this, "YouTube Added: ${names[which]}", Toast.LENGTH_LONG).show()
                }.show()
            } catch (e: Exception) { Toast.makeText(this, "YouTube Channels failed: $body", Toast.LENGTH_LONG).show() }
        }
    }
    private fun fetchFbPagesJstv(userToken: String) {
        httpGet("https://graph.facebook.com/v18.0/me/accounts?access_token=$userToken&limit=50", "") { body ->
            try {
                val arr = JSONObject(body).optJSONArray("data") ?: return@httpGet
                val names = mutableListOf<String>(); val ids = mutableListOf<String>(); val toks = mutableListOf<String>()
                for (i in 0 until arr.length()) { val o = arr.getJSONObject(i); names.add(o.optString("name")); ids.add(o.optString("id")); toks.add(o.optString("access_token")) }
                if (names.isEmpty()) { Toast.makeText(this, "No Facebook Page found. Create a Page first.", Toast.LENGTH_LONG).show(); return@httpGet }
                    AlertDialog.Builder(this).setTitle("Pick YOUR Facebook Page").setItems(names.toTypedArray()) { _, which ->
                    fbPageId = ids[which]; fbPageToken = toks[which]
                    prefs().edit().putString("fb_page_id", fbPageId).putString("fb_page_token", fbPageToken).putString("fb_page_name", names[which]).apply()
                    webView.evaluateJavascript("onJstvFbAdded('${names[which].replace("'", "")}');", null)
                    Toast.makeText(this, "Facebook Added: ${names[which]}", Toast.LENGTH_LONG).show()
                }.show()
            } catch (e: Exception) { Toast.makeText(this, "Facebook Pages failed: $body", Toast.LENGTH_LONG).show() }
        }
    }
                private fun createFbLiveJstv(onReady: () -> Unit) {
    fbJstvUrl = ""
    fbLiveVideoId = ""
    val bodyStr = "title=" + URLEncoder.encode("JSTV Live", "UTF-8") + "&status=LIVE_NOW&access_token=" + fbPageToken
    httpPost("https://graph.facebook.com/v18.0/$fbPageId/live_videos", bodyStr, "", true) { body ->
        val j = try { JSONObject(body) } catch (e: Exception) { JSONObject() }
        val url = j.optString("stream_url").ifBlank { j.optString("secure_stream_url") }
        val liveId = j.optString("id")
        if (url.isEmpty()) {
            AlertDialog.Builder(this).setTitle("FB FULL ERROR").setMessage(body).setPositiveButton("OK") { d, _ -> d.dismiss() }.show()
            fbJstvUrl = ""
            onReady()
            return@httpPost
        }
        fbJstvUrl = url
        fbLiveVideoId = liveId
        Toast.makeText(this, "FB NEW LIVE ID: $liveId", Toast.LENGTH_LONG).show()
        onReady()
    }
}
        private fun loginYouTubeJstv() {
        val scope = "https://www.googleapis.com/auth/youtube https://www.googleapis.com/auth/youtube.force-ssl"
        val url = "https://accounts.google.com/o/oauth2/v2/auth?client_id=$GOOGLE_CLIENT_ID&redirect_uri=${URLEncoder.encode(GOOGLE_REDIRECT, "UTF-8")}&response_type=token&scope=${URLEncoder.encode(scope, "UTF-8")}&include_granted_scopes=true"
        showOAuth(url) { frag -> val token = frag.substringAfter("access_token=").substringBefore("&"); if (token.isNotEmpty()) { ytAccessToken = token; prefs().edit().putString("yt_token", token).apply(); fetchYtChannelsJstv() } }
    }

        private fun startCameraPreview() {
    val cam = multiStream ?: return
    if (isStartingPreview) return
    isStartingPreview = true
    try {
        if (!isEncoderPrepared) {
            val videoPrepared = try {
                cam.prepareVideo(1280, 720, 2500 * 1000, 30, 2, CameraHelper.getCameraOrientation(this))
            } catch (e: Exception) {
                Log.e("CameraPreview", "Failed to prepare video", e)
                false
            }
            val audioPrepared = try {
                cam.prepareAudio(44100, true, 128 * 1000, false, false)
            } catch (e: Exception) {
                Log.e("CameraPreview", "Failed to prepare audio", e)
                false
            }
            isEncoderPrepared = videoPrepared && audioPrepared
            }
         if (!cam.isOnPreview) cam.startPreview(openGlView)
    } catch (e: Exception) {
        Log.e("CameraPreview", "Error starting camera preview", e)
    } finally {
        isStartingPreview = false
    }
}
private fun flipCamera() { runOnUiThread { try { val src = multiStream?.javaClass?.getMethod("getVideoSource")?.invoke(multiStream); if (src != null) src.javaClass.getMethod("switchCamera").invoke(src) else multiStream?.javaClass?.getMethod("switchCamera")?.invoke(multiStream); openGlView.postDelayed({ refreshOverlayView() }, 800); Toast.makeText(this, "Camera flipped", Toast.LENGTH_SHORT).show() } catch (e: Exception) { Toast.makeText(this, "Flip failed: ${e.cause?.message ?: e.message}", Toast.LENGTH_LONG).show() } } }
    
private fun showCountdownThenStart(onDone: () -> Unit) {
    val dialogView = TextView(this).apply {
        text = "3"
        textSize = 100f
        gravity = android.view.Gravity.CENTER
        setTextColor(android.graphics.Color.WHITE)
        setBackgroundColor(android.graphics.Color.BLACK)
        setPadding(100, 100, 100, 100)
    }
    val dialog = AlertDialog.Builder(this).setView(dialogView).setCancelable(false).create()
    dialog.show()
    var count = 3
    val handler = Handler(Looper.getMainLooper())
    val runnable = object : Runnable {
        override fun run() {
            if (count < 0) {
                try { dialog.dismiss() } catch (_: Exception) {}
                onDone()
                return
            }
            dialogView.text = "$count"
            count--
            handler.postDelayed(this, 1000)
        }
    }
    handler.post(runnable)
}
private fun logoutAllDestinations() {
    try { getSharedPreferences("jstv_live", MODE_PRIVATE).edit().clear().apply() } catch (_: Throwable) {}
    try { LoginManager.getInstance().logOut() } catch (_: Throwable) {}
try { AccessToken.setCurrentAccessToken(null) } catch (_: Throwable) {}
    try {
        val client = com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(this, com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN)
        client.signOut()
        client.revokeAccess()
    } catch (_: Throwable) {}
    try { android.webkit.CookieManager.getInstance().removeAllCookies(null) } catch (_: Throwable) {}
    wantFb = false; fbConnected = false
    wantYt = false; ytConnected = false
    isLive = false
    pendingLive = false
    try { webView.evaluateJavascript("onLogoutAll();", null) } catch (_: Throwable) {}
    Toast.makeText(this, "Logged out - Facebook + Google signed out", Toast.LENGTH_SHORT).show()
}
      private fun startJstvLive(wantFbP: Boolean, wantYtP: Boolean) {
    if (pendingLive || isLive) {
        Toast.makeText(this, "Already going live...", Toast.LENGTH_SHORT).show()
        return
    }

    // Facebook index 0, YouTube index 1
    wantFb = wantFbP
    wantYt = wantYtP

    fbConnected = false
    ytConnected = false
    ytHasVideo = false; fbHasVideo = false

    fbJstvUrl = ""
    ytJstvUrl = ""

    if (!wantFb && !wantYt) {
        Toast.makeText(this, "Tick Facebook or YouTube", Toast.LENGTH_LONG).show()
        return
    }

    if (wantFb && fbPageToken.isEmpty()) {
        fbPageToken = prefs().getString("fb_page_token", "") ?: ""
        fbPageId = prefs().getString("fb_page_id", "") ?: ""
    }
    if (wantYt && ytAccessToken.isEmpty()) {
        ytAccessToken = prefs().getString("yt_token", "") ?: ""
    }

    if (wantFb && fbPageToken.isEmpty()) {
        Toast.makeText(this, "Tap + Add Facebook first", Toast.LENGTH_LONG).show()
        return
    }
    if (wantYt && ytAccessToken.isEmpty()) {
        Toast.makeText(this, "Tap + Add YouTube first", Toast.LENGTH_LONG).show()
        return
    }

    pendingLive = true
              safeJs("onJstvConnecting();")

    try {
        if (wantFb) {
            createFbLiveJstv {
                try {
                    if (fbJstvUrl.isEmpty()) {
                        wantFb = false
                        showToast("FB CREATE FAILED - no RTMP URL from Facebook")
                        if (!wantYt) {
                            failStreamStart()
                            return@createFbLiveJstv
                        }
                    }

                    if (wantYt) {
                        proceedWithYouTube()
                    } else {
                        startRealStream()
                    }
                } catch (t: Throwable) {
                    Log.e("JSTV_STREAM", "FB callback crash: $t")
                    failStreamStart()
                }
            }
        } else if (wantYt) {
            proceedWithYouTube()
        }
    } catch (t: Throwable) {
        Log.e("JSTV_STREAM", "startJstvLive crash: $t")
        failStreamStart()
    }
} private fun startKeyLive(fbKey: String, ytKey: String) { if (pendingLive || isLive) { Toast.makeText(this, "Already going live...", Toast.LENGTH_SHORT).show(); return }; wantFb = fbKey.isNotBlank(); wantYt = ytKey.isNotBlank(); if (!wantFb && !wantYt) { Toast.makeText(this, "Paste Stream Key first", Toast.LENGTH_LONG).show(); return }; fbConnected = false; ytConnected = false; ytHasVideo = false; fbHasVideo = false; fbJstvUrl = if (wantFb) "rtmps://live-api-s.facebook.com:443/rtmp/" + cleanStreamKey(fbKey, true) else ""; ytJstvUrl = if (wantYt) "rtmp://a.rtmp.youtube.com/live2/" + cleanStreamKey(ytKey, false) else ""; pendingLive = true; safeJs("onJstvConnecting();"); startRealStream() }

private fun proceedWithYouTube() {
    createYtLiveJstv {
        try {
            if (ytJstvUrl.isEmpty()) {
                wantYt = false
                if (wantFb) {
                    showToast("YT skipped - other platforms still streaming")
                } else {
                    showToast("YT CREATE FAILED - no RTMP URL from YouTube")
                    failStreamStart()
                    return@createYtLiveJstv
                }
            }
            startRealStream()
        } catch (t: Throwable) {
            Log.e("JSTV_STREAM", "YT callback crash: $t")
            if (wantFb) {
                wantYt = false
                startRealStream()
            } else {
                failStreamStart()
            }
        }
    }
}

private fun failStreamStart() {
    pendingLive = false
    safeJs("onRealFailed();")
}

private fun showToast(msg: String) {
    runOnUiThread {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }
}
             

 private var connectTimeoutRunnable: Runnable? = null

private fun startRealStream() {
    runOnUiThread {
        try {
            if (isFinishing || isDestroyed) {
                pendingLive = false
                return@runOnUiThread
            }

            if (wantYt && ytJstvUrl.isEmpty()) wantYt = false
            if (wantFb && fbJstvUrl.isEmpty()) wantFb = false

            if (!wantYt && !wantFb) {
                pendingLive = false
                Toast.makeText(this, "Select at least one destination with a valid URL", Toast.LENGTH_LONG).show()
                notifyWebViewFailed()
                return@runOnUiThread
            }

            val cam = multiStream
            if (cam == null) {
                pendingLive = false
                                Toast.makeText(this, "Camera not ready", Toast.LENGTH_LONG).show()
                notifyWebViewFailed()
                return@runOnUiThread
            }

            if (!cam.isOnPreview) {
                pendingLive = true
                startCameraPreview()
                openGlView.postDelayed({ if (pendingLive && !isLive) startRealStream() }, 1000)
                return@runOnUiThread
            }

            if (!isEncoderPrepared) {
    pendingLive = false
    Toast.makeText(this, "Encoder not ready - restart preview", Toast.LENGTH_LONG).show()
    notifyWebViewFailed()
    return@runOnUiThread
}
            if (overlayFilter == null) overlayFilter = ImageObjectFilterRender()
            overlayFilter?.setScale(100f, 100f); overlayFilter?.setPosition(0f, 0f)
            overlayFilter?.let { cam.getGlInterface().setFilter(it) }
            refreshOverlayView()
            openGlView.postDelayed({ refreshOverlayView() }, 1000)
            openGlView.postDelayed({ refreshOverlayView() }, 3000)
                        pendingLive = true

            if (wantFb) {
                try {
                    cam.startStream(MultiType.RTMP, 0, fbJstvUrl)
                } catch (t: Throwable) {
                    Log.e("JSTV_STREAM", "FB startStream crash: $t")
                    Toast.makeText(this, "FB START FAILED: ${t.message}", Toast.LENGTH_LONG).show()
                }
            }
            if (wantYt) {
                try {
                    cam.startStream(MultiType.RTMP, 1, ytJstvUrl)
                } catch (t: Throwable) {
                    Log.e("JSTV_STREAM", "YT startStream crash: $t")
                    Toast.makeText(this, "YT START FAILED: ${t.message}", Toast.LENGTH_LONG).show()
                }
            }
            Toast.makeText(this, "CONNECTING - waiting for server...", Toast.LENGTH_SHORT).show()

            connectTimeoutRunnable?.let { openGlView.removeCallbacks(it) }
            connectTimeoutRunnable = Runnable {
                if (pendingLive && !isLive) {
                    pendingLive = false
                    Toast.makeText(this, "Connection timed out after 15s", Toast.LENGTH_LONG).show()
                    notifyWebViewFailed()
                }
            }
            openGlView.postDelayed(connectTimeoutRunnable!!, 15000)

        } catch (t: Throwable) {
            isLive = false
            pendingLive = false
            isEncoderPrepared = false
            Toast.makeText(this, "Start stream failed: ${t.message}", Toast.LENGTH_LONG).show()
            notifyWebViewFailed()
        }
    }
}

private fun notifyWebViewFailed() {
    try {
        webView.evaluateJavascript("onRealFailed();", null)
    } catch (_: Throwable) {}
}

            private fun stopRealStream() {
    if (!isLive && !pendingLive) { runOnUiThread { safeJs("onRealFailed();") }; return }
    pendingLive = false

    try { connectTimeoutRunnable?.let { openGlView.removeCallbacks(it) } } catch (_: Throwable) {}
    try { jstvTimeoutRunnable?.let { mainHandler.removeCallbacks(it) } } catch (_: Throwable) {}
    connectTimeoutRunnable = null
    jstvTimeoutRunnable = null

    runOnUiThread {
        try { Toast.makeText(this, "Live ending... please wait", Toast.LENGTH_SHORT).show() } catch (_: Exception) {}
        try { webView.evaluateJavascript("onRealEnding();", null) } catch (_: Exception) {}
    }

    Thread {
        try {
            if (wantFb) try { multiStream?.stopStream(MultiType.RTMP, 0) } catch (_: Exception) {}
            if (wantYt) try { multiStream?.stopStream(MultiType.RTMP, 1) } catch (_: Exception) {}
            try { Thread.sleep(3000) } catch (_: Exception) {}
            endYtAndFbLive()
            runOnUiThread { try { multiStream?.stopPreview() } catch (_: Exception) {} }

            isLive = false
            isEncoderPrepared = false
            isStartingPreview = false
          
         val _ended = mutableListOf<String>()
            if (wantYt && ytConnected) _ended.add("YouTube")
            if (wantFb && fbConnected) _ended.add("Facebook")

            wantYt = false
            wantFb = false
            ytConnected = false
            fbConnected = false
            ytHasVideo = false; fbHasVideo = false
                        runOnUiThread {
                try { webView.evaluateJavascript("onRealStopped();", null) } catch (_: Exception) {}

                try {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    AlertDialog.Builder(this)
                        .setTitle("Live session has ended")
                        .setMessage("Live stopped." + (if (_ended.isNotEmpty()) " Stopped on: " + _ended.joinToString(" + ") + "." else " No destination was live."))
                        .setCancelable(false)
                        .setPositiveButton("OK") { d, _ ->
                            d.dismiss()
                            try { startCameraPreview() } catch (_: Exception) {}
                        }.show()
                } catch (_: Exception) {}
            }
        } catch (e: Exception) {
            isLive = false
            pendingLive = false
            runOnUiThread {
                try { webView.evaluateJavascript("onRealStopped();", null) } catch (_: Exception) {}
            }
        }
    }.start()
 }
    private fun isAdminUser() = (firebaseAuth?.currentUser?.email ?: "") == "liyayikevin52@gmail.com"
    private fun adminLoadAll() {
        if (!isAdminUser()) { Toast.makeText(this, "Developer only", Toast.LENGTH_LONG).show(); return }
        val db = FirebaseFirestore.getInstance(); val out = JSONObject()
        db.collection("users").get().addOnSuccessListener { us ->
            val ua = JSONArray(); for (d in us) ua.put(JSONObject().put("uid", d.id).put("name", d.getString("name") ?: "").put("email", d.getString("email") ?: "").put("plan", d.getString("plan") ?: "free").put("expiry", d.getLong("planExpiry") ?: 0L).put("banned", d.getBoolean("banned") ?: false))
            out.put("users", ua)
            db.collection("payments").whereEqualTo("status", "pending").get().addOnSuccessListener { ps ->
                val pa = JSONArray(); for (d in ps) pa.put(JSONObject().put("id", d.id).put("uid", d.getString("uid") ?: "").put("email", d.getString("email") ?: "").put("plan", d.getString("plan") ?: "").put("amount", d.getLong("amount") ?: 0L).put("code", d.getString("code") ?: "").put("phone", d.getString("phone") ?: ""))
                out.put("payments", pa)
                db.collection("config").document("app").get().addOnSuccessListener { c ->
                    out.put("proPrice", c.getLong("proPrice") ?: 499L).put("premPrice", c.getLong("premPrice") ?: 999L).put("offerText", c.getString("offerText") ?: "").put("offerPercent", c.getLong("offerPercent") ?: 0L).put("announcement", c.getString("announcement") ?: "")
                    safeJs("onAdminData(${JSONObject.quote(out.toString())});")
                }
            }
        }.addOnFailureListener { Toast.makeText(this, "Panel load failed: ${it.message}", Toast.LENGTH_LONG).show() }
    }
    private fun adminApprove(pid: String, uid: String, plan: String, days: Int) {
        if (!isAdminUser()) return; val db = FirebaseFirestore.getInstance(); val exp = System.currentTimeMillis() + days.toLong() * 86400000L
        db.collection("users").document(uid).update(mapOf("plan" to plan, "planExpiry" to exp, "banned" to false)).addOnSuccessListener {
            db.collection("payments").document(pid).update("status", "approved"); Toast.makeText(this, "Unlocked $plan", Toast.LENGTH_LONG).show(); adminLoadAll()
        }
    }
    private fun adminSetUser(uid: String, plan: String, days: Int, banned: Boolean) {
        if (!isAdminUser()) return; val exp = if (days > 0) System.currentTimeMillis() + days.toLong() * 86400000L else 0L
        FirebaseFirestore.getInstance().collection("users").document(uid).update(mapOf("plan" to plan, "planExpiry" to exp, "banned" to banned)).addOnSuccessListener { Toast.makeText(this, "User updated", Toast.LENGTH_SHORT).show(); adminLoadAll() }
    }
    private fun adminSaveConfig(pro: Int, prem: Int, offer: String, percent: Int, ann: String) {
        if (!isAdminUser()) return
        FirebaseFirestore.getInstance().collection("config").document("app").set(mapOf("proPrice" to pro, "premPrice" to prem, "offerText" to offer, "offerPercent" to percent, "announcement" to ann, "paybill" to "516600", "account" to "5600935001")).addOnSuccessListener { Toast.makeText(this, "Prices/Offer saved", Toast.LENGTH_LONG).show(); adminLoadAll() }
    }
    private fun submitPayment(plan: String, amount: Int, code: String, phone: String) {
        val u = firebaseAuth?.currentUser ?: run { Toast.makeText(this, "Login first", Toast.LENGTH_LONG).show(); return }
        FirebaseFirestore.getInstance().collection("payments").add(mapOf("uid" to u.uid, "email" to (u.email ?: ""), "plan" to plan, "amount" to amount, "code" to code.uppercase(), "phone" to phone, "status" to "pending", "createdAt" to System.currentTimeMillis()))
            .addOnSuccessListener { Toast.makeText(this, "Payment sent for approval", Toast.LENGTH_LONG).show(); safeJs("if(window.onPaymentSent)onPaymentSent();") }
            .addOnFailureListener { Toast.makeText(this, "Failed: ${it.message}", Toast.LENGTH_LONG).show() }
    }
        private fun loadConfig() {
        FirebaseFirestore.getInstance().collection("config").document("app").get().addOnSuccessListener { c ->
            val o = JSONObject().put("proPrice", c.getLong("proPrice") ?: 499L).put("premPrice", c.getLong("premPrice") ?: 999L).put("offerText", c.getString("offerText") ?: "").put("offerPercent", c.getLong("offerPercent") ?: 0L).put("announcement", c.getString("announcement") ?: "")
            safeJs("if(window.onConfig)onConfig(${JSONObject.quote(o.toString())});")
        }
    }
    inner class JsBridge { 
        @JavascriptInterface
        fun logoutFacebook() { runOnUiThread { try { fbUserToken = ""; fbPageId = ""; fbPageToken = ""; prefs().edit().remove("fb_user_token").remove("fb_page_id").remove("fb_page_token").remove("fb_page_name").apply(); try { com.facebook.login.LoginManager.getInstance().logOut() } catch (_: Throwable) {}; try { android.webkit.CookieManager.getInstance().removeAllCookies(null); android.webkit.CookieManager.getInstance().flush() } catch (_: Throwable) {}; webView.evaluateJavascript("onJstvFbRemoved();", null); Toast.makeText(this@MainActivity, "Facebook logged out", Toast.LENGTH_SHORT).show() } catch (_: Throwable) {} } }

        @JavascriptInterface
        fun logoutYouTube() { runOnUiThread { try { ytAccessToken = ""; prefs().edit().remove("yt_token").apply(); try { android.webkit.CookieManager.getInstance().removeAllCookies(null); android.webkit.CookieManager.getInstance().flush() } catch (_: Throwable) {}; webView.evaluateJavascript("onJstvYtRemoved();", null); Toast.makeText(this@MainActivity, "YouTube logged out", Toast.LENGTH_SHORT).show() } catch (_: Throwable) {} } }

        @JavascriptInterface fun requestPermissionsInOrder() { runOnUiThread { askPermissionsInOrder() } }
        @JavascriptInterface fun emailAuth(mode: String, name: String, email: String, pass: String) { runOnUiThread { doEmailAuth(mode, name, email, pass) } }
        @JavascriptInterface fun forgotPassword(email: String) { runOnUiThread { doForgotPassword(email) } }
        @JavascriptInterface fun signOut() { runOnUiThread { doSignOut() } }
        @JavascriptInterface fun onJsError(msg: String) { runOnUiThread { Log.e("JSTV-JS", msg) } }
        @JavascriptInterface fun updateStreamOverlay(logo: String, title: String, sub: String, head: String, scroll: String, sLogo: Boolean, sTitle: Boolean, sHead: Boolean, sScroll: Boolean) { runOnUiThread { streamLogo = logo; streamTitle = title; streamSubtitle = sub; streamHeading = head; streamScroll = scroll; showLogoOnStream = sLogo; showTitleOnStream = sTitle; showHeadingOnStream = sHead; showScrollOnStream = sScroll; refreshOverlayView() } }
        @JavascriptInterface fun pauseLive() { runOnUiThread { tryPauseResume(true) } }
        @JavascriptInterface fun resumeLive() { runOnUiThread { tryPauseResume(false) } }
        @JavascriptInterface fun openPlatformStudio(p: String) { runOnUiThread { val np = normPlatform(p); studioPendingPlatform = np; openStudioInChrome(np) } }
        @JavascriptInterface fun jstvLoginFb() { runOnUiThread { loginFacebookJstv() } }
        @JavascriptInterface fun jstvLoginYt() { runOnUiThread { loginYouTubeJstv() } }
        @JavascriptInterface fun startJstvLive(fb: Boolean, yt: Boolean) { runOnUiThread { this@MainActivity.startJstvLive(fb, yt) } } @JavascriptInterface fun startKeyLive(fbKey: String, ytKey: String) { runOnUiThread { this@MainActivity.startKeyLive(fbKey, ytKey) } }
        @JavascriptInterface fun stopLive() { runOnUiThread { stopRealStream() } }
        @JavascriptInterface fun flipCamera() { runOnUiThread { doFlipCamera() } }
        @JavascriptInterface fun restartPreview() { runOnUiThread { startCameraPreview() } }
        @JavascriptInterface fun fetchComments(ytId: String, fbId: String) { runOnUiThread { Toast.makeText(this@MainActivity, "Open Facebook / YouTube app for real comments", Toast.LENGTH_LONG).show() } }
        @JavascriptInterface fun adminLoadAll() { runOnUiThread { this@MainActivity.adminLoadAll() } }
        @JavascriptInterface fun adminApprove(pid: String, uid: String, plan: String, days: Int) { runOnUiThread { this@MainActivity.adminApprove(pid, uid, plan, days) } }
        @JavascriptInterface fun adminReject(pid: String) { runOnUiThread { if (isAdminUser()) FirebaseFirestore.getInstance().collection("payments").document(pid).update("status", "rejected").addOnSuccessListener { this@MainActivity.adminLoadAll() } } }
        @JavascriptInterface fun adminSetUser(uid: String, plan: String, days: Int, banned: Boolean) { runOnUiThread { this@MainActivity.adminSetUser(uid, plan, days, banned) } }
        @JavascriptInterface fun adminSaveConfig(pro: Int, prem: Int, offer: String, percent: Int, ann: String) { runOnUiThread { this@MainActivity.adminSaveConfig(pro, prem, offer, percent, ann) } }
        @JavascriptInterface fun submitPayment(plan: String, amount: Int, code: String, phone: String) { runOnUiThread { this@MainActivity.submitPayment(plan, amount, code, phone) } }
        @JavascriptInterface fun loadConfig() { runOnUiThread { this@MainActivity.loadConfig() } }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    try {

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); window.setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN)
        WebView.setWebContentsDebuggingEnabled(true)
        try { val lp = window.attributes; lp.screenBrightness = 0.6f; window.attributes = lp } catch (_: Throwable) {}
        val root = FrameLayout(this)
        openGlView = OpenGlView(this); openGlView.keepScreenOn = true; openGlView.visibility = View.VISIBLE; openGlView.setZOrderMediaOverlay(true); openGlView.setZOrderOnTop(false)
        root.addView(openGlView, FrameLayout.LayoutParams(-1, -1))
        webView = WebView(this); webView.setBackgroundColor(Color.TRANSPARENT); webView.setLayerType(View.LAYER_TYPE_HARDWARE, null); webView.keepScreenOn = true; webView.isClickable = true; webView.isFocusable = true; webView.isFocusableInTouchMode = true
        root.addView(webView, FrameLayout.LayoutParams(-1, -1)); setContentView(root); webView.bringToFront(); webView.requestFocus()
        studioContainer = FrameLayout(this); studioContainer.visibility = View.GONE; studioContainer.setBackgroundColor(Color.TRANSPARENT)
        val studioInner = LinearLayout(this); studioInner.orientation = LinearLayout.VERTICAL
                studioWebView = WebView(this); studioWebView.settings.javaScriptEnabled = true; studioWebView.settings.domStorageEnabled = true; studioWebView.settings.databaseEnabled = true; studioWebView.settings.mediaPlaybackRequiresUserGesture = false; studioWebView.settings.loadWithOverviewMode = true; studioWebView.settings.useWideViewPort = true; studioWebView.webViewClient = WebViewClient(); studioWebView.webChromeClient = WebChromeClient(); studioWebView.layoutParams = LinearLayout.LayoutParams(-1, 0, 1f); studioWebView.visibility = View.GONE
        val topBar = LinearLayout(this); topBar.orientation = LinearLayout.VERTICAL; topBar.setBackgroundColor(Color.BLACK); topBar.setPadding(12, 12, 12, 8)
        val keyRow = LinearLayout(this); keyRow.orientation = LinearLayout.HORIZONTAL; keyRow.gravity = Gravity.CENTER_VERTICAL
        val closeBtn = Button(this); closeBtn.text = "BACK TO JSTV"; closeBtn.setBackgroundColor(Color.YELLOW); closeBtn.setTextColor(Color.BLACK); closeBtn.setOnClickListener { studioContainer.visibility = View.GONE; try { webView.evaluateJavascript("onBackFromStudio();", null) } catch (e: Exception) {} }
        studioKeyInput = EditText(this); studioKeyInput.hint = "Paste Stream Key here"; studioKeyInput.setTextColor(Color.WHITE); studioKeyInput.setHintTextColor(Color.GRAY); studioKeyInput.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        val pasteBtn = Button(this); pasteBtn.text = "PASTE"; pasteBtn.setBackgroundColor(Color.WHITE); pasteBtn.setTextColor(Color.BLACK); pasteBtn.setOnClickListener { pasteKeyFromClipboard() }
        val addKeyBtn = Button(this); addKeyBtn.text = "ADD KEY"; addKeyBtn.setBackgroundColor(Color.GREEN); addKeyBtn.setTextColor(Color.BLACK); addKeyBtn.setOnClickListener { addStudioKeyNow() }
        keyRow.addView(closeBtn); keyRow.addView(studioKeyInput); keyRow.addView(pasteBtn); keyRow.addView(addKeyBtn)
        val studioRow = LinearLayout(this); studioRow.orientation = LinearLayout.HORIZONTAL; studioRow.gravity = Gravity.CENTER_VERTICAL
        val backFbBtn = Button(this); backFbBtn.text = "BACK TO FACEBOOK STUDIO"; backFbBtn.setBackgroundColor(Color.rgb(24, 119, 242)); backFbBtn.setTextColor(Color.WHITE); backFbBtn.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f); backFbBtn.setOnClickListener { openStudioInChrome("fb") }
        val backYtBtn = Button(this); backYtBtn.text = "BACK TO YOUTUBE STUDIO"; backYtBtn.setBackgroundColor(Color.RED); backYtBtn.setTextColor(Color.WHITE); backYtBtn.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f); backYtBtn.setOnClickListener { openStudioInChrome("yt") }
        studioRow.addView(backFbBtn); studioRow.addView(backYtBtn)
        val helpRow = LinearLayout(this); helpRow.orientation = LinearLayout.HORIZONTAL; helpRow.gravity = Gravity.CENTER_VERTICAL
        val helpTxt = TextView(this); helpTxt.text = "DIRECT - Login, no Studio key needed"; helpTxt.setTextColor(Color.YELLOW); helpTxt.textSize = 11f; helpTxt.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        val helpBtn = Button(this); helpBtn.text = "HOW?"; helpBtn.setBackgroundColor(Color.argb(255, 51, 51, 51)); helpBtn.setTextColor(Color.WHITE); helpBtn.setOnClickListener { showStudioHelp() }
        val backLiveBtn = Button(this); backLiveBtn.text = "BACK TO JSTV LIVE"; backLiveBtn.setBackgroundColor(Color.YELLOW); backLiveBtn.setTextColor(Color.BLACK); backLiveBtn.setOnClickListener { studioContainer.visibility = View.GONE; try { webView.evaluateJavascript("onBackFromStudio();", null) } catch (e: Exception) {} }
        helpRow.addView(helpTxt); helpRow.addView(helpBtn); helpRow.addView(backLiveBtn)
        topBar.addView(keyRow); topBar.addView(studioRow); topBar.addView(helpRow); studioInner.addView(topBar); studioInner.addView(studioWebView); studioContainer.addView(studioInner, FrameLayout.LayoutParams(-1, -1)); root.addView(studioContainer, FrameLayout.LayoutParams(-1, -1))
        webView.settings.javaScriptEnabled = true; webView.settings.domStorageEnabled = true; webView.settings.databaseEnabled = true; webView.settings.mediaPlaybackRequiresUserGesture = false; webView.settings.allowFileAccess = true
                webView.webViewClient = object : WebViewClient() { override fun onPageFinished(view: WebView?, url: String?) { super.onPageFinished(view, url); webView.postDelayed({ restoreLoginSession() }, 500) } override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean { val url = request?.url.toString(); if (url.contains("accounts.google.com") || url.contains("oauth") || url.contains("signin") || url.contains("google.com") || url.contains("facebook.com") || url.contains("fb.com")) { return false }; return false } }
        webView.webChromeClient = object : WebChromeClient() {
           override fun onPermissionRequest(request: PermissionRequest) {
    request?.grant(request.resources)
}
            override fun onConsoleMessage(msg: ConsoleMessage?): Boolean { Log.e("JSTV-JS", "${msg?.message()} - ${msg?.sourceId()}:${msg?.lineNumber()}"); return true }
            override fun onShowFileChooser(wv: WebView?, cb: ValueCallback<Array<Uri>>?, params: FileChooserParams?): Boolean { fileCallback?.onReceiveValue(null); fileCallback = cb; try { filePickerLauncher.launch(params?.acceptTypes?.firstOrNull()?.takeIf { it.isNotBlank() } ?: "*/*") } catch (e: Exception) { fileCallback = null; return false }; return true }
        }
        webView.addJavascriptInterface(JsBridge(), "Android")
         multiStream = MultiStream(this, arrayOf(fbChecker, ytChecker), null, null, null)
        askPermissionsInOrder()
        val html = """
        <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no"><title>JSTV Live Studio</title>
        <style>
        *{box-sizing:border-box;margin:0}html,body{background:transparent !important;color:#fff;font-family:Arial;overflow-x:hidden}
        .page{display:none;min-height:100vh;padding:20px;background:#000}.show{display:block}
        #p1{background:#000 !important}#p2{background:#fff !important;color:#111 !important}#p3{background:#000 !important}#p4{background:transparent !important}
        .logo{width:90px;height:90px;background:gold;border-radius:50%;margin:30px auto 10px;display:flex;align-items:center;justify-content:center;font-size:30px;color:#000;font-weight:bold}
        .btn{width:100%;padding:18px;border-radius:30px;border:0;background:#fff;color:#000;font-weight:bold;margin:10px 0;font-size:17px}
        .btn-dark{background:#222;color:#fff}.btn-blue{background:#8ab4f8}.btn-green{background:#00ff88;color:#000}
        .card{background:#1a1a1a;border-radius:14px;padding:16px;margin:12px 0}
        input,select{width:100%;padding:14px;border-radius:10px;background:#222;color:#fff;border:1px solid #333;margin:8px 0;font-size:15px}
        .big{width:100%;padding:18px;background:red;color:#fff;border:0;border-radius:14px;font-size:18px;font-weight:bold}
        .top{position:fixed;top:0;left:0;right:0;width:100%;display:flex;justify-content:space-between;align-items:center;padding:14px 16px;z-index:10;gap:8px}
        .icon{width:44px;height:44px;background:rgba(0,0,0,.6);border-radius:50%;display:flex;align-items:center;justify-content:center;font-size:18px;flex-shrink:0}
        .center{position:fixed;bottom:135px;left:50%;transform:translateX(-50%);display:flex;align-items:center;gap:16px;z-index:10;white-space:nowrap}
        .ready{background:#fff;color:#000;border:0;padding:14px 40px;border-radius:30px;font-size:18px;font-weight:bold}
        .tabs{position:fixed;bottom:18px;left:12px;right:12px;display:flex;justify-content:space-around;align-items:center;padding:14px 10px;background:rgba(0,0,0,.85);border:1px solid #333;border-radius:20px;z-index:10}
        .tabs button{border:0;background:transparent;color:#888;font-size:13px;font-weight:bold;flex:1}.tabs button.on{color:#fff}
        .overlay{display:none;position:fixed;inset:0;background:rgba(0,0,0,.93);z-index:50;padding:20px;overflow-y:auto}
        .overlay2{display:none;position:fixed;inset:0;background:rgba(0,0,0,.88);z-index:60;padding:20px;overflow-y:auto}
        .stickyBar{position:sticky;top:0;background:#000;z-index:5;display:flex;gap:6px;padding:8px 0}
        .stickyBottom{position:sticky;bottom:0;background:#000;padding:10px 0}
        #liveBadge{display:none;position:fixed;top:14px;left:14px;background:red;padding:6px 12px;border-radius:20px;font-weight:bold;z-index:30}
        #liveBar{display:none;position:fixed;top:12px;right:12px;gap:8px;z-index:30}
        #liveBar button{border:0;border-radius:20px;padding:8px 12px;font-weight:bold;font-size:12px}
        #endBtn{background:red;color:#fff}
        #liveBottomBar{display:none;position:fixed;bottom:18px;left:12px;right:12px;z-index:30;background:rgba(0,0,0,.85);border:1px solid #333;border-radius:16px;padding:20px 16px 18px;align-items:center;justify-content:space-between}
        #liveBottomBar b{font-size:15px}#liveBottomTime{font-size:16px;font-weight:bold;background:red;padding:6px 12px;border-radius:20px}
        #camLoopSwitch{display:none;position:fixed;top:12px;left:50%;transform:translateX(-50%);z-index:31;background:rgba(0,0,0,.75);border:1px solid #555;border-radius:22px;padding:4px;gap:4px}
        #camLoopSwitch button{border:0;border-radius:18px;padding:8px 14px;font-weight:bold;font-size:12px;background:#333;color:#ccc}
        #camLoopSwitch button.on{background:#fff;color:#000}
        #introFull{display:none;position:fixed;inset:0;background:#000;z-index:95;align-items:center;justify-content:center;flex-direction:column;text-align:center;padding:20px}
        #introFull h1{font-size:36px;color:gold}#introFull p{font-size:18px;margin-top:10px}
        body.live-mode{overflow:hidden !important}
        body.live-mode .top,body.live-mode .center,body.live-mode .tabs,body.live-mode #studioPage,body.live-mode #studioPicker,body.live-mode #quickPanel{display:none !important}
        body.live-mode #p4{padding:0 !important;position:fixed !important;inset:0 !important;background:transparent !important}
        body.live-mode #liveBadge{display:block !important;top:12px !important;left:12px !important;font-size:14px !important;padding:8px 12px !important}
        body.live-mode #liveBar{display:flex !important;top:12px !important;right:12px !important}
        body.live-mode #liveBottomBar{display:none !important}
        body.live-mode #camLoopSwitch{display:flex !important}
        .drag{position:fixed;z-index:25;touch-action:none;cursor:move;user-select:none}.drag.selected{outline:2px dashed gold}
        .removeX{display:none !important;position:absolute;top:-14px;right:-14px;width:34px;height:34px;background:red;color:#fff;border-radius:50%;align-items:center;justify-content:center;font-size:18px;font-weight:bold;z-index:999;pointer-events:auto;touch-action:none;box-shadow:0 0 0 2px #fff}
        .drag.selected .removeX{display:flex !important}
        @keyframes scrollX{0%{transform:translateX(0)}100%{transform:translateX(-50%)}}
        @keyframes slideIn{from{transform:translateX(-100%);opacity:0}to{transform:translateX(0);opacity:1}}
        @keyframes shake{0%,100%{transform:translateX(0)}25%{transform:translateX(-4px)}75%{transform:translateX(4px)}}
        .scrollInner{display:inline-block;white-space:nowrap;animation:scrollX 15s linear infinite}
        .smallBtn{padding:12px 16px;border-radius:20px;border:0;font-weight:bold;margin:6px 2px;font-size:14px}
        .onScreenItem{background:#222;border:1px solid #00ff88;border-radius:10px;padding:12px;margin:8px 0;display:flex;justify-content:space-between;align-items:center;gap:8px}
        .linkBtn{background:transparent;color:#8ab4f8;border:0;text-decoration:underline;font-size:14px;padding:8px;width:100%}
        .jstvRow{display:flex;align-items:flex-start;gap:12px;padding:14px 0;border-bottom:1px solid #eee}
        .jstvIcon{width:44px;height:44px;min-width:44px;border-radius:10px;background:#f2f2f2;display:flex;align-items:center;justify-content:center;font-size:22px}
        .keyGroup{background:#111;border:2px solid #333;border-radius:14px;padding:12px;margin:10px 0}
        .keyRow{display:flex;gap:8px;align-items:center;margin-top:8px}
        .keyRow input{flex:1}.keyRow button{white-space:nowrap}
        .commentItem{background:#1a1a1a;border-radius:12px;padding:12px;margin:10px 0}.commentReply{background:#222;border-radius:8px;padding:8px;margin:6px 0}
        </style></head><body>
        <div id="p1" class="page show"><div class="logo" onclick="devTap()">JSTV</div><h1 style="text-align:center">JSTV</h1><p style="text-align:center;color:#aaa">Jehovah Shalom TV<br>Broadcast Studio</p><button class="btn" onclick="goToPermissions()">START</button></div>
        <div id="p2" class="page"><div style="text-align:center;padding:20px 10px 10px"><div style="width:64px;height:64px;background:gold;border-radius:50%;margin:0 auto 12px;display:flex;align-items:center;justify-content:center;font-weight:bold;color:#000;font-size:18px">JSTV</div><h2 style="font-size:22px;color:#111">Please grant the following<br>permission to use JSTV app.</h2></div><div class="jstvRow"><div class="jstvIcon">📷</div><div><b style="color:#111">1. Camera (Required)</b><p style="color:#666;font-size:13px">Permission required for live streaming.</p></div></div><div class="jstvRow"><div class="jstvIcon">🎤</div><div><b style="color:#111">2. Microphone (Required)</b><p style="color:#666;font-size:13px">Permission required for voice recording.</p></div></div><div class="jstvRow"><div class="jstvIcon">🔔</div><div><b style="color:#111">3. Notifications</b><p style="color:#666;font-size:13px">Permission required for Live Streaming info.</p></div></div><div style="padding:20px 0"><button class="btn" style="background:#111;color:#fff" onclick="requestJstvPermissions()">OK</button></div></div>
        <div id="p3" class="page"><div style="text-align:center"><div onclick="devTap()" style="width:56px;height:56px;background:gold;border-radius:50%;margin:0 auto 10px;display:flex;align-items:center;justify-content:center;font-weight:bold;color:#000">JSTV</div><h1>JSTV Live Studio</h1></div><input id="authName" placeholder="Your Name (for Sign Up)"><input id="authEmail" placeholder="Email - e.g. you@gmail.com"><div style="display:flex;gap:6px"><input id="authPass" type="password" placeholder="Password - 6+ characters" style="flex:1"><button class="smallBtn" style="background:#333;color:#fff" onclick="togglePass()">👁</button></div><button class="btn btn-green" onclick="emailAuth('signup')">Sign Up with Email</button><button class="btn btn-blue" onclick="emailAuth('signin')">Sign In with Email</button><button class="linkBtn" onclick="forgotPassword()">Forgot Password? Send Reset Link</button><hr><h3 style="text-align:center">Stream Key Users</h3><p style="color:#aaa;text-align:center">No Google? Use phone number + PIN, then add your Stream Key in Studio. Same Pro/Premium prices.</p><input id="authPhone" type="tel" placeholder="Phone number - e.g. 0712345678"><input id="authPin" type="password" inputmode="numeric" placeholder="Create PIN - 4+ numbers"><button class="btn" style="background:gold;color:#000" onclick="phoneAuth('signup')">Create Phone Account</button><button class="btn btn-dark" onclick="phoneAuth('signin')">Login with Phone + PIN</button><p id="loginStatus" style="color:#aaa;text-align:center">Not signed in - Login required</p><button class="btn btn-blue" onclick="enterStudio()">Enter Studio</button></div>
        <div id="p4" class="page" style="padding:0"><div id="liveBadge">● LIVE 00:00</div><div id="camLoopSwitch"><button id="btnCamMode" class="on" onclick="setLiveMode('camera')">📷 Camera</button><button id="btnLoopMode" onclick="setLiveMode('loop')">🔁 Loop</button></div><div id="liveBar"><button id="pauseBtn" onclick="togglePauseLive()" style="background:#FFD700;color:#000">⏸ PAUSE</button><button id="fileLiveBtn" onclick="switchToFileLive()" style="background:#fff;color:#000">📁 FILE</button><button id="endBtn" onclick="endLive()">END ✕</button></div><div id="pauseBanner" style="display:none;position:fixed;top:50px;left:50%;transform:translateX(-50%);background:#FFD700;color:#000;padding:10px 18px;border-radius:20px;font-weight:bold;z-index:35">⏸ PAUSED - Tap ▶ RESUME</div><div id="liveBottomBar"><b>● LIVE - JSTV</b><span id="liveBottomTime">00:00</span><b id="liveBottomDest">—</b></div>
        <div class="top"><div style="display:flex;gap:10px"><div class="icon" onclick="openQuick()">...</div><div class="icon" onclick="flip()">FLIP</div></div><div></div></div>
        <div id="ovLogo" class="drag" style="display:none;top:86px;left:16px;background:gold;color:#000;font-weight:bold;padding:8px 12px;border-radius:50%;width:56px;height:56px;align-items:center;justify-content:center;text-align:center;font-size:11px"><span class="removeX" data-remove="ovLogo">✕</span><span id="ovLogoInner">JSTV</span><img id="ovLogoImg" style="display:none;width:100%;height:100%;object-fit:cover;border-radius:50%"></div>
        <div id="ovTitle" class="drag" style="display:none;top:170px;left:16px;background:rgba(0,0,0,.75);border-left:4px solid gold;padding:10px 14px;border-radius:8px"><span class="removeX" data-remove="ovTitle">✕</span><b id="ovTitleText" contenteditable="true" style="font-size:18px">Mtume Kevin Liyayi</b><br><span id="ovTitleSub" contenteditable="true" style="color:gold;font-size:13px">Jehovah Shalom TV</span></div>
        <div id="ovHeading" class="drag" style="display:none;top:300px;left:50%;transform:translateX(-50%);background:rgba(0,0,0,.7);padding:10px 16px;border-radius:8px;text-align:center"><span class="removeX" data-remove="ovHeading">✕</span><b id="ovHeadingText" contenteditable="true" style="font-size:20px">SUNDAY SERVICE LIVE</b></div>
        <div id="ovScroll" class="drag" style="display:none;bottom:200px;left:0;width:100%;background:rgba(0,0,0,.7);padding:8px;overflow:hidden"><span class="removeX" data-remove="ovScroll">✕</span><div class="scrollInner" id="ovScrollText" contenteditable="true" style="font-size:15px">📖 Jehovah Shalom - The Lord is Peace - Judges 6:24 - Welcome to JSTV Live - </div></div>
        <div id="ovFile" class="drag" style="display:none;top:430px;left:50%;transform:translateX(-50%);background:#222;padding:10px;border-radius:12px;text-align:center"><span class="removeX" data-remove="ovFile">✕</span><div id="ovFileText">📁 File Overlay</div><video id="ovVideo" style="display:none;width:200px;border-radius:10px" loop muted playsinline></video><img id="ovImage" style="display:none;width:200px;border-radius:10px"></div>
        <div id="ovWidget" class="drag" style="display:none;top:380px;left:50%;transform:translateX(-50%);text-align:center;padding:14px"><span class="removeX" data-remove="ovWidget">✕</span><div id="ovWidgetInner" style="font-size:28px;font-weight:bold">SUNDAY SERVICE LIVE</div><div id="ovWidgetSub" style="font-size:14px;color:gold">Jehovah Shalom TV</div></div>
        <div id="ovSaver" class="drag" style="display:none;top:0;left:0;width:100%;height:100%;background:#000;align-items:center;justify-content:center;flex-direction:column;text-align:center;z-index:26"><span class="removeX" data-remove="ovSaver">✕</span><h1 id="ovSaverTitle" style="font-size:36px">BE RIGHT BACK</h1><p id="ovSaverSub" style="color:#aaa;margin-top:10px">JSTV Live - Please wait</p></div>
        <div id="ovClock" class="drag" style="display:none;top:86px;right:14px;background:rgba(0,0,0,.7);padding:10px 14px;border-radius:10px;text-align:center"><span class="removeX" data-remove="ovClock">✕</span><div id="ovClockInner" style="font-size:22px;font-weight:bold">00:00:00</div><div style="font-size:11px;color:#aaa">JSTV LIVE TIME</div></div>
        <div id="ovLocation" class="drag" style="display:none;top:150px;left:14px;background:rgba(0,0,0,.7);padding:8px 12px;border-radius:20px"><span class="removeX" data-remove="ovLocation">✕</span><span id="ovLocationInner" style="font-size:14px">📍 Mombasa, Kenya • ● LIVE</span></div>
        <div class="center"><div class="icon" onclick="openStudio()">STUDIO</div><button class="ready" id="mainBtn" onclick="mainAction()">Ready</button><div class="icon" onclick="openOneStudio()"><span style="background:#1877F2;color:#fff;border-radius:50%;padding:2px 7px;font-weight:bold">f</span> <span style="background:#FF0000;color:#fff;border-radius:6px;padding:2px 6px">▶</span></div></div>
        <div class="tabs"><button onclick="openLiveTab()" id="tabLive" class="on">LIVE</button><button onclick="openStudioTab()">STUDIO</button><button onclick="openComments()">💬 COMMENTS</button></div></div>
        <div id="introFull"><div style="font-size:60px">✝️</div><h1 id="introFullTitle">JSTV LIVE</h1><p id="introFullSub">Jehovah Shalom - The Lord is Peace</p><video id="introFullVideo" style="display:none;width:90%;max-width:400px" autoplay muted playsinline></video><img id="introFullImg" style="display:none;width:90%;max-width:400px"></div>
        <div id="introPage" class="overlay2"><h2>🎬 Intro</h2><div class="card"><b>Intro Title</b><input id="introTitle" value="JSTV LIVE"><b>Intro Subtitle</b><input id="introSub" value="Jehovah Shalom - The Lord is Peace - Judges 6:24"><b>Intro Video / Image</b><input type="file" accept="image/*,video/*" onchange="loadIntroFile(this)"><label><input type="checkbox" id="introEnabled" checked style="width:auto"> Play Intro when LIVE starts</label></div><button class="btn btn-green" onclick="saveIntroAndContinue()">✅ Save Intro - Continue</button><button class="btn btn-dark" onclick="skipIntro()">Skip Intro - Go Live Direct</button></div>
        <div id="devLoginPage" class="overlay2" style="z-index:90"><h2>Developer Only</h2><p style="color:#aaa">Enter Developer PIN</p><input id="devPin" type="password" placeholder="Developer PIN"><button class="btn btn-dark" onclick="document.getElementById('devLoginPage').style.display='none'">Cancel</button></div>
        <div id="devPanel" class="overlay2" style="z-index:90"><h2>🛡 Developer Panel</h2><p style="color:#00ff88">Admin: liyayikevin52@gmail.com</p><div class="card"><b>💰 Prices & Offer</b><label>Pro KES/month</label><input id="cfgPro" type="number" value="499"><label>Premium KES/month</label><input id="cfgPrem" type="number" value="999"><label>Offer % OFF</label><input id="cfgPercent" type="number" value="0"><label>Offer text</label><input id="cfgOffer" placeholder="Christmas Offer"><label>Announcement to all</label><input id="cfgAnn" placeholder="Message to streamers"><button class="btn" style="background:#00aa55;color:#fff" onclick="saveConfig()">SAVE PRICES / OFFER</button></div><div class="card"><b>⏳ Pending Payments</b><div id="adminPayments">Loading...</div></div><div class="card"><b>👥 Streamers</b><div id="adminUsers">Loading...</div></div><button class="btn btn-dark" onclick="Android.adminLoadAll()">Refresh Panel</button><button class="btn btn-dark" onclick="document.getElementById('devPanel').style.display='none'">Close</button></div>
        <div id="quickPanel" class="overlay"><h2>Quick Settings</h2><p id="quickUser" onclick="devTap()">CEO KEVIN</p><button class="btn" style="background:gold;color:#000" onclick="openSub()">👑 MY SUBSCRIPTION / UPGRADE</button><h3>Live History (This Phone Only)</h3><div id="historyListQuick"></div><button class="btn" style="background:red;color:#fff" onclick="signOut()">Sign Out - JSTV</button><button class="btn" onclick="document.getElementById('quickPanel').style.display='none'">Close</button></div>
        <div id="subPanel" class="overlay2" style="z-index:85"><h2>👑 JSTV Subscription</h2><p id="myPlanTxt" style="color:#00ff88">Plan: Free</p><p id="annTxt" style="color:yellow"></p><p id="offerTxt" style="color:#ff66aa;font-weight:bold"></p><div class="card"><b>FREE - KES 0</b><br>1 destination, 720p</div><div class="card"><b>PRO - KES <span id="proPriceTxt">499</span>/month</b><br>YouTube + Facebook together, overlay, scrolling text<br><button class="btn" style="background:#00aa55;color:#fff" onclick="choosePlan('pro')">CHOOSE PRO</button></div><div class="card"><b>PREMIUM - KES <span id="premPriceTxt">999</span>/month</b><br>All Pro features, priority support<br><button class="btn" style="background:gold;color:#000" onclick="choosePlan('premium')">CHOOSE PREMIUM</button></div><div class="card"><b>📱 Pay with M-Pesa</b><br>Paybill: <b>516600</b><br>Account: <b>5600935001</b><br>Selected: <b id="selPlanTxt">None</b> Amount: <b id="selAmtTxt">0</b><input id="payPhone" placeholder="M-Pesa phone 07..."><input id="payCode" placeholder="M-Pesa transaction code e.g. QK12ABC345"><button class="btn" style="background:green;color:#fff" onclick="sendPayment()">I HAVE PAID - SEND FOR APPROVAL</button></div><button class="btn btn-dark" onclick="document.getElementById('subPanel').style.display='none'">Close</button></div>
        <div id="commentsPage" class="overlay2" style="background:#000;padding:0"><div class="stickyBar" style="padding:12px"><button class="smallBtn" style="background:gold;color:#000;flex:1" onclick="closeComments()">⬅ BACK TO LIVE</button></div><div style="padding:0 16px 16px"><h2>💬 Comments</h2><p style="color:#aaa;font-size:14px">Real comments are only in Facebook / YouTube in Chrome. Tap below to open them.</p><button class="btn btn-blue" onclick="tapPlatform('fb')">Open Facebook - See Real Comments</button><button class="btn" style="background:red;color:#fff" onclick="tapPlatform('yt')">Open YouTube - See Real Comments</button></div></div>
        <div id="studioPage" class="overlay"><div class="stickyBar"><button class="smallBtn" style="background:gold;color:#000;flex:1" onclick="closeStudio()">⬅ BACK TO LIVE CAMERA</button></div><h2>CEO KEVIN</h2>
        <div class="card" style="border:2px solid #00ff88"><h3>📺 ON SCREEN NOW</h3><div id="onScreenList"></div><button class="btn btn-dark" id="removeAllBtn" style="display:none" onclick="clearAllOverlays()">Remove ALL</button></div>
        <div class="card"><b>🎬 INTRO</b><input id="editIntroTitle" value="JSTV LIVE" oninput="document.getElementById('introTitle').value=this.value"><input type="file" accept="image/*,video/*" onchange="loadIntroFile(this)"><button class="btn btn-green" onclick="openIntroPage()">+ ADD / EDIT INTRO</button></div>
        <div class="card"><b>🔁 LOOP FILE</b><input type="file" accept="video/*,image/*" onchange="loadLoopFile(this)"><p id="loopChosenLabel" style="color:#aaa">No Loop file yet</p><button class="btn btn-dark" id="previewLoopBtn" style="display:none" onclick="previewLoop()">Show Loop File</button></div>
        <div class="card" style="border:2px solid gold"><h3>✨ WIDGETS - JSTV</h3><label><input type="checkbox" id="hideAfterMotion" style="width:auto"> Hide after motion is complete</label><input id="widgetText" value="SUNDAY SERVICE LIVE"><input id="widgetSub" value="Jehovah Shalom TV - Mombasa"><div style="display:flex;gap:6px;flex-wrap:wrap"><button class="smallBtn" style="background:#FFD700;color:#000" onclick="showWidgetTab('title')">TITLE</button><button class="smallBtn" style="background:#333;color:#fff" onclick="showWidgetTab('saver')">SCREEN SAVER</button><button class="smallBtn" style="background:#333;color:#fff" onclick="showWidgetTab('clock')">CLOCK/TIMER</button><button class="smallBtn" style="background:#333;color:#fff" onclick="showWidgetTab('social')">SOCIAL</button><button class="smallBtn" style="background:#333;color:#fff" onclick="showWidgetTab('caption')">CAPTION</button><button class="smallBtn" style="background:#333;color:#fff" onclick="showWidgetTab('sticker')">STICKER</button><button class="smallBtn" style="background:#333;color:#fff" onclick="showWidgetTab('location')">📍 LOCATION</button></div><div id="widgetGrid" style="display:grid;grid-template-columns:1fr 1fr;gap:10px;margin-top:12px"></div><button class="btn btn-green" onclick="addWidgetToScreen()">+ ADD WIDGET TO SCREEN</button><button class="btn btn-dark" onclick="removeFromScreen('ovWidget');removeFromScreen('ovSaver');removeFromScreen('ovClock')">Remove Widget</button></div>
        <div class="card"><b>1. LOGO</b><input id="editLogoText" value="JSTV" oninput="setLogoText(this.value)"><input type="file" accept="image/*" onchange="loadLogoFile(this)"><input type="range" min="10" max="100" value="56" oninput="setOvSize('ovLogo',this.value)"><button class="btn btn-green" onclick="addToScreen('ovLogo')">+ ADD TO SCREEN</button><button class="btn btn-dark" id="removeLogoBtn" style="display:none" onclick="removeFromScreen('ovLogo')">Remove</button></div>
        <div class="card"><b>2. TITLE</b><input id="editTitleText" value="Mtume Kevin Liyayi" oninput="document.getElementById('ovTitleText').innerText=this.value;syncOverlay()"><input id="editTitleSub" value="Jehovah Shalom TV" oninput="document.getElementById('ovTitleSub').innerText=this.value;syncOverlay()"><button class="btn btn-green" onclick="addToScreen('ovTitle')">+ ADD TO SCREEN</button><button class="btn btn-dark" id="removeTitleBtn" style="display:none" onclick="removeFromScreen('ovTitle')">Remove</button></div>
        <div class="card"><b>3. HEADING</b><input id="editHeadingText" value="SUNDAY SERVICE LIVE" oninput="document.getElementById('ovHeadingText').innerText=this.value;syncOverlay()"><button class="btn btn-green" onclick="addToScreen('ovHeading')">+ ADD TO SCREEN</button><button class="btn btn-dark" id="removeHeadingBtn" style="display:none" onclick="removeFromScreen('ovHeading')">Remove</button></div>
        <div class="card"><b>4. SCROLLING TEXT</b><input id="editScrollText" value="📖 Jehovah Shalom - The Lord is Peace - Judges 6:24 - Welcome to JSTV Live -" oninput="syncOverlay()"><button class="btn btn-green" onclick="addScrollToScreen()">+ ADD TO SCREEN</button><button class="btn btn-dark" id="removeScrollBtn" style="display:none" onclick="removeFromScreen('ovScroll')">Remove</button></div>
        <div class="card"><b>5. FILES & LOOP</b><input type="file" accept="image/*,video/*" onchange="loadFile(this)"><p id="fileChosenLabel" style="color:#aaa">No file chosen yet</p><div id="fileList"></div><button class="btn btn-dark" id="playFileBtn" style="display:none" onclick="playFile()">▶ Play File</button><button class="btn btn-green" id="addFileBtn" style="display:none" onclick="addToScreen('ovFile')">+ ADD TO SCREEN</button><button class="btn btn-dark" id="removeFileBtn" style="display:none" onclick="removeFromScreen('ovFile')">Remove</button></div>
        <div class="stickyBottom"><button class="btn btn-green" onclick="closeStudio()">✅ DONE - BACK TO LIVE</button></div></div>
        <div id="studioPicker" class="overlay2"><div class="stickyBar"><button class="smallBtn" style="background:gold;color:#000;flex:1" onclick="closeOneStudio()">⬅ BACK TO LIVE</button></div><h2 style="text-align:center">Welcome!</h2><p style="text-align:center;color:#ccc">Broadcast on the platform you want.</p><div style="display:grid;grid-template-columns:1fr 1fr;gap:10px;margin:14px 0"><div onclick="jstvLoginFb()" style="background:#2a2a2a;border-radius:14px;padding:18px 6px;text-align:center"><div style="width:52px;height:52px;margin:auto;background:#1877F2;border-radius:50%;display:flex;align-items:center;justify-content:center;font-size:34px;font-weight:bold;color:#fff">f</div><p>Facebook</p></div><div onclick="jstvLoginYt()" style="background:#2a2a2a;border-radius:14px;padding:18px 6px;text-align:center"><div style="width:52px;height:52px;margin:auto;background:#FF0000;border-radius:14px;display:flex;align-items:center;justify-content:center;font-size:26px;color:#fff">▶</div><p>YouTube</p></div></div><p style="color:#00ff88">Tick 1 or 2 below, login with YOUR account, GO LIVE</p>
        <div class="card" style="border:2px solid #FFD700"><b>☑️ 1. TICK WHERE YOU WANT TO GO LIVE</b>
        <label style="display:flex;align-items:center;gap:12px;background:#222;border-radius:12px;padding:14px;margin:10px 0;font-weight:bold"><input type="checkbox" id="chkFb" style="width:28px;height:28px" onchange="setTick('fb',this.checked)"><span style="width:36px;height:36px;background:#1877F2;border-radius:50%;display:flex;align-items:center;justify-content:center">f</span> Facebook <span id="chkFbState" style="margin-left:auto;color:#aaa;font-size:13px">Not ticked</span></label>
        <label style="display:flex;align-items:center;gap:12px;background:#222;border-radius:12px;padding:14px;margin:10px 0;font-weight:bold"><input type="checkbox" id="chkYt" style="width:28px;height:28px" onchange="setTick('yt',this.checked)"><span style="width:36px;height:36px;background:#FF0000;border-radius:12px;display:flex;align-items:center;justify-content:center">▶</span> YouTube <span id="chkYtState" style="margin-left:auto;color:#aaa;font-size:13px">Not ticked</span></label>
        <div class="card" style="border:2px solid #1877F2"><b>📘 2. FACEBOOK - DIRECT</b><p id="fbJstvState" style="color:#aaa;font-size:13px">Not added - Login with YOUR Facebook</p><button class="btn" style="background:#1877F2;color:#fff" onclick="jstvLoginFb()">+ ADD FACEBOOK - LOGIN WITH YOUR ACCOUNT</button><p style="color:#aaa;text-align:center">OR paste Stream Key:</p><input id="fbKeyPaste" placeholder="Paste Facebook Stream Key here" oninput="pasteKey('fb',this.value)"></div>
        <div class="card" style="border:2px solid #FF0000"><b>▶️ 3. YOUTUBE - DIRECT</b><p id="ytJstvState" style="color:#aaa;font-size:13px">Not added - Login with YOUR Google</p><button class="btn" style="background:#FF0000;color:#fff" onclick="jstvLoginYt()">+ ADD YOUTUBE - LOGIN WITH YOUR GOOGLE</button><p style="color:#aaa;text-align:center">OR paste Stream Key:</p><input id="ytKeyPaste" placeholder="Paste YouTube Stream Key here" oninput="pasteKey('yt',this.value)"></div>
        <input id="fbKeyInput" style="display:none"><input id="ytKeyInput" style="display:none">
        <button class="big" onclick="startFromOneStudio()">START LIVE - JSTV DIRECT</button><button class="btn btn-dark" onclick="closeOneStudio()">Cancel</button></div>
        <script>
        window.onerror=function(m){try{if(window.Android)Android.onJsError(String(m))}catch(e){}return false};
        let loggedInEmail='';let pendingPlatform='';let platformAdded={fb:false,yt:false};let platformTicked={fb:false,yt:false};let devTaps=0;let liveTimerInt=null;let liveSecs=0;let introUrl='';let introIsVideo=false;let loopUrl='';let loopIsVideo=false;let currentLiveMode='camera';let introEnabled=true;
        let uploadedFiles=[];let setupShown=false;
        function escHtml(s){return String(s||'').replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;').replace(/'/g,'&#39;')}
        function safeGet(k){try{return localStorage.getItem(k)}catch(e){return null}}
        function safeSet(k,v){try{localStorage.setItem(k,v)}catch(e){}}
        function show(id){try{if(loggedInEmail&&(id==='p1'||id==='p2'||id==='p3')){id='p4'} if(id==='p4'&&!loggedInEmail){alert('Login to JSTV first');return} document.querySelectorAll('.page').forEach(function(p){p.classList.remove('show');p.style.display='none'});var t=document.getElementById(id);if(t){t.classList.add('show');t.style.display='block'}window.scrollTo(0,0);if(id==='p4'){showDefaultSetup()}}catch(e){if(window.Android)Android.onJsError('show:'+e.message)}}
        function goToPermissions(){show('p2');return false}
        function requestJstvPermissions(){if(window.Android)Android.requestPermissionsInOrder();show('p3')}
        function onBackFromStudio(){document.getElementById('studioPicker').style.display='block';restoreKeys();refreshPlatformUI()}
        function cleanKeyJS(k,isFb){k=(k||'').trim().replace(/\s/g,'');if(k.indexOf('://')>=0){if(k.indexOf('/rtmp/')>=0)k=k.split('/rtmp/').pop();else if(k.indexOf('/live2/')>=0)k=k.split('/live2/').pop();else k=k.split('/').pop()}if(!isFb&&k.indexOf('?')>=0)k=k.split('?')[0];return k.replace(/["']/g,'')}
        function setPlatformKeyFromStudio(p,k){var np=(p==='fb'||p==='facebook')?'fb':'yt';var ck=cleanKeyJS(k,np==='fb');if(np==='fb'){document.getElementById('fbKeyInput').value=ck}else{document.getElementById('ytKeyInput').value=ck}platformAdded[np]=true;platformTicked[np]=true;refreshPlatformUI();syncTickBoxes()} function pasteKey(p,v){var ck=cleanKeyJS(v,p==='fb');if(p==='fb'){document.getElementById('fbKeyInput').value=ck;document.getElementById('fbJstvState').innerText=ck?'Stream Key pasted - Ready':'Not added';document.getElementById('fbJstvState').style.color=ck?'#00ff88':'#aaa'}else{document.getElementById('ytKeyInput').value=ck;document.getElementById('ytJstvState').innerText=ck?'Stream Key pasted - Ready':'Not added';document.getElementById('ytJstvState').style.color=ck?'#00ff88':'#aaa'}platformAdded[p]=!!ck;platformTicked[p]=!!ck;refreshPlatformUI();syncTickBoxes()}
        function togglePass(){let el=document.getElementById('authPass');el.type=el.type==='password'?'text':'password'}
        function emailAuth(m){let n=document.getElementById('authName').value.trim();let e=document.getElementById('authEmail').value.trim();let p=document.getElementById('authPass').value;if(window.Android)Android.emailAuth(m,n,e,p)}
        function forgotPassword(){let e=document.getElementById('authEmail').value.trim();if(window.Android)Android.forgotPassword(e)}
        function signOut(){if(window.Android)Android.signOut()}
        function onLoggedOut(){loggedInEmail='';document.getElementById('loginStatus').innerText='Signed out - Login required';document.getElementById('quickUser').innerText='User: Not signed in';show('p3')}
        function enterStudio(){if(!loggedInEmail){alert('Login to JSTV first');return}show('p4')} function phoneAuth(mode){let ph=document.getElementById('authPhone').value.replace(/[^0-9]/g,'');let pin=document.getElementById('authPin').value.trim();if(ph.indexOf('0')===0)ph='254'+ph.substring(1);if(ph.length<12){alert('Enter valid phone number');return}if(pin.length<4){alert('PIN must be 4+ numbers');return}Android.emailAuth(mode,ph,'p'+ph+'@jstv.live','JSTV'+pin)}
        function onGoogleLogin(n,e,m,nu,b){if(b==='true'){loggedInEmail='';document.getElementById('loginStatus').innerText='No account found - Please Sign Up first';return}loggedInEmail=e;document.getElementById('loginStatus').innerText='Welcome '+n;document.getElementById('quickUser').innerText='CEO KEVIN';show('p4');if(e.indexOf('@jstv.live')>=0){setTimeout(function(){openOneStudio();alert('Paste your Facebook or YouTube Stream Key below, then START LIVE')},600)}}
        function flip(){if(window.Android)Android.flipCamera()}
        function openLiveTab(){document.getElementById('studioPicker').style.display='none';document.getElementById('studioPage').style.display='none';document.getElementById('tabLive').classList.add('on')}
        function openStudioTab(){updateOnScreenList();document.getElementById('studioPage').style.display='block'}
        function devTap(){devTaps++;if(devTaps>=5){devTaps=0;if((loggedInEmail||'').toLowerCase()!=='liyayikevin52@gmail.com'){return}document.getElementById('quickPanel').style.display='none';document.getElementById('devPanel').style.display='block';Android.adminLoadAll();return}setTimeout(function(){devTaps=0},5000)}
        function saveConfig(){Android.adminSaveConfig(parseInt(document.getElementById('cfgPro').value)||499,parseInt(document.getElementById('cfgPrem').value)||999,document.getElementById('cfgOffer').value,parseInt(document.getElementById('cfgPercent').value)||0,document.getElementById('cfgAnn').value)}
        function onAdminData(s){let d=JSON.parse(s);document.getElementById('cfgPro').value=d.proPrice;document.getElementById('cfgPrem').value=d.premPrice;document.getElementById('cfgPercent').value=d.offerPercent;document.getElementById('cfgOffer').value=d.offerText;document.getElementById('cfgAnn').value=d.announcement;let p=document.getElementById('adminPayments');p.innerHTML=d.payments.length?d.payments.map(function(x){return '<div class="card"><b>'+escHtml(x.email)+'</b><br>'+escHtml(x.plan)+' - KES '+x.amount+'<br>Code: <b>'+escHtml(x.code)+'</b> Phone: '+escHtml(x.phone)+'<br><button class="btn" style="background:green;color:#fff" onclick="Android.adminApprove(\''+x.id+'\',\''+x.uid+'\',\''+x.plan+'\',30)">✅ APPROVE 30 DAYS</button><button class="btn" style="background:red;color:#fff" onclick="Android.adminReject(\''+x.id+'\')">❌ REJECT</button></div>'}).join(''):'<p style="color:#aaa">No pending payments</p>';let u=document.getElementById('adminUsers');u.innerHTML=d.users.length?d.users.map(function(x){let exp=x.expiry?new Date(x.expiry).toLocaleDateString():'-';return '<div class="card"><b>'+escHtml(x.name||x.email)+'</b><br>'+escHtml(x.email)+'<br>Plan: <b>'+escHtml(x.plan)+'</b> Expiry: '+exp+(x.banned?' <span style="color:red">BANNED</span>':'')+'<br><button class="smallBtn" onclick="Android.adminSetUser(\''+x.uid+'\',\'pro\',30,false)">PRO 30d</button> <button class="smallBtn" onclick="Android.adminSetUser(\''+x.uid+'\',\'premium\',30,false)">PREMIUM 30d</button> <button class="smallBtn" onclick="Android.adminSetUser(\''+x.uid+'\',\'free\',0,false)">FREE</button> <button class="smallBtn" style="background:red;color:#fff" onclick="Android.adminSetUser(\''+x.uid+'\',\''+x.plan+'\',0,'+(!x.banned)+')">'+(x.banned?'UNBAN':'BAN')+'</button></div>'}).join(''):'<p style="color:#aaa">No streamers yet</p>'}
        let myPlan='free',myExpiry=0,myBanned=false,selPlan='',selAmt=0,cfgData={proPrice:499,premPrice:999,offerPercent:0};
        function onMyPlan(p,exp,b){myPlan=p;myExpiry=exp;myBanned=b;if(b){alert('Your JSTV account is suspended. Contact developer.')}let active=(p!=='free'&&exp>Date.now());document.getElementById('myPlanTxt').innerText='Plan: '+(active?p.toUpperCase()+' until '+new Date(exp).toLocaleDateString():'FREE');try{Android.loadConfig()}catch(e){}}
        function openSub(){document.getElementById('quickPanel').style.display='none';document.getElementById('subPanel').style.display='block';Android.loadConfig()}
        function onConfig(s){cfgData=JSON.parse(s);let off=cfgData.offerPercent||0;document.getElementById('proPriceTxt').innerText=Math.round(cfgData.proPrice*(100-off)/100);document.getElementById('premPriceTxt').innerText=Math.round(cfgData.premPrice*(100-off)/100);document.getElementById('offerTxt').innerText=off?('🎉 '+cfgData.offerText+' '+off+'% OFF'):'';document.getElementById('annTxt').innerText=cfgData.announcement||''}
        function choosePlan(p){selPlan=p;let base=p==='pro'?cfgData.proPrice:cfgData.premPrice;selAmt=Math.round(base*(100-(cfgData.offerPercent||0))/100);document.getElementById('selPlanTxt').innerText=p.toUpperCase();document.getElementById('selAmtTxt').innerText='KES '+selAmt;alert('Pay KES '+selAmt+' to Paybill 516600 Account 5600935001, then enter M-Pesa code below')}
        function sendPayment(){if(!selPlan){alert('Choose Pro or Premium first');return}let code=document.getElementById('payCode').value.trim();let phone=document.getElementById('payPhone').value.trim();if(code.length<8){alert('Enter valid M-Pesa code');return}Android.submitPayment(selPlan,selAmt,code,phone)}
        function onPaymentSent(){alert('Sent! Developer will approve and unlock your plan.');document.getElementById('subPanel').style.display='none'}
        function isPaid(){return myPlan!=='free'&&myExpiry>Date.now()&&!myBanned}
        function devRefreshHistory(){let h=[];try{h=JSON.parse(safeGet('jstv_history')||'[]')}catch(e){}let el=document.getElementById('devHistoryList');el.innerHTML=h.length?h.map(x=>'<div class="card"><b>'+escHtml(x.date)+'</b><br>'+escHtml(x.dests)+' - '+x.mins+' min (This phone only)</div>').join(''):'<p style="color:#aaa">No lives yet on this phone.</p>'}
        let selectedOv=null;function selectOv(id){let el=document.getElementById(id);if(!el)return;document.querySelectorAll('.drag').forEach(d=>d.classList.remove('selected'));el.classList.add('selected');selectedOv=id}
        function deselectAllOv(){document.querySelectorAll('.drag').forEach(d=>d.classList.remove('selected'));selectedOv=null}
        const ovNames={'ovLogo':'Logo','ovTitle':'Title','ovHeading':'Heading','ovScroll':'Scrolling Text','ovFile':'File Overlay','ovWidget':'Widget','ovClock':'Clock','ovLocation':'Location','ovSaver':'Screen Saver'};
        function showDefaultSetup(){if(setupShown)return;setupShown=true;['ovLogo','ovTitle','ovHeading','ovScroll','ovClock','ovLocation','ovWidget','ovFile','ovSaver'].forEach(function(id){let el=document.getElementById(id);if(el)el.style.display='none'});updateOnScreenList();syncOverlay()}
        function setupRemoveX(){document.querySelectorAll('.removeX').forEach(function(x){let handler=function(ev){ev.preventDefault();ev.stopPropagation();ev.stopImmediatePropagation();let id=x.getAttribute('data-remove');if(id)removeFromScreen(id);return false};x.addEventListener('click',handler);x.addEventListener('touchend',handler);x.addEventListener('touchstart',function(ev){ev.stopPropagation()})});document.addEventListener('click',function(e){if(e.target.closest&&e.target.closest('.drag'))return;if(e.target.closest&&e.target.closest('button'))return;deselectAllOv()},true);document.addEventListener('touchstart',function(e){if(e.target.closest&&e.target.closest('.drag'))return;deselectAllOv()},true)}
        function syncOverlay(){if(!window.Android)return;let logo=document.getElementById('ovLogoInner').innerText;let title=document.getElementById('ovTitleText').innerText;let sub=document.getElementById('ovTitleSub').innerText;let head=document.getElementById('ovHeadingText').innerText;let scroll=document.getElementById('editScrollText').value;let showLogo=document.getElementById('ovLogo').style.display!=='none'&&document.getElementById('ovLogo').style.display!=='';let showTitle=document.getElementById('ovTitle').style.display!=='none'&&document.getElementById('ovTitle').style.display!=='';let showHead=document.getElementById('ovHeading').style.display!=='none'&&document.getElementById('ovHeading').style.display!=='';let showScroll=document.getElementById('ovScroll').style.display!=='none'&&document.getElementById('ovScroll').style.display!=='';Android.updateStreamOverlay(logo,title,sub,head,scroll,showLogo,showTitle,showHead,showScroll)}
        function addToScreen(id){let el=document.getElementById(id);if(!el)return;el.style.display=(id==='ovLogo'?'flex':(id==='ovSaver'?'flex':'block'));selectOv(id);updateOnScreenList();syncOverlay();document.getElementById('studioPage').style.display='none'}
        function closeStudio(){document.getElementById('studioPage').style.display='none';deselectAllOv()}
        function removeFromScreen(id){let el=document.getElementById(id);if(!el)return;el.style.display='none';el.classList.remove('selected');if(selectedOv===id)selectedOv=null;updateOnScreenList();syncOverlay()}
        function clearAllOverlays(){['ovLogo','ovTitle','ovHeading','ovScroll','ovFile','ovWidget','ovClock','ovLocation'].forEach(id=>{let e=document.getElementById(id);if(e)e.style.display='none'});document.getElementById('ovSaver').style.display='none';updateOnScreenList();syncOverlay()}
        function updateOnScreenList(){let list=document.getElementById('onScreenList');let on=[];for(let id in ovNames){let el=document.getElementById(id);if(el&&el.style.display!=='none'&&el.style.display!==''){on.push(id)}}let showBtn=function(id,has){let el=document.getElementById(id);if(el)el.style.display=has?'block':'none'};showBtn('removeLogoBtn',on.includes('ovLogo'));showBtn('removeTitleBtn',on.includes('ovTitle'));showBtn('removeHeadingBtn',on.includes('ovHeading'));showBtn('removeScrollBtn',on.includes('ovScroll'));showBtn('removeFileBtn',on.includes('ovFile'));showBtn('removeAllBtn',on.length>0);if(on.length===0){list.innerHTML='<p style="color:#aaa">Nothing on screen yet.</p>';return}list.innerHTML=on.map(id=>'<div class="onScreenItem"><b>'+escHtml(ovNames[id]||id)+'</b><button class="smallBtn" style="background:red;color:#fff" onclick="removeFromScreen(\''+id+'\')">Remove</button></div>').join('')}
        function setLogoText(v){document.getElementById('ovLogoInner').innerText=v;document.getElementById('ovLogoImg').style.display='none';document.getElementById('ovLogoInner').style.display='block';syncOverlay()}
        function loadLogoFile(inp){let f=inp.files[0];if(!f)return;let url=URL.createObjectURL(f);let img=document.getElementById('ovLogoImg');img.src=url;img.style.display='block';document.getElementById('ovLogoInner').style.display='none';addToScreen('ovLogo')}
        function setOvSize(id,px){let el=document.getElementById(id);el.style.width=px+'px';el.style.height=px+'px'}
        function makeLoopText(t){t=(t||'').trim();if(!t)return'';return(t+'  •  '+t+'  •  '+t+'  •  ')}
        function addScrollToScreen(){let v=document.getElementById('editScrollText').value;document.getElementById('ovScrollText').innerText=makeLoopText(v);let el=document.getElementById('ovScrollText');el.style.animation='none';void el.offsetWidth;el.style.animation='';addToScreen('ovScroll')}
        function addUploadedFile(name){uploadedFiles.push({name:name,star:false});renderFileList()}
        function renderFileList(){let el=document.getElementById('fileList');if(!el)return;if(uploadedFiles.length===0){el.innerHTML='<p style="color:#aaa">No files yet.</p>';return}el.innerHTML=uploadedFiles.map((f,i)=>{return '<div class="onScreenItem"><b>'+(f.star?'★ ':'☆ ')+escHtml(f.name)+'</b><div><button class="smallBtn" style="background:gold;color:#000" onclick="toggleStarFile('+i+')"> '+(f.star?'★':'☆')+'</button><button class="smallBtn" style="background:red;color:#fff" onclick="deleteUploadedFile('+i+')">🗑 DELETE</button></div></div>'}).join('')}
        function toggleStarFile(i){uploadedFiles[i].star=!uploadedFiles[i].star;renderFileList()}
        function deleteUploadedFile(i){if(!confirm('Delete '+uploadedFiles[i].name+' ?'))return;uploadedFiles.splice(i,1);renderFileList();if(uploadedFiles.length===0){document.getElementById('ovFile').style.display='none';try{document.getElementById('ovVideo').pause()}catch(e){}document.getElementById('ovVideo').removeAttribute('src');document.getElementById('ovVideo').load();document.getElementById('ovImage').removeAttribute('src');document.getElementById('fileChosenLabel').innerText='No file chosen yet';document.getElementById('playFileBtn').style.display='none';document.getElementById('addFileBtn').style.display='none'}alert('Deleted')}
        function loadFile(inp){let f=inp.files[0];if(!f)return;document.getElementById('fileChosenLabel').innerText='Chosen: '+f.name;document.getElementById('playFileBtn').style.display='block';document.getElementById('addFileBtn').style.display='block';let url=URL.createObjectURL(f);let vid=document.getElementById('ovVideo');let img=document.getElementById('ovImage');if(f.type.startsWith('video')){vid.src=url;vid.style.display='block';img.style.display='none';vid.play()}else{img.src=url;img.style.display='block';vid.style.display='none'}document.getElementById('ovFileText').innerText=f.name;addUploadedFile(f.name);addToScreen('ovFile')}
        function playFile(){let vid=document.getElementById('ovVideo');if(vid.src)vid.play()}
        function fmtTime(s){let m=Math.floor(s/60);let ss=s%60;return(m<10?'0'+m:m)+':'+(ss<10?'0'+ss:ss)}
        function startLiveTimer(){liveSecs=0;clearInterval(liveTimerInt);let b=document.getElementById('liveBadge');if(b)b.innerText='● LIVE 00:00';let bt=document.getElementById('liveBottomTime');if(bt)bt.innerText='00:00';liveTimerInt=setInterval(function(){liveSecs++;let t=fmtTime(liveSecs);let b=document.getElementById('liveBadge');if(b)b.innerText='● LIVE '+t;let bt=document.getElementById('liveBottomTime');if(bt)bt.innerText=t},1000)}
        function stopLiveTimer(){clearInterval(liveTimerInt);liveTimerInt=null;liveSecs=0;liveStartTime=0}
        function enterLiveMode(){document.body.classList.add('live-mode');let tb=document.querySelector('.tabs');if(tb)tb.style.display='none';document.getElementById('studioPage').style.display='none';document.getElementById('studioPicker').style.display='none';document.getElementById('ovSaver').style.display='none';syncOverlay();deselectAllOv()}
        function exitLiveMode(){document.body.classList.remove('live-mode');let tb=document.querySelector('.tabs');if(tb)tb.style.display='';document.getElementById('liveBadge').style.display='none';document.getElementById('liveBottomBar').style.display='none';document.getElementById('camLoopSwitch').style.display='none';document.getElementById('pauseBanner').style.display='none';document.getElementById('ovSaver').style.display='none';setLiveMode('camera');deselectAllOv()}
        function openIntroPage(){document.getElementById('introPage').style.display='block'}
        function loadIntroFile(inp){let f=inp.files[0];if(!f)return;introUrl=URL.createObjectURL(f);introIsVideo=f.type.startsWith('video');alert('Intro file loaded for this session only - Not saved, will be gone after restart')}
        function saveIntroAndContinue(){introEnabled=document.getElementById('introEnabled').checked;document.getElementById('introPage').style.display='none';openOneStudio()}
        function skipIntro(){introEnabled=false;document.getElementById('introPage').style.display='none';openOneStudio()}
        function playIntroThen(cb){if(!introEnabled){cb();return}let full=document.getElementById('introFull');document.getElementById('introFullTitle').innerText=document.getElementById('introTitle').value||'JSTV LIVE';document.getElementById('introFullSub').innerText=document.getElementById('introSub').value||'Jehovah Shalom - The Lord is Peace';let v=document.getElementById('introFullVideo');let im=document.getElementById('introFullImg');v.style.display='none';im.style.display='none';if(introUrl){if(introIsVideo){v.src=introUrl;v.style.display='block';v.play()}else{im.src=introUrl;im.style.display='block'}}full.style.display='flex';setTimeout(function(){full.style.display='none';try{v.pause()}catch(e){}cb()},5000)}
        function showLoopFile(){let vid=document.getElementById('ovVideo');let img=document.getElementById('ovImage');if(!loopUrl)return;if(loopIsVideo){vid.src=loopUrl;vid.style.display='block';img.style.display='none';vid.play()}else{img.src=loopUrl;img.style.display='block';vid.style.display='none'}document.getElementById('ovFileText').innerText='Loop File';document.getElementById('ovFile').style.display='block'}
        function setLiveMode(mode){currentLiveMode=mode;document.getElementById('btnCamMode').classList.toggle('on',mode==='camera');document.getElementById('btnLoopMode').classList.toggle('on',mode==='loop');if(mode==='loop'){if(!loopUrl){alert('No Loop file yet - Go to STUDIO > Loop File');setLiveMode('camera');return}document.body.classList.add('loopMode');showLoopFile();let b=document.getElementById('liveBadge');if(b&&isLive)b.innerText='● LIVE '+fmtTime(liveSecs)+' • LOOP'}else{document.body.classList.remove('loopMode');document.getElementById('ovFile').style.display='none';let b=document.getElementById('liveBadge');if(b&&isLive)b.innerText='● LIVE '+fmtTime(liveSecs)}}
        function loadLoopFile(inp){let f=inp.files[0];if(!f)return;loopUrl=URL.createObjectURL(f);loopIsVideo=f.type.startsWith('video');document.getElementById('loopChosenLabel').innerText='Loop: '+f.name;document.getElementById('previewLoopBtn').style.display='block';showLoopFile();alert('Loop file loaded for this session only - Not saved, will be gone after restart')}
        function previewLoop(){if(!loopUrl){alert('Upload Loop file first');return}showLoopFile()}
        try{document.querySelectorAll('.drag').forEach(el=>{let sx=0,sy=0,ox=0,oy=0,dragging=false;el.addEventListener('touchstart',e=>{let t=e.target;if(t&&t.classList&&t.classList.contains('removeX')){return}if(t&&t.closest&&t.closest('.removeX')){return}selectOv(el.id);dragging=true;let touch=e.touches[0];sx=touch.clientX;sy=touch.clientY;ox=el.offsetLeft;oy=el.offsetTop},{passive:true});el.addEventListener('touchmove',e=>{if(!dragging)return;let touch=e.touches[0];el.style.left=(ox+touch.clientX-sx)+'px';el.style.top=(oy+touch.clientY-sy)+'px';el.style.bottom='auto';el.style.transform='none'},{passive:true});el.addEventListener('touchend',()=>{dragging=false})})}catch(e){}
        let isLive=false,liveStartTime=0,liveDests=[];let isPaused=false;
        function togglePauseLive(){if(!isLive){alert('Start LIVE first');return}if(!isPaused){isPaused=true;document.getElementById('pauseBtn').innerText='RESUME';document.getElementById('pauseBanner').style.display='block';let s=document.getElementById('ovSaver');s.style.display='flex';document.getElementById('ovSaverTitle').innerText='PAUSED - BE RIGHT BACK';document.getElementById('ovSaverSub').innerText='Jehovah Shalom TV - Please wait';document.getElementById('liveBadge').innerText='● LIVE '+fmtTime(liveSecs)+' • PAUSED';if(window.Android)Android.pauseLive();alert('PAUSED - Tap RESUME - Live does NOT end.')}else{resumeLive()}}
        function resumeLive(){isPaused=false;document.getElementById('pauseBtn').innerText='PAUSE';document.getElementById('pauseBanner').style.display='none';document.getElementById('ovSaver').style.display='none';document.getElementById('liveBadge').innerText='● LIVE '+fmtTime(liveSecs);if(window.Android)Android.resumeLive();alert('RESUMED')}
        function switchToFileLive(){if(!isLive){alert('Start LIVE first');return}if(currentLiveMode==='loop'){setLiveMode('camera');document.getElementById('fileLiveBtn').innerText='FILE';alert('Back to CAMERA - File overlay off')}else{if(!loopUrl){alert('No File yet - Go to STUDIO > LOOP FILE > Upload first');return}setLiveMode('loop');document.getElementById('fileLiveBtn').innerText='CAMERA';alert('FILE overlay shown - Camera still sends to viewers, file is a small box on screen.')}}
        function tapPlatform(which){var _n=(which==='fb'||which==='facebook')?'Facebook':'YouTube';alert('Opening '+_n+' Studio. Comments are inside '+_n+' app - JSTV does not fetch comments yet.');if(window.Android)Android.openPlatformStudio(which)}
        function setTick(which,checked){var w=(which==='fb'||which==='facebook')?'fb':'yt';platformTicked[w]=!!checked;safeSet('jstv_tick_fb',platformTicked.fb?'1':'0');safeSet('jstv_tick_yt',platformTicked.yt?'1':'0');refreshPlatformUI();syncTickBoxes()}
        function syncTickBoxes(){var fb=!!platformTicked.fb, yt=!!platformTicked.yt;var a=document.getElementById('chkFb');if(a)a.checked=fb;var b=document.getElementById('chkYt');if(b)b.checked=yt;var sFb=document.getElementById('chkFbState');if(sFb){sFb.innerText=fb?'TICKED - Will Go Live':'Not ticked';sFb.style.color=fb?'#00ff88':'#aaa'}var sYt=document.getElementById('chkYtState');if(sYt){sYt.innerText=yt?'TICKED - Will Go Live':'Not ticked';sYt.style.color=yt?'#00ff88':'#aaa'}}
        function refreshPlatformUI(){try{syncTickBoxes()}catch(e){}}
        function openOneStudio(){restoreKeys();document.getElementById('studioPicker').style.display='block';refreshPlatformUI()}
        function closeOneStudio(){document.getElementById('studioPicker').style.display='none'}
        function restoreKeys(){try{platformTicked.fb=safeGet('jstv_tick_fb')==='1';platformTicked.yt=safeGet('jstv_tick_yt')==='1';if(safeGet('jstv_jstv_fb')==='1'){platformAdded.fb=true;document.getElementById('fbJstvState').innerText='SAVED LOGIN (not tested) - '+safeGet('jstv_jstv_fb_name');document.getElementById('fbJstvState').style.color='#FFD700'}if(safeGet('jstv_jstv_yt')==='1'){platformAdded.yt=true;document.getElementById('ytJstvState').innerText='SAVED LOGIN (not tested) - '+(safeGet('jstv_jstv_yt_name')||'Name not saved - Login again');document.getElementById('ytJstvState').style.color='#FFD700'}}catch(e){}}
        function jstvLoginFb(){if(window.Android)Android.jstvLoginFb()}
        function jstvLoginYt(){if(window.Android)Android.jstvLoginYt()}
        function onJstvFbAdded(name){platformAdded.fb=true;platformTicked.fb=true;safeSet('jstv_jstv_fb','1');safeSet('jstv_jstv_fb_name',name);safeSet('jstv_tick_fb','1');document.getElementById('fbJstvState').innerText='ADDED - login saved, not streaming - '+name;document.getElementById('fbJstvState').style.color='#FFD700';refreshPlatformUI();syncTickBoxes();alert('Facebook Added: '+name)}
        function onJstvYtAdded(name){platformAdded.yt=true;platformTicked.yt=true;safeSet('jstv_jstv_yt','1');safeSet('jstv_tick_yt','1');if(name)safeSet('jstv_jstv_yt_name',name);document.getElementById('ytJstvState').innerText='ADDED - login saved, not streaming - '+(name||'Name not saved - Login again');document.getElementById('ytJstvState').style.color='#FFD700';refreshPlatformUI();syncTickBoxes();alert('YouTube Added: '+(name||'Name not saved - Login again'))}
        function onJstvFbRemoved(){platformAdded.fb=false;platformTicked.fb=false;safeSet('jstv_jstv_fb','0');safeSet('jstv_tick_fb','0');document.getElementById('fbJstvState').innerText='Not added - Login with YOUR Facebook';document.getElementById('fbJstvState').style.color='#aaa';refreshPlatformUI();syncTickBoxes();}
        function onJstvYtRemoved(){platformAdded.yt=false;platformTicked.yt=false;safeSet('jstv_jstv_yt','0');safeSet('jstv_tick_yt','0');document.getElementById('ytJstvState').innerText='Not added - Login with YOUR Google';document.getElementById('ytJstvState').style.color='#aaa';refreshPlatformUI();syncTickBoxes();}
        function startFromOneStudio(){if(!platformTicked.fb&&!platformTicked.yt){alert('Tick Facebook or YouTube first');return}if(platformTicked.fb&&!platformAdded.fb){alert('Tap + ADD FACEBOOK first - Login with YOUR Page');return}if(platformTicked.yt&&!platformAdded.yt){alert('Tap + ADD YOUTUBE first - Login with YOUR Google');return}document.getElementById('studioPicker').style.display='none';playIntroThen(function(){doStartLiveJstv()})}
        function doStartLiveJstv(){if(myBanned){alert('Account suspended. Contact developer.');return}if(platformTicked.yt&&platformTicked.fb&&!isPaid()){alert('YouTube + Facebook together is PRO. Upgrade to unlock.');openSub();return}enterLiveMode();let dests=[];if(platformTicked.yt)dests.push('YouTube');if(platformTicked.fb)dests.push('Facebook');liveDests=dests;liveStartTime=Date.now();document.getElementById('mainBtn').innerText='CONNECTING...';document.getElementById('liveBottomDest').innerText=dests.join(' • ');syncOverlay();showConnecting();let fk=platformTicked.fb?document.getElementById('fbKeyInput').value:'';let yk=platformTicked.yt?document.getElementById('ytKeyInput').value:'';if(window.Android){if(fk||yk)Android.startKeyLive(fk,yk);else Android.startJstvLive(platformTicked.fb,platformTicked.yt)}}
        function showConnecting(){document.getElementById('mainBtn').innerText='CONNECTING...'}
        function onJstvConnecting(){showConnecting()}
        function onJstvConnected(){document.getElementById('mainBtn').innerText='CONNECTING... - Waiting for server'}
        function onRealLive(){isLive=true;enterLiveMode();document.getElementById('liveBadge').style.display='block';document.getElementById('mainBtn').innerText='END LIVE';document.getElementById('liveBottomDest').innerText=liveDests.join(' • ');startLiveTimer()}
        function onLateLive(s){if(!s)return;liveDests=s.split(' • ');var e=document.getElementById('liveBottomDest');if(e)e.innerText=s;var b=document.getElementById('liveBadge');if(b)b.innerText='● LIVE '+fmtTime(liveSecs)+' • '+s}
        function onRealFailed(){isLive=false;isPaused=false;document.getElementById('pauseBtn').innerText='PAUSE';document.getElementById('pauseBanner').style.display='none';document.getElementById('ovSaver').style.display='none';document.getElementById('fileLiveBtn').innerText='FILE';exitLiveMode();stopLiveTimer();document.getElementById('mainBtn').innerText='Ready'}
        function onRealStopped(){isLive=false;isPaused=false;document.getElementById('pauseBtn').innerText='PAUSE';document.getElementById('pauseBanner').style.display='none';document.getElementById('ovSaver').style.display='none';document.getElementById('fileLiveBtn').innerText='FILE';exitLiveMode();stopLiveTimer();document.getElementById('mainBtn').innerText='Ready';saveLiveHistory(liveDests,Math.floor(liveSecs/60));alert('Live ended - Confirmed by Android. '+(liveDests.length?'Check '+liveDests.join(' + ')+'.':'No platform was live.'))}
        function mainAction(){if(isLive){endLive();return}restoreKeys();if(!platformAdded.fb&&!platformAdded.yt){if(confirm('Add platform first?\n\nNo platform added yet. Tap OK to add Facebook or YouTube.'))openOneStudio();return}openIntroPage()}
                function askIntroOrLive(name){
          var old=document.getElementById('askNext'); if(old)old.remove();
          var d=document.createElement('div'); d.id='askNext';
          d.style.cssText='position:fixed;inset:0;background:rgba(0,0,0,.85);z-index:9999;display:flex;align-items:center;justify-content:center';
          var box=document.createElement('div');
          box.style.cssText='background:#1c1c1c;border:2px solid #FFD700;border-radius:18px;padding:22px;width:86%;max-width:380px;text-align:center';
          var h=document.createElement('h3'); h.innerText=name+' added successfully'; box.appendChild(h);
          var p=document.createElement('p'); p.innerText='What next?'; box.appendChild(p);
          var b1=document.createElement('button'); b1.className='btn btn-green'; b1.innerText='ADD INTRO VIDEO';
          b1.onclick=function(){d.remove();document.getElementById('studioPicker').style.display='none';openIntroPage()};
          box.appendChild(b1);
          var b2=document.createElement('button'); b2.className='btn btn-blue'; b2.innerText='ADD ANOTHER PLATFORM';
          b2.onclick=function(){d.remove();openOneStudio()};
          box.appendChild(b2);
          var b3=document.createElement('button'); b3.className='btn'; b3.style.cssText='background:red;color:#fff'; b3.innerText='GO LIVE';
          b3.onclick=function(){d.remove();startFromOneStudio()};
          box.appendChild(b3);
          d.appendChild(box); document.body.appendChild(d);
        }
        function endLive(){if(!confirm('End live?'))return;document.getElementById('mainBtn').innerText='ENDING...';if(window.Android)Android.stopLive();onRealFailed()}
        function saveLiveHistory(dests,mins){let h=[];try{h=JSON.parse(safeGet('jstv_history')||'[]')}catch(e){}h.unshift({date:new Date().toLocaleString(),dests:dests.join(', '),mins:mins});safeSet('jstv_history',JSON.stringify(h.slice(0,20)));renderHistory()}
        function renderHistory(){let h=[];try{h=JSON.parse(safeGet('jstv_history')||'[]')}catch(e){}let el=document.getElementById('historyListQuick');if(!el)return;if(h.length===0){el.innerHTML='<p style="color:#aaa">No lives yet on this phone.</p>';return}el.innerHTML=h.map(x=>'<div class="card"><b>'+escHtml(x.date)+'</b><br>'+escHtml(x.dests)+'<br>'+x.mins+' min (This phone only)</div>').join('')}
        function openQuick(){renderHistory();document.getElementById('quickPanel').style.display='block'}
        function openStudio(){updateOnScreenList();document.getElementById('studioPage').style.display='block'}
        let curWidgetTab='title',curWidgetStyle='big';const widgetStyles={title:[['big','Big Title'],['elegant','Elegant Title'],['sliding','A Sliding Title'],['movie','A MOVIE TITLE'],['vlog','VLOG'],['shaking','Shaking Titles'],['flowing','A Flowing Title']],saver:[['thanks','THANKS FOR WATCHING'],['back','BE RIGHT BACK'],['soon','COMING BACK SOON']],clock:[['clock','Clock'],['timer','Timer']],social:[['yt','JSTV Live Studio'],['fb','JSTV Live Studio']],caption:[['lower','Lower Third'],['highlight','Highlighted Caption']],sticker:[['subscribe','Subscribe!'],['omg','OMG!'],['sold','Sold Out']],location:[['live','Mombasa • LIVE'],['church','Jehovah Shalom TV']]};
        function showWidgetTab(tab){curWidgetTab=tab;let g=document.getElementById('widgetGrid');g.innerHTML=widgetStyles[tab].map(s=>'<div onclick="pickWidget(\''+s[0]+'\',this)" style="background:#222;border:2px solid #333;border-radius:12px;padding:18px;text-align:center;font-weight:bold">'+s[1]+'</div>').join('')}
        function pickWidget(style,el){curWidgetStyle=style;document.querySelectorAll('#widgetGrid div').forEach(d=>d.style.borderColor='#333');if(el)el.style.borderColor='#FFD700'}
        function addWidgetToScreen(){let t=document.getElementById('widgetText').value||'JSTV LIVE';let sub=document.getElementById('widgetSub').value||'Jehovah Shalom TV';let hide=document.getElementById('hideAfterMotion').checked;if(curWidgetTab==='saver'){let el=document.getElementById('ovSaver');el.style.display='flex';document.getElementById('ovSaverTitle').innerText=t;document.getElementById('ovSaverSub').innerText=sub;if(hide)setTimeout(()=>el.style.display='none',5000);return}if(curWidgetTab==='clock'){let el=document.getElementById('ovClock');el.style.display='block';if(curWidgetStyle==='timer'){let s=58;clearInterval(window._jstvTimer);clearInterval(window._jstvClock);window._jstvTimer=setInterval(()=>{let el2=document.getElementById('ovClockInner');if(!el2){clearInterval(window._jstvTimer);return;}if(s<0){clearInterval(window._jstvTimer);return;}el2.innerText='00:00:'+(s<10?'0'+s:s);s--;},1000)}else{clearInterval(window._jstvTimer);clearInterval(window._jstvClock);window._jstvClock=setInterval(()=>{let el2=document.getElementById('ovClockInner');if(!el2){clearInterval(window._jstvClock);return;}el2.innerText=new Date().toLocaleTimeString()},1000)}return}if(curWidgetTab==='location'){document.getElementById('ovLocationInner').innerText=sub+' • LIVE';document.getElementById('ovLocation').style.display='block';return}let el=document.getElementById('ovWidget');el.style.display='block';document.getElementById('ovWidgetInner').innerText=t;document.getElementById('ovWidgetSub').innerText=sub;let inner=document.getElementById('ovWidgetInner');inner.style.animation='none';if(curWidgetStyle==='elegant'){el.style.background='#fff';inner.style.color='#000'}else if(curWidgetStyle==='big'){inner.style.fontSize='38px'}else if(curWidgetStyle==='sliding'){inner.style.animation='slideIn 1s ease'}else if(curWidgetStyle==='shaking'){inner.style.animation='shake 0.5s infinite'}else if(curWidgetStyle==='flowing'){inner.style.animation='scrollX 3s linear infinite'}if(hide)setTimeout(()=>el.style.display='none',5000)}
        function openComments(){document.getElementById('commentsPage').style.display='block'}
        function closeComments(){document.getElementById('commentsPage').style.display='none'}
        try{restoreKeys();renderHistory();refreshPlatformUI();showWidgetTab('title');renderFileList();setupRemoveX()}catch(e){if(window.Android)Android.onJsError('init:'+e.message)}
        function addLogoutButtons(){
  document.querySelectorAll('button').forEach(b=>{
    if(b.innerText.includes('ADD FACEBOOK') && !document.getElementById('logoutFbBtn')){
      let nb=document.createElement('button'); nb.id='logoutFbBtn'; nb.innerText='LOG OUT FACEBOOK - SWITCH ACCOUNT'; nb.style='width:100%;background:#ff3333;color:#fff;padding:14px;border-radius:20px;margin-top:10px;font-weight:bold'; nb.onclick=function(){ if(window.Android) Android.logoutFacebook(); }; b.parentNode.appendChild(nb);
    }
    if(b.innerText.includes('ADD YOUTUBE') && !document.getElementById('logoutYtBtn')){
      let nb=document.createElement('button'); nb.id='logoutYtBtn'; nb.innerText='LOG OUT YOUTUBE - SWITCH ACCOUNT'; nb.style='width:100%;background:#333;color:#fff;padding:14px;border-radius:20px;margin-top:10px;font-weight:bold'; nb.onclick=function(){ if(window.Android) Android.logoutYouTube(); }; b.parentNode.appendChild(nb);
    }
  });
}
setInterval(addLogoutButtons, 2000);
                </script></body></html>
        """.trimIndent()
       webView.loadDataWithBaseURL("https://jsomi-broadcaster.github.io/", html, "text/html", "UTF-8", null)
    } catch (e: Throwable) {
        Log.e("JSTV_STREAM", "onCreate failed", e)
    }
    }
    override fun onConfigurationChanged(newConfig: Configuration) { super.onConfigurationChanged(newConfig); if (isLive) return; isEncoderPrepared = false; try { if (multiStream?.isOnPreview == true) multiStream?.stopPreview() } catch (e: Exception) {}; openGlView.postDelayed({ startCameraPreview() }, 300) }
    override fun onResume() { super.onResume(); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); if (::studioContainer.isInitialized && studioContainer.visibility == View.VISIBLE) { studioContainer.bringToFront() } else { webView.bringToFront() }; if (!isLive && !pendingLive) openGlView.post { startCameraPreview() }; try { webView.evaluateJavascript("if(typeof restoreKeys==='function'){restoreKeys();refreshPlatformUI();}", null) } catch (e: Exception) {} }
    override fun onPause() { super.onPause(); if (isLive || pendingLive) return; try { if (multiStream?.isOnPreview == true) multiStream?.stopPreview(); isEncoderPrepared = false } catch (e: Exception) {} }
    override fun onDestroy() {
    super.onDestroy()
    try { multiStream?.stopStream() } catch (e: Exception) {}
    try { if (multiStream?.isOnPreview == true) multiStream?.stopPreview() } catch (e: Exception) {}
}
    @Deprecated("Deprecated in Java") override fun onBackPressed() { if (::studioContainer.isInitialized && studioContainer.visibility == View.VISIBLE) { studioContainer.visibility = View.GONE; try { webView.evaluateJavascript("onBackFromStudio();", null) } catch (e: Exception) {}; return }; if (webView.canGoBack()) webView.goBack() else super.onBackPressed() }
}
