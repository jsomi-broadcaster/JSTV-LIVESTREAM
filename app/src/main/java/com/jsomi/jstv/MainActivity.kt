package com.jsomi.jstv
import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebResourceRequest
import android.webkit.WebViewClient
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.video.CameraHelper
import com.pedro.library.multiple.MultiCamera2
import com.pedro.library.multiple.MultiType
import com.pedro.library.view.OpenGlView
import org.json.JSONObject
import android.app.AlertDialog
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class MainActivity : ComponentActivity(), ConnectChecker {
    private lateinit var webView: WebView
    private lateinit var openGlView: OpenGlView
    private var multiCamera: MultiCamera2? = null
    private var isLive = false; private var pendingLive = false
    private var currentFacing = CameraHelper.Facing.BACK
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var jstvUserId = ""; private var jstvUserEmail = ""; private var jstvUserName = ""
    private val firebaseAuth: FirebaseAuth? by lazy { try { FirebaseAuth.getInstance() } catch (e: Exception) { null } }
    private lateinit var studioWebView: WebView; private lateinit var studioContainer: FrameLayout
    private lateinit var studioKeyInput: EditText; private var studioPendingPlatform = ""
    private var coolMode = true
    private var streamLogo = "JSTV"; private var streamTitle = "Mtume Kevin Liyayi"; private var streamSubtitle = "Jehovah Shalom TV"
    private var streamHeading = "SUNDAY SERVICE LIVE"; private var streamScroll = "Jehovah Shalom - The Lord is Peace - Judges 6:24 - Welcome to JSTV Live"
    private var showLogoOnStream = false; private var showTitleOnStream = false; private var showHeadingOnStream = false; private var showScrollOnStream = false
    private var overlayView: LinearLayout? = null; private var overlayLogoTv: TextView? = null; private var overlayTitleTv: TextView? = null; private var overlayHeadingTv: TextView? = null; private var overlayScrollTv: TextView? = null
    private var isEncoderPrepared = false

    // ===== FIXED - PRISM MULTI-USER: EACH STREAMER LOGS IN WITH HIS OWN ACCOUNT =====
    private val FACEBOOK_APP_ID = "1482696507382142"
    private val GOOGLE_CLIENT_ID = "963989598148-7d0dspfualn2dm9b47eru19lhp0s5dpt.apps.googleusercontent.com"
    private val FB_REDIRECT = "https://www.facebook.com/connect/login_success.html"
    private val GOOGLE_REDIRECT = "https://localhost"
    private val FB_SCOPE = "public_profile,email,pages_show_list,pages_read_engagement,pages_manage_posts,publish_video"
    private var fbPageId = ""; private var fbPageToken = ""; private var fbUserToken = ""; private var ytAccessToken = ""
    private var fbPrismUrl = ""; private var ytPrismUrl = ""
    private var wantFb = false; private var wantYt = false
    private var fbConnected = false; private var ytConnected = false

    private fun httpGet(urlStr: String, token: String, onDone: (String) -> Unit) {
        Thread {
            try {
                val c = URL(urlStr).openConnection() as HttpURLConnection
                c.requestMethod = "GET"; c.connectTimeout = 15000; c.readTimeout = 15000
                if (token.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $token")
                val code = c.responseCode
                val body = try { if (code in 200..299) c.inputStream.bufferedReader().readText() else c.errorStream?.bufferedReader()?.readText() ?: "" } catch (e: Exception) { "" }
                c.disconnect()
                runOnUiThread { onDone(body) }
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
        val scroll = TextView(this); scroll.text = streamScroll; scroll.textSize = 16f; scroll.setTextColor(Color.WHITE); scroll.setBackgroundColor(Color.argb(150, 0, 0, 0)); scroll.setPadding(20, 8, 20, 8)
        overlayLogoTv = logo; overlayTitleTv = title; overlayHeadingTv = head; overlayScrollTv = scroll
        layout.addView(logo); layout.addView(head); layout.addView(title); layout.addView(scroll); layout.measure(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT); layout.layout(0, 0, 1280, 720); overlayView = layout; return layout
    }
    private fun refreshOverlayView() {
        try {
            if (overlayView == null) buildOverlayView()
            overlayLogoTv?.text = streamLogo; overlayTitleTv?.text = streamTitle + "\n" + streamSubtitle; overlayHeadingTv?.text = streamHeading; overlayScrollTv?.text = streamScroll
            overlayLogoTv?.visibility = if (showLogoOnStream) View.VISIBLE else View.GONE
            overlayTitleTv?.visibility = if (showTitleOnStream) View.VISIBLE else View.GONE
            overlayHeadingTv?.visibility = if (showHeadingOnStream) View.VISIBLE else View.GONE
            overlayScrollTv?.visibility = if (showScrollOnStream) View.VISIBLE else View.GONE
            overlayView?.measure(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT); overlayView?.layout(0, 0, 1280, 720); overlayView?.invalidate() } catch (e: Exception) {}
    }
    private fun applyOverlaysToStream(cam: MultiCamera2?) { try { if (cam == null) return; refreshOverlayView() } catch (e: Exception) {} }
    override fun onConnectionStarted(url: String) {}
    override fun onConnectionSuccess() { runOnUiThread { if (!wantFb) return@runOnUiThread; fbConnected = true; checkRealLive() } }
    override fun onConnectionFailed(reason: String) { runOnUiThread { Log.e("JSTV_STREAM", "FB failed: $reason"); if (wantFb) Toast.makeText(this, "Facebook failed: $reason - Login again", Toast.LENGTH_LONG).show(); checkRealLiveOrFail() } }
    override fun onNewBitrate(bitrate: Long) { }
    override fun onDisconnect() { runOnUiThread { fbConnected = false; if (isLive && !fbConnected && !ytConnected) { isLive = false; pendingLive = false; if (::webView.isInitialized) webView.evaluateJavascript("onRealFailed();", null) } } }
    override fun onAuthError() { runOnUiThread { isLive = false; pendingLive = false; fbConnected = false; Toast.makeText(this, "AUTH ERROR - Login again - Token expired", Toast.LENGTH_LONG).show(); if (::webView.isInitialized) webView.evaluateJavascript("onRealFailed();", null) } }
    override fun onAuthSuccess() {}
    private val secondChecker = object : ConnectChecker {
        override fun onConnectionStarted(url: String) {}
        override fun onConnectionSuccess() { runOnUiThread { if (!wantYt) return@runOnUiThread; ytConnected = true; checkRealLive() } }
        override fun onConnectionFailed(reason: String) { runOnUiThread { Log.e("JSTV_STREAM", "YT failed: $reason"); if (wantYt) Toast.makeText(this@MainActivity, "YouTube failed: $reason", Toast.LENGTH_LONG).show(); checkRealLiveOrFail() } }
        override fun onNewBitrate(bitrate: Long) { }
        override fun onDisconnect() { runOnUiThread { ytConnected = false; if (isLive && !fbConnected && !ytConnected) { isLive = false; pendingLive = false; if (::webView.isInitialized) webView.evaluateJavascript("onRealFailed();", null) } } }
        override fun onAuthError() { runOnUiThread { if (wantYt) Toast.makeText(this@MainActivity, "YouTube AUTH ERROR - Login again", Toast.LENGTH_LONG).show(); isLive = false; pendingLive = false; ytConnected = false; if (::webView.isInitialized) webView.evaluateJavascript("onRealFailed();", null) } }
        override fun onAuthSuccess() {}
    }
    private fun checkRealLive() {
        if (!pendingLive && !isLive) return
        val anyConnected = (wantFb && fbConnected) || (wantYt && ytConnected)
        if (!anyConnected) return
        openGlView.postDelayed({
            if (!pendingLive && !isLive) return@postDelayed
            val dests = mutableListOf<String>()
            if (wantFb && fbConnected) dests.add("Facebook")
            if (wantYt && ytConnected) dests.add("YouTube")
            if (dests.isEmpty()) return@postDelayed
            pendingLive = false; isLive = true
            Toast.makeText(this, "LIVE - " + dests.joinToString(" + ") + " - ON AIR", Toast.LENGTH_LONG).show()
            webView.evaluateJavascript("onRealLive();", null)
        }, 800)
    }
    private fun checkRealLiveOrFail() {
        openGlView.postDelayed({
            if (pendingLive && !fbConnected && !ytConnected) { pendingLive = false; webView.evaluateJavascript("onRealFailed();", null) }
        }, 3000)
    }
    private val filePickerLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri -> fileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null); fileCallback = null }
    private val cameraPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) else Toast.makeText(this, "Camera DENIED - Go to Settings > Apps > JSTV > Permissions > Camera > Allow", Toast.LENGTH_LONG).show() }
    private val micPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) { if (android.os.Build.VERSION.SDK_INT >= 33) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else openGlView.post { startCameraPreview() } } else Toast.makeText(this, "Mic DENIED - Go to Settings > JSTV > Permissions > Microphone > Allow", Toast.LENGTH_LONG).show() }
    private val notificationPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { openGlView.post { startCameraPreview() } }
    private fun askPermissionsInOrder() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        else if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        else if (android.os.Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else openGlView.post { startCameraPreview() }
    }
    private fun saveLastLogin() { prefs().edit().putString("last_jstv_uid", jstvUserId).putString("last_jstv_email", jstvUserEmail).putString("last_jstv_name", jstvUserName).apply() }
    private fun isValidEmail(e: String): Boolean = e.contains("@") && e.contains(".") && e.length > 5
    private fun doEmailAuth(mode: String, name: String, email: String, pass: String) {
        val auth = firebaseAuth
        if (auth == null) { Toast.makeText(this, "Login not configured - Firebase missing", Toast.LENGTH_LONG).show(); return }
        if (!isValidEmail(email)) { Toast.makeText(this, "Enter valid email", Toast.LENGTH_LONG).show(); return }
        if (pass.length < 6) { Toast.makeText(this, "Password must be 6+ characters", Toast.LENGTH_LONG).show(); return }
        if (mode == "signup" && name.isBlank()) { Toast.makeText(this, "Enter your name for Sign Up", Toast.LENGTH_LONG).show(); return }
        if (mode == "signup") {
            auth.createUserWithEmailAndPassword(email, pass).addOnSuccessListener { r -> val u = r.user ?: return@addOnSuccessListener; jstvUserId = u.uid; jstvUserEmail = u.email ?: email; jstvUserName = name.ifBlank { email.substringBefore("@") }; prefs().edit().putBoolean("registered_${u.uid}", true).apply(); saveLastLogin(); val a = listOf(jstvUserName, jstvUserEmail, "signup", "true", "false").joinToString(",") { JSONObject.quote(it) }; webView.evaluateJavascript("onGoogleLogin($a);", null); Toast.makeText(this, "Account created for $jstvUserEmail", Toast.LENGTH_SHORT).show() }
            .addOnFailureListener { e -> val m = e.message ?: ""; if (m.contains("already in use")) Toast.makeText(this, "You already have an account - Tap Sign In with Email", Toast.LENGTH_LONG).show() else Toast.makeText(this, "Sign Up failed: $m", Toast.LENGTH_LONG).show() }
        } else {
            auth.signInWithEmailAndPassword(email, pass).addOnSuccessListener { r -> val u = r.user ?: return@addOnSuccessListener; jstvUserId = u.uid; jstvUserEmail = u.email ?: email; jstvUserName = u.displayName ?: email.substringBefore("@"); saveLastLogin(); val a = listOf(jstvUserName, jstvUserEmail, "signin", "false", "false").joinToString(",") { JSONObject.quote(it) }; webView.evaluateJavascript("onGoogleLogin($a);", null); Toast.makeText(this, "Welcome back $jstvUserEmail", Toast.LENGTH_SHORT).show() }
            .addOnFailureListener { e -> val m = e.message ?: ""; if (m.contains("incorrect") || m.contains("invalid") || m.contains("credential")) Toast.makeText(this, "Wrong password - Tap Forgot Password", Toast.LENGTH_LONG).show() else Toast.makeText(this, "Sign In failed: $m", Toast.LENGTH_LONG).show() }
        }
    }
    private fun doForgotPassword(email: String) { val auth = firebaseAuth; if (auth == null) { Toast.makeText(this, "Login not configured - Firebase missing", Toast.LENGTH_LONG).show(); return }; if (!isValidEmail(email)) { Toast.makeText(this, "Enter your email first", Toast.LENGTH_LONG).show(); return }; auth.sendPasswordResetEmail(email).addOnSuccessListener { Toast.makeText(this, "Reset link sent to $email", Toast.LENGTH_LONG).show() }.addOnFailureListener { Toast.makeText(this, "Reset failed: ${it.message}", Toast.LENGTH_LONG).show() } }
    private fun doSignOut() { try { firebaseAuth?.signOut() } catch (e: Exception) {}; jstvUserId = ""; jstvUserEmail = ""; jstvUserName = ""; prefs().edit().remove("last_jstv_uid").remove("last_jstv_email").remove("last_jstv_name").apply(); webView.evaluateJavascript("onLoggedOut();", null); Toast.makeText(this, "Signed out", Toast.LENGTH_SHORT).show() }
    private fun restoreLoginSession() {
        val auth = firebaseAuth; val u = auth?.currentUser
        if (u != null) { jstvUserId = u.uid; jstvUserEmail = u.email ?: prefs().getString("last_jstv_email","") ?: ""; jstvUserName = u.displayName ?: prefs().getString("last_jstv_name","") ?: jstvUserEmail.substringBefore("@"); saveLastLogin(); val a = listOf(jstvUserName, jstvUserEmail, "signin", "false", "false").joinToString(",") { JSONObject.quote(it) }; webView.evaluateJavascript("onGoogleLogin($a);", null); return }
        val lastEmail = prefs().getString("last_jstv_email","") ?: ""; val lastName = prefs().getString("last_jstv_name","") ?: ""; val lastUid = prefs().getString("last_jstv_uid","") ?: ""
        if (lastEmail.isNotBlank() && lastUid.isNotBlank()) { jstvUserId = lastUid; jstvUserEmail = lastEmail; jstvUserName = lastName.ifBlank { lastEmail.substringBefore("@") }; val a = listOf(jstvUserName, jstvUserEmail, "signin", "false", "false").joinToString(",") { JSONObject.quote(it) }; webView.evaluateJavascript("onGoogleLogin($a);", null) }
    }
    private fun normPlatform(p: String): String { val s = p.trim().lowercase(); return when(s) { "fb", "facebook", "facebook studio", "face", "f" -> "fb"; "yt", "youtube", "youtube studio", "you", "y" -> "yt"; else -> "fb" } }
    private fun openStudioInChrome(platform: String) { val np = normPlatform(platform); studioPendingPlatform = np; val url = if (np == "yt") "https://studio.youtube.com" else "https://www.facebook.com/live/producer"; try { val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)); intent.setPackage("com.android.chrome"); startActivity(intent) } catch(e: Exception) { startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }; Toast.makeText(this, "STUDIO OPENED IN CHROME - For comments only", Toast.LENGTH_LONG).show() }
    private fun pasteKeyFromClipboard() { try { val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager; val txt = cm.primaryClip?.getItemAt(0)?.text?.toString()?.trim() ?: ""; if (txt.isBlank()) { Toast.makeText(this, "Clipboard empty", Toast.LENGTH_LONG).show(); return }; studioKeyInput.setText(txt); studioKeyInput.setSelection(txt.length); Toast.makeText(this, "Pasted", Toast.LENGTH_LONG).show() } catch (e: Exception) { Toast.makeText(this, "Paste failed", Toast.LENGTH_LONG).show() } }
    private fun addStudioKeyNow() { val k = studioKeyInput.text.toString().trim(); if (k.isBlank()) { Toast.makeText(this, "Paste Stream Key first", Toast.LENGTH_LONG).show(); return }; val p = normPlatform(studioPendingPlatform.ifBlank { "fb" }); studioContainer.visibility = View.GONE; webView.evaluateJavascript("setPlatformKeyFromStudio('${p}','${k.replace("'", "")}');", null); Toast.makeText(this, "Key Added", Toast.LENGTH_LONG).show() }
    private fun showStudioHelp() { val p = normPlatform(studioPendingPlatform.ifBlank { "fb" }); val msg = if (p=="fb") "FACEBOOK - PRISM DIRECT\n\nTap + Add Facebook in JSTV, login, pick your Page. No Studio, no key copy." else "YOUTUBE - PRISM DIRECT\n\nTap + Add YouTube in JSTV, login with Google. No Studio, no key copy."; android.app.AlertDialog.Builder(this).setTitle("Prism Direct - No Studio Needed").setMessage(msg).setPositiveButton("GOT IT") { d,_ -> d.dismiss() }.show() }
    private fun cleanStreamKey(raw: String, isFacebook: Boolean): String { var k = raw.trim().replace(" ", "").replace("\n", "").replace("\r", "").replace("\t", ""); if (k.isBlank()) return ""; if (k.contains("://")) { k = when { k.contains("/rtmp/") -> k.substringAfter("/rtmp/"); k.contains("/live2/") -> k.substringAfter("/live2/"); else -> k.substringAfterLast("/") } }; if (!isFacebook && k.contains("?")) k = k.substringBefore("?"); k = k.replace("\"", "").replace("'", ""); return k.trim() }
    private fun tryPauseResume(pause: Boolean) { val cam = multiCamera ?: return; try { if (pause) { cam.disableAudio() } else { cam.enableAudio() } } catch (e: Exception) { Log.e("JSTV_STREAM", "pause/resume failed: ${e.message}") } }
    private fun hasPermissions(): Boolean { return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }
    private fun startCameraPreview() { try { if (!hasPermissions()) return; val cam = multiCamera ?: return; if (cam.isStreaming) return; if (cam.isOnPreview) return; openGlView.visibility = View.VISIBLE; if (!isEncoderPrepared) { if (!cam.prepareAudio()) return; if (!cam.prepareVideo(960, 540, 30, 1200 * 1024, CameraHelper.getCameraOrientation(this))) return; isEncoderPrepared = true }; cam.startPreview(currentFacing, 960, 540, 30, CameraHelper.getCameraOrientation(this)) } catch (e: Exception) { openGlView.postDelayed({ startCameraPreview() }, 500) } }
    private fun doFlipCamera() { try { if (isLive) { Toast.makeText(this, "Stop LIVE before FLIP", Toast.LENGTH_SHORT).show(); return }; currentFacing = if (currentFacing == CameraHelper.Facing.BACK) CameraHelper.Facing.FRONT else CameraHelper.Facing.BACK; val cam = multiCamera ?: return; try { if (cam.isOnPreview) cam.stopPreview() } catch (e: Exception) {}; try { cam.switchCamera() } catch (e: Exception) {}; openGlView.postDelayed({ startCameraPreview() }, 300) } catch (e: Exception) {} }
        private fun showOAuth(url: String, onToken: (String) -> Unit) {
        val dialogView = WebView(this)
        dialogView.settings.javaScriptEnabled = true; dialogView.settings.domStorageEnabled = true; dialogView.settings.databaseEnabled = true; dialogView.settings.javaScriptCanOpenWindowsAutomatically = true; dialogView.settings.loadWithOverviewMode = true; dialogView.settings.useWideViewPort = true
        dialogView.settings.userAgentString = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        try { android.webkit.CookieManager.getInstance().setAcceptCookie(true); android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(dialogView, true) } catch (e: Exception) {}
        dialogView.isFocusable = true; dialogView.isFocusableInTouchMode = true
        val dlg = android.app.Dialog(this, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen)
        val container = android.widget.LinearLayout(this); container.orientation = android.widget.LinearLayout.VERTICAL; container.layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
        val title = android.widget.TextView(this); title.text = "Login - Pick YOUR Account"; title.setTextSize(18f); title.setPadding(40, 40, 40, 20); container.addView(title)
        container.addView(dialogView, android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val cancel = android.widget.Button(this); cancel.text = "CANCEL"; cancel.setOnClickListener { dlg.dismiss() }; container.addView(cancel)
        dlg.setContentView(container)
        var tokenHandled = false
        fun handleUrl(u: String): Boolean {
            if (tokenHandled) return true
            if (u.contains("access_token=")) { tokenHandled = true; try { dlg.dismiss() } catch (e: Exception) {}; onToken(u.substringAfter("#", u)); return true }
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
    // FIXED: Uses FB_REDIRECT + FB_SCOPE, URL-encoded
    private fun loginFacebookPrism() {
        val url = "https://www.facebook.com/v18.0/dialog/oauth?client_id=$FACEBOOK_APP_ID&redirect_uri=${URLEncoder.encode(FB_REDIRECT, "UTF-8")}&display=popup&scope=${URLEncoder.encode(FB_SCOPE, "UTF-8")}&response_type=token"
        showOAuth(url) { frag -> val token = frag.substringAfter("access_token=").substringBefore("&"); if (token.isNotEmpty()) { fbUserToken = token; prefs().edit().putString("fb_user_token", token).apply(); fetchFbPagesPrism(token) } else Toast.makeText(this, "Facebook login failed - try again", Toast.LENGTH_LONG).show() }
    }
    private fun fetchFbPagesPrism(userToken: String) {
        httpGet("https://graph.facebook.com/v18.0/me/accounts?access_token=$userToken&limit=50", "") { body ->
            try {
                val arr = JSONObject(body).optJSONArray("data") ?: return@httpGet
                val names = mutableListOf<String>(); val ids = mutableListOf<String>(); val toks = mutableListOf<String>()
                for (i in 0 until arr.length()) { val o = arr.getJSONObject(i); names.add(o.optString("name")); ids.add(o.optString("id")); toks.add(o.optString("access_token")) }
                if (names.isEmpty()) { Toast.makeText(this, "No Facebook Page found. Create a Page first.", Toast.LENGTH_LONG).show(); return@httpGet }
                AlertDialog.Builder(this).setTitle("Pick YOUR Facebook Page").setItems(names.toTypedArray()) { _, which ->
                    fbPageId = ids[which]; fbPageToken = toks[which]
                    prefs().edit().putString("fb_page_id", fbPageId).putString("fb_page_token", fbPageToken).putString("fb_page_name", names[which]).apply()
                    webView.evaluateJavascript("onPrismFbAdded('${names[which].replace("'","")}');", null)
                    Toast.makeText(this, "Facebook Added: ${names[which]}", Toast.LENGTH_LONG).show()
                }.show()
            } catch (e: Exception) { Toast.makeText(this, "Facebook Pages failed: $body", Toast.LENGTH_LONG).show() }
        }
    }
    // FIXED: secure_stream_url fallback
    private fun createFbLivePrism(onReady: () -> Unit) {
        val bodyStr = "title=" + URLEncoder.encode("JSTV Live", "UTF-8") + "&status=LIVE_NOW&access_token=" + fbPageToken
        httpPost("https://graph.facebook.com/v18.0/$fbPageId/live_videos", bodyStr, "", true) { body ->
            val j = try { JSONObject(body) } catch (e: Exception) { JSONObject() }
            val url = if (j.optString("secure_stream_url").isNotEmpty()) j.optString("secure_stream_url") else j.optString("stream_url")
            if (url.isEmpty()) { Toast.makeText(this, "Facebook rejected: $body", Toast.LENGTH_LONG).show(); pendingLive = false; webView.evaluateJavascript("onRealFailed();", null); return@httpPost }
            fbPrismUrl = url; onReady()
        }
    }
    private fun createYtLivePrism(onReady: () -> Unit) {
        val now = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date())
        val bJson = JSONObject().put("snippet", JSONObject().put("title", "JSTV Live").put("scheduledStartTime", now)).put("status", JSONObject().put("privacyStatus", "public")).put("contentDetails", JSONObject().put("enableAutoStart", true).put("enableAutoStop", true))
        httpPost("https://www.googleapis.com/youtube/v3/liveBroadcasts?part=snippet,status,contentDetails", bJson.toString(), ytAccessToken, false) { body1 ->
            val bId = try { JSONObject(body1).optString("id") } catch (e: Exception) { "" }
            if (bId.isEmpty()) { Toast.makeText(this, "YouTube rejected: $body1", Toast.LENGTH_LONG).show(); pendingLive = false; webView.evaluateJavascript("onRealFailed();", null); return@httpPost }
            val sJson = JSONObject().put("snippet", JSONObject().put("title", "JSTV Stream")).put("cdn", JSONObject().put("ingestionType", "rtmp").put("resolution", "720p").put("frameRate", "30fps"))
            httpPost("https://www.googleapis.com/youtube/v3/liveStreams?part=snippet,cdn,status", sJson.toString(), ytAccessToken, false) { body2 ->
                val j = try { JSONObject(body2) } catch (e: Exception) { JSONObject() }; val sId = j.optString("id"); val ing = j.optJSONObject("cdn")?.optJSONObject("ingestionInfo")
                if (sId.isEmpty() || ing == null) { Toast.makeText(this, "YouTube stream rejected: $body2", Toast.LENGTH_LONG).show(); pendingLive = false; webView.evaluateJavascript("onRealFailed();", null); return@httpPost }
                ytPrismUrl = "${ing.optString("ingestionAddress")}/${ing.optString("streamName")}"
                httpPost("https://www.googleapis.com/youtube/v3/liveBroadcasts/bind?id=$bId&part=id,contentDetails&streamId=$sId", "{}", ytAccessToken, false) { onReady() }
            }
        }
    }
    private fun loginYouTubePrism() {
        val scope = "https://www.googleapis.com/auth/youtube https://www.googleapis.com/auth/youtube.force-ssl"
        val url = "https://accounts.google.com/o/oauth2/v2/auth?client_id=$GOOGLE_CLIENT_ID&redirect_uri=$GOOGLE_REDIRECT&response_type=token&scope=${java.net.URLEncoder.encode(scope, "UTF-8")}&include_granted_scopes=true"
        showOAuth(url) { frag -> val token = frag.substringAfter("access_token=").substringBefore("&"); if (token.isNotEmpty()) { ytAccessToken = token; prefs().edit().putString("yt_token", token).apply(); webView.evaluateJavascript("onPrismYtAdded();", null); Toast.makeText(this@MainActivity, "YouTube Added - YOUR Channel", Toast.LENGTH_LONG).show() } }
    }
    private fun startPrismLive(wantFbP: Boolean, wantYtP: Boolean) {
        wantFb = wantFbP; wantYt = wantYtP; fbConnected = false; ytConnected = false; fbPrismUrl = ""; ytPrismUrl = ""
        if (!wantFb && !wantYt) { Toast.makeText(this, "Tick Facebook or YouTube", Toast.LENGTH_LONG).show(); return }
        if (wantFb && fbPageToken.isEmpty()) { fbPageToken = prefs().getString("fb_page_token","") ?: ""; fbPageId = prefs().getString("fb_page_id","") ?: "" }
        if (wantYt && ytAccessToken.isEmpty()) { ytAccessToken = prefs().getString("yt_token","") ?: "" }
        if (wantFb && fbPageToken.isEmpty()) { Toast.makeText(this, "Tap + Add Facebook first - Login with YOUR Page", Toast.LENGTH_LONG).show(); return }
        if (wantYt && ytAccessToken.isEmpty()) { Toast.makeText(this, "Tap + Add YouTube first - Login with YOUR Google", Toast.LENGTH_LONG).show(); return }
        pendingLive = true; Toast.makeText(this, "Getting DIRECT stream URL - Prism style...", Toast.LENGTH_SHORT).show()
        if (wantFb) { createFbLivePrism { if (wantYt) createYtLivePrism { startRealStreamPrism() } else startRealStreamPrism() } } else if (wantYt) { createYtLivePrism { startRealStreamPrism() } }
    }
    // ===== onCreate - KEEP YOUR EXACT onCreate + HTML FROM YOUR FILE HERE =====
    // Your onCreate you pasted (with studioContainer, studioWebView, WebView settings, MultiCamera2, and the big HTML string) goes here UNCHANGED.
    // Do NOT replace your HTML. Only make sure these 2 lines inside onCreate stay as you had them:
    //   multiCamera = MultiCamera2(openGlView, arrayOf(this, secondChecker), null, null, null)
    //   webView.loadDataWithBaseURL("https://jstv.local", html, "text/html", "UTF-8", null)
    // Paste your full onCreate block here, from "override fun onCreate" to the closing "}" before onConfigurationChanged.
        override fun onConfigurationChanged(newConfig: Configuration) { super.onConfigurationChanged(newConfig); if (isLive) return; try { if (multiCamera?.isOnPreview == true) multiCamera?.stopPreview() } catch (e: Exception) {}; openGlView.postDelayed({ startCameraPreview() }, 300) }
    override fun onResume() { super.onResume(); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); if (::studioContainer.isInitialized && studioContainer.visibility == View.VISIBLE) { studioContainer.bringToFront() } else { webView.bringToFront() }; if (!isLive && !pendingLive) openGlView.post { startCameraPreview() }; try { webView.evaluateJavascript("if(typeof restoreKeys==='function'){restoreKeys();refreshPlatformUI();}", null) } catch(e: Exception) {} }
    override fun onPause() { super.onPause(); if (isLive || pendingLive) return; try { if (multiCamera?.isOnPreview == true) multiCamera?.stopPreview() } catch (e: Exception) {} }
    override fun onDestroy() { super.onDestroy(); try { multiCamera?.stopStream(MultiType.RTMP, 0) } catch (e: Exception) {}; try { multiCamera?.stopStream(MultiType.RTMP, 1) } catch (e: Exception) {}; try { if (multiCamera?.isOnPreview == true) multiCamera?.stopPreview() } catch (e: Exception) {} }
    inner class JsBridge {
        @JavascriptInterface fun requestPermissionsInOrder() { runOnUiThread { askPermissionsInOrder() } }
        @JavascriptInterface fun emailAuth(mode: String, name: String, email: String, pass: String) { runOnUiThread { doEmailAuth(mode, name, email, pass) } }
        @JavascriptInterface fun forgotPassword(email: String) { runOnUiThread { doForgotPassword(email) } }
        @JavascriptInterface fun signOut() { runOnUiThread { doSignOut() } }
        @JavascriptInterface fun setCoolMode(on: Boolean) { coolMode = on }
        @JavascriptInterface fun onPageChanged(page: String) { }
        @JavascriptInterface fun onJsError(msg: String) { runOnUiThread { Log.e("JSTV-JS", msg) } }
        @JavascriptInterface fun updateStreamOverlay(logo: String, title: String, sub: String, head: String, scroll: String, sLogo: Boolean, sTitle: Boolean, sHead: Boolean, sScroll: Boolean) { runOnUiThread { streamLogo = logo; streamTitle = title; streamSubtitle = sub; streamHeading = head; streamScroll = scroll; showLogoOnStream = sLogo; showTitleOnStream = sTitle; showHeadingOnStream = sHead; showScrollOnStream = sScroll; refreshOverlayView() } }
        @JavascriptInterface fun pauseLive() { runOnUiThread { tryPauseResume(true) } }
        @JavascriptInterface fun resumeLive() { runOnUiThread { tryPauseResume(false) } }
        @JavascriptInterface fun openPlatformStudio(p: String) { runOnUiThread { val np = normPlatform(p); studioPendingPlatform = np; openStudioInChrome(np) } }
        @JavascriptInterface fun pasteIntoBox(p: String) { runOnUiThread { Toast.makeText(this@MainActivity, "Prism Direct - No key needed", Toast.LENGTH_LONG).show() } }
        @JavascriptInterface fun prismLoginFb() { runOnUiThread { loginFacebookPrism() } }
        @JavascriptInterface fun prismLoginYt() { runOnUiThread { loginYouTubePrism() } }
        // FIXED: Was calling itself - now calls MainActivity function
        @JavascriptInterface fun startPrismLive(fb: Boolean, yt: Boolean) { runOnUiThread { this@MainActivity.startPrismLive(fb, yt) } }
        @JavascriptInterface fun startLive(ytKey: String, fbKey: String) { runOnUiThread { Toast.makeText(this@MainActivity, "Use Prism Direct - Tap + ADD FACEBOOK / YOUTUBE", Toast.LENGTH_LONG).show() } }
        @JavascriptInterface fun stopLive() { runOnUiThread { stopRealStream() } }
        @JavascriptInterface fun flipCamera() { runOnUiThread { doFlipCamera() } }
        @JavascriptInterface fun restartPreview() { runOnUiThread { startCameraPreview() } }
        @JavascriptInterface fun fetchComments(ytId: String, fbId: String) { runOnUiThread { Toast.makeText(this@MainActivity, "Open Facebook / YouTube app for real comments", Toast.LENGTH_LONG).show() } }
    }
    private fun startRealStreamPrism() {
        if (isLive) return
        pendingLive = true
        val fbUrl = if (wantFb) fbPrismUrl else ""
        val ytUrl = if (wantYt) ytPrismUrl else ""
        if (fbUrl.isBlank() && ytUrl.isBlank()) { pendingLive = false; Toast.makeText(this, "No DIRECT URL - Login again", Toast.LENGTH_LONG).show(); webView.evaluateJavascript("onRealFailed();", null); return }
        Toast.makeText(this, "CONNECTING DIRECT...", Toast.LENGTH_SHORT).show()
        val cam = multiCamera ?: run { pendingLive = false; webView.evaluateJavascript("onRealFailed();", null); return }
        try {
            try { cam.stopStream(MultiType.RTMP, 0) } catch (e: Exception) {}
            try { cam.stopStream(MultiType.RTMP, 1) } catch (e: Exception) {}
            try { if (cam.isOnPreview) cam.stopPreview() } catch (e: Exception) {}
            isEncoderPrepared = false
            if (!cam.prepareAudio()) { pendingLive = false; webView.evaluateJavascript("onRealFailed();", null); return }
            if (!cam.prepareVideo(960, 540, 30, 1200 * 1024, CameraHelper.getCameraOrientation(this))) { pendingLive = false; webView.evaluateJavascript("onRealFailed();", null); return }
            isEncoderPrepared = true
            refreshOverlayView(); applyOverlaysToStream(cam)
            cam.startPreview(currentFacing, 960, 540, 30, CameraHelper.getCameraOrientation(this))
            if (fbUrl.isNotBlank()) cam.startStream(MultiType.RTMP, 0, fbUrl)
            if (ytUrl.isNotBlank()) cam.startStream(MultiType.RTMP, 1, ytUrl)
            openGlView.postDelayed({ if (pendingLive && !fbConnected && !ytConnected) { pendingLive = false; webView.evaluateJavascript("onRealFailed();", null) } }, 20000)
        } catch(e: Exception) { pendingLive = false; Toast.makeText(this, "Start failed: ${e.message}", Toast.LENGTH_LONG).show(); webView.evaluateJavascript("onRealFailed();", null) }
    }
    private fun stopRealStream() {
        try { multiCamera?.stopStream(MultiType.RTMP, 0) } catch (e: Exception) {}
        try { multiCamera?.stopStream(MultiType.RTMP, 1) } catch (e: Exception) {}
        isLive = false; pendingLive = false; isEncoderPrepared = false; fbConnected = false; ytConnected = false
        wantFb = false; wantYt = false; fbPrismUrl = ""; ytPrismUrl = ""
        try { if (multiCamera?.isOnPreview == true) multiCamera?.stopPreview() } catch (e: Exception) {}
        openGlView.post { startCameraPreview() }
    }
    @Deprecated("Deprecated in Java") override fun onBackPressed() { if (::studioContainer.isInitialized && studioContainer.visibility == View.VISIBLE) { studioContainer.visibility = View.GONE; try { webView.evaluateJavascript("onBackFromStudio();", null) } catch(e: Exception) {}; return }; if (webView.canGoBack()) webView.goBack() else super.onBackPressed() }
}
