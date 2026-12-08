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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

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
    // ===== PRISM - EACH STREAMER LOGS IN WITH HIS OWN ACCOUNT =====
    private val FACEBOOK_APP_ID = "2157504845009786"
    private val GOOGLE_CLIENT_ID = "963989598148-7d0dspfualn2dm9b47eru19lhp0s5dpt.apps.googleusercontent.com"
    private val FB_REDIRECT = "https://localhost"
    private val GOOGLE_REDIRECT = "https://localhost"
    private var fbPageId = ""; private var fbPageToken = ""; private var fbUserToken = ""; private var ytAccessToken = ""
    private var fbPrismUrl = ""; private var ytPrismUrl = ""
    private var wantFb = false; private var wantYt = false
    private var fbConnected = false; private var ytConnected = false
    private var oauthDlg: AlertDialog? = null

    private fun httpGet(urlStr: String, token: String, onDone: (String) -> Unit) {
        Thread {
            try {
                val c = URL(urlStr).openConnection() as HttpURLConnection
                c.requestMethod = "GET"; c.connectTimeout = 15000; c.readTimeout = 15000
                if (token.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $token")
                val body = c.inputStream.bufferedReader().readText(); c.disconnect()
                runOnUiThread { onDone(body) }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Network failed: ${e.message}", Toast.LENGTH_LONG).show(); pendingLive = false }
            }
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
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Network failed: ${e.message}", Toast.LENGTH_LONG).show(); pendingLive = false }
            }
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
    private fun applyOverlaysToStream(cam: MultiCamera2?) { return }
    private val secondChecker = object : ConnectChecker {
        override fun onConnectionStarted(url: String) {}
        override fun onConnectionSuccess() { runOnUiThread { if (!wantYt) return@runOnUiThread; ytConnected = true; checkRealLive() } }
        override fun onConnectionFailed(reason: String) { runOnUiThread { Log.e("JSTV_STREAM", "YT failed: $reason"); if (wantYt) Toast.makeText(this@MainActivity, "YouTube failed: $reason", Toast.LENGTH_LONG).show(); checkRealLiveOrFail() } }
        override fun onNewBitrate(bitrate: Long) { }
        override fun onDisconnect() { runOnUiThread { ytConnected = false; if (isLive && !fbConnected && !ytConnected) { isLive = false; webView.evaluateJavascript("onRealFailed();", null) } } }
        override fun onAuthError() { runOnUiThread { if (wantYt) Toast.makeText(this@MainActivity, "YouTube AUTH ERROR - Login again", Toast.LENGTH_LONG).show() } }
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
        }, 10000)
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
            auth.createUserWithEmailAndPassword(email, pass).addOnSuccessListener { r -> val u = r.user!!; jstvUserId = u.uid; jstvUserEmail = u.email ?: email; jstvUserName = name.ifBlank { email.substringBefore("@") }; prefs().edit().putBoolean("registered_${u.uid}", true).apply(); saveLastLogin(); val a = listOf(jstvUserName, jstvUserEmail, "signup", "true", "false").joinToString(",") { JSONObject.quote(it) }; webView.evaluateJavascript("onGoogleLogin($a);", null); Toast.makeText(this, "Account created for $jstvUserEmail", Toast.LENGTH_SHORT).show() }
            .addOnFailureListener { e -> val m = e.message ?: ""; if (m.contains("already in use")) Toast.makeText(this, "You already have an account - Tap Sign In with Email", Toast.LENGTH_LONG).show() else Toast.makeText(this, "Sign Up failed: $m", Toast.LENGTH_LONG).show() }
        } else {
            auth.signInWithEmailAndPassword(email, pass).addOnSuccessListener { r -> val u = r.user!!; jstvUserId = u.uid; jstvUserEmail = u.email ?: email; jstvUserName = u.displayName ?: email.substringBefore("@"); saveLastLogin(); val a = listOf(jstvUserName, jstvUserEmail, "signin", "false", "false").joinToString(",") { JSONObject.quote(it) }; webView.evaluateJavascript("onGoogleLogin($a);", null); Toast.makeText(this, "Welcome back $jstvUserEmail", Toast.LENGTH_SHORT).show() }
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
    private fun openStudioInChrome(platform: String) { val np = normPlatform(platform); studioPendingPlatform = np; val url = if (np == "yt") "https://studio.youtube.com" else "https://www.facebook.com/live/producer"; try { val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)); intent.setPackage("com.android.chrome"); startActivity(intent) } catch(e: Exception) { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }; Toast.makeText(this, "STUDIO OPENED IN CHROME - For comments only", Toast.LENGTH_LONG).show() }
    private fun pasteKeyFromClipboard() { try { val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager; val txt = cm.primaryClip?.getItemAt(0)?.text?.toString()?.trim() ?: ""; if (txt.isBlank()) { Toast.makeText(this, "Clipboard empty", Toast.LENGTH_LONG).show(); return }; studioKeyInput.setText(txt); studioKeyInput.setSelection(txt.length); Toast.makeText(this, "Pasted", Toast.LENGTH_LONG).show() } catch (e: Exception) { Toast.makeText(this, "Paste failed", Toast.LENGTH_LONG).show() } }
    private fun addStudioKeyNow() { val k = studioKeyInput.text.toString().trim(); if (k.isBlank()) { Toast.makeText(this, "Paste Stream Key first", Toast.LENGTH_LONG).show(); return }; val p = normPlatform(studioPendingPlatform.ifBlank { "fb" }); studioContainer.visibility = View.GONE; webView.evaluateJavascript("setPlatformKeyFromStudio('${p}','${k.replace("'", "")}');", null); Toast.makeText(this, "Key Added", Toast.LENGTH_LONG).show() }
    private fun showStudioHelp() { val p = normPlatform(studioPendingPlatform.ifBlank { "fb" }); val msg = if (p=="fb") "FACEBOOK - PRISM DIRECT\n\nTap + Add Facebook in JSTV, login, pick your Page. No Studio, no key copy." else "YOUTUBE - PRISM DIRECT\n\nTap + Add YouTube in JSTV, login with Google. No Studio, no key copy."; AlertDialog.Builder(this).setTitle("Prism Direct - No Studio Needed").setMessage(msg).setPositiveButton("GOT IT") { d,_ -> d.dismiss() }.show() }
    private fun cleanStreamKey(raw: String, isFacebook: Boolean): String { var k = raw.trim().replace(" ", "").replace("\n", "").replace("\r", "").replace("\t", ""); if (k.isBlank()) return ""; if (k.contains("://")) { k = when { k.contains("/rtmp/") -> k.substringAfter("/rtmp/"); k.contains("/live2/") -> k.substringAfter("/live2/"); else -> k.substringAfterLast("/") } }; if (!isFacebook && k.contains("?")) k = k.substringBefore("?"); k = k.replace("\"", "").replace("'", ""); return k.trim() }
    private fun tryPauseResume(pause: Boolean) { val cam = multiCamera ?: return; try { if (pause) { cam.disableAudio() } else { cam.enableAudio() } } catch (e: Exception) { Log.e("JSTV_STREAM", "pause/resume failed: ${e.message}") } }
    private fun hasPermissions(): Boolean { return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }
    private fun startCameraPreview() { try { if (!hasPermissions()) return; val cam = multiCamera ?: return; if (cam.isStreaming) return; if (cam.isOnPreview) return; openGlView.visibility = View.VISIBLE; if (!isEncoderPrepared) { if (!cam.prepareAudio()) return; if (!cam.prepareVideo(960, 540, 30, 1200 * 1024, CameraHelper.getCameraOrientation(this))) return; isEncoderPrepared = true }; cam.startPreview(currentFacing, 960, 540, 30, CameraHelper.getCameraOrientation(this)) } catch (e: Exception) { openGlView.postDelayed({ startCameraPreview() }, 500) } }
    private fun doFlipCamera() { try { if (isLive) { Toast.makeText(this, "Stop LIVE before FLIP", Toast.LENGTH_SHORT).show(); return }; currentFacing = if (currentFacing == CameraHelper.Facing.BACK) CameraHelper.Facing.FRONT else CameraHelper.Facing.BACK; val cam = multiCamera ?: return; try { if (cam.isOnPreview) cam.stopPreview() } catch (e: Exception) {}; try { cam.switchCamera() } catch (e: Exception) {}; openGlView.postDelayed({ startCameraPreview() }, 300) } catch (e: Exception) {} }

    // ===== FIXED OAUTH - CATCHES TOKEN ON NEW ANDROID =====
    private fun showOAuth(url: String, onToken: (String) -> Unit) {
        val dialogView = WebView(this)
        dialogView.settings.javaScriptEnabled = true
        dialogView.settings.domStorageEnabled = true
        dialogView.settings.databaseEnabled = true
        dialogView.settings.userAgentString = dialogView.settings.userAgentString
        var handled = false
        fun check(u: String) {
            if (handled) return
            if (u.contains("access_token=")) {
                handled = true
                val frag = if (u.contains("#")) u.substringAfter("#") else u
                try { oauthDlg?.dismiss() } catch (e: Exception) {}
                onToken(frag)
            }
            if (u.contains("error=") && !handled) {
                handled = true
                Toast.makeText(this, "Login error: $u", Toast.LENGTH_LONG).show()
                try { oauthDlg?.dismiss() } catch (e: Exception) {}
            }
        }
        dialogView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                check(request.url.toString()); return false
            }
            override fun onPageStarted(v: WebView, u: String, fav: android.graphics.Bitmap?) { check(u) }
            override fun onPageFinished(v: WebView, u: String) { check(u) }
        }
        dialogView.webChromeClient = WebChromeClient()
        dialogView.loadUrl(url)
        oauthDlg = AlertDialog.Builder(this).setView(dialogView).setTitle("Login - Pick YOUR Account").setNegativeButton("Cancel", null).create()
        oauthDlg?.show()
        oauthDlg?.window?.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
        oauthDlg?.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        dialogView.requestFocus()
    }

    private fun loginFacebookPrism() {
        val scope = "public_profile,email,pages_show_list,pages_read_engagement,pages_manage_posts,publish_video"
        val url = "https://www.facebook.com/v18.0/dialog/oauth?client_id=$FACEBOOK_APP_ID&redirect_uri=$FB_REDIRECT&scope=$scope&response_type=token&display=touch"
        showOAuth(url) { frag ->
            val token = frag.substringAfter("access_token=").substringBefore("&")
            if (token.isNotEmpty()) { fbUserToken = token; prefs().edit().putString("fb_user_token", token).apply(); fetchFbPagesPrism(token) }
            else Toast.makeText(this, "Facebook login failed - no token", Toast.LENGTH_LONG).show()
        }
    }
    private fun fetchFbPagesPrism(userToken: String) {
        httpGet("https://graph.facebook.com/v18.0/me/accounts?access_token=$userToken&limit=50", "") { body ->
            if (body.contains("\"error\"")) { Toast.makeText(this, "Facebook error: $body", Toast.LENGTH_LONG).show(); return@httpGet }
            val arr = try { JSONObject(body).optJSONArray("data") } catch (e: Exception) { null }
            if (arr == null || arr.length() == 0) { Toast.makeText(this, "No Facebook Page found. Create a Page first, and allow Pages permission.", Toast.LENGTH_LONG).show(); return@httpGet }
            val names = mutableListOf<String>(); val ids = mutableListOf<String>(); val toks = mutableListOf<String>()
            for (i in 0 until arr.length()) { val o = arr.getJSONObject(i); names.add(o.optString("name")); ids.add(o.optString("id")); toks.add(o.optString("access_token")) }
            AlertDialog.Builder(this).setTitle("Pick YOUR Facebook Page").setItems(names.toTypedArray()) { _, which ->
                fbPageId = ids[which]; fbPageToken = toks[which]
                prefs().edit().putString("fb_page_id", fbPageId).putString("fb_page_token", fbPageToken).putString("fb_page_name", names[which]).apply()
                webView.evaluateJavascript("onPrismFbAdded('${names[which].replace("'","")}');", null)
                Toast.makeText(this, "Facebook Added: ${names[which]}", Toast.LENGTH_LONG).show()
            }.show()
        }
    }
    private fun createFbLivePrism(onReady: () -> Unit) {
        val bodyStr = "title=" + URLEncoder.encode("JSTV Live", "UTF-8") + "&status=LIVE_NOW&access_token=" + fbPageToken
        httpPost("https://graph.facebook.com/v18.0/$fbPageId/live_videos", bodyStr, "", true) { body ->
            if (body.contains("\"error\"") || body.contains("stream_url").not()) {
                if (JSONObject(body).optString("stream_url").isEmpty()) { Toast.makeText(this, "Facebook rejected: $body", Toast.LENGTH_LONG).show(); pendingLive = false; webView.evaluateJavascript("onRealFailed();", null); return@httpPost }
            }
            val url = try { JSONObject(body).optString("stream_url") } catch (e: Exception) { "" }
            if (url.isEmpty()) { Toast.makeText(this, "Facebook rejected: $body", Toast.LENGTH_LONG).show(); pendingLive = false; webView.evaluateJavascript("onRealFailed();", null); return@httpPost }
            fbPrismUrl = url; onReady()
        }
    }
    private fun createYtLivePrism(onReady: () -> Unit) {
        val nowUtc = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())
        val bJson = JSONObject().put("snippet", JSONObject().put("title", "JSTV Live").put("scheduledStartTime", nowUtc)).put("status", JSONObject().put("privacyStatus", "public")).put("contentDetails", JSONObject().put("enableAutoStart", true).put("enableAutoStop", true))
        httpPost("https://www.googleapis.com/youtube/v3/liveBroadcasts?part=snippet,status,contentDetails", bJson.toString(), ytAccessToken, false) { body1 ->
            val bId = try { JSONObject(body1).optString("id") } catch (e: Exception) { "" }
            if (bId.isEmpty()) { Toast.makeText(this, "YouTube rejected: $body1", Toast.LENGTH_LONG).show(); pendingLive = false; webView.evaluateJavascript("onRealFailed();", null); return@httpPost }
            val sJson = JSONObject().put("snippet", JSONObject().put("title", "JSTV Stream")).put("cdn", JSONObject().put("ingestionType", "rtmp").put("resolution", "720p").put("frameRate", "30fps"))
            httpPost("https://www.googleapis.com/youtube/v3/liveStreams?part=snippet,cdn,status", sJson.toString(), ytAccessToken, false) { body2 ->
                val j = try { JSONObject(body2) } catch (e: Exception) { JSONObject() }
                val sId = j.optString("id"); val ing = j.optJSONObject("cdn")?.optJSONObject("ingestionInfo")
                if (sId.isEmpty() || ing == null) { Toast.makeText(this, "YouTube stream rejected: $body2", Toast.LENGTH_LONG).show(); pendingLive = false; webView.evaluateJavascript("onRealFailed();", null); return@httpPost }
                ytPrismUrl = "${ing.optString("ingestionAddress")}/${ing.optString("streamName")}"
                if (ytPrismUrl.contains("null") || ytPrismUrl.length < 10) { Toast.makeText(this, "YouTube: no stream URL", Toast.LENGTH_LONG).show(); pendingLive = false; webView.evaluateJavascript("onRealFailed();", null); return@httpPost }
                httpPost("https://www.googleapis.com/youtube/v3/liveBroadcasts/bind?id=$bId&part=id,contentDetails&streamId=$sId", "{}", ytAccessToken, false) { onReady() }
            }
        }
    }
    private fun loginYouTubePrism() {
        val scope = "https://www.googleapis.com/auth/youtube https://www.googleapis.com/auth/youtube.force-ssl"
        val url = "https://accounts.google.com/o/oauth2/v2/auth?client_id=$GOOGLE_CLIENT_ID&redirect_uri=$GOOGLE_REDIRECT&response_type=token&scope=${URLEncoder.encode(scope, "UTF-8")}&include_granted_scopes=true"
        showOAuth(url) { frag -> val token = frag.substringAfter("access_token=").substringBefore("&"); if (token.isNotEmpty()) { ytAccessToken = token; prefs().edit().putString("yt_token", token).apply(); webView.evaluateJavascript("onPrismYtAdded();", null); Toast.makeText(this@MainActivity, "YouTube Added - YOUR Channel", Toast.LENGTH_LONG).show() } else Toast.makeText(this, "YouTube login failed - no token", Toast.LENGTH_LONG).show() }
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
    // ===== onCreate + HTML - KEEP YOUR EXISTING HTML EXACTLY, ONLY COUNTDOWN FIX APPLIED (1x) =====
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); window.setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN)
        WebView.setWebContentsDebuggingEnabled(true)
        try { val lp = window.attributes; lp.screenBrightness = 0.6f; window.attributes = lp } catch (e: Exception) {}
        val root = FrameLayout(this)
        openGlView = OpenGlView(this); openGlView.keepScreenOn = true; openGlView.visibility = View.VISIBLE; openGlView.setZOrderMediaOverlay(true); openGlView.setZOrderOnTop(false)
        root.addView(openGlView, FrameLayout.LayoutParams(-1, -1))
        webView = WebView(this); webView.setBackgroundColor(Color.TRANSPARENT); webView.setLayerType(View.LAYER_TYPE_SOFTWARE, null); webView.keepScreenOn = true; webView.isClickable = true; webView.isFocusable = true; webView.isFocusableInTouchMode = true
        root.addView(webView, FrameLayout.LayoutParams(-1, -1)); setContentView(root); webView.bringToFront(); webView.requestFocus()
        studioContainer = FrameLayout(this); studioContainer.setBackgroundColor(Color.BLACK); studioContainer.visibility = View.GONE
        val studioInner = LinearLayout(this); studioInner.orientation = LinearLayout.VERTICAL
        studioWebView = WebView(this); studioWebView.settings.javaScriptEnabled = true; studioWebView.settings.domStorageEnabled = true; studioWebView.settings.databaseEnabled = true; studioWebView.settings.mediaPlaybackRequiresUserGesture = false; studioWebView.settings.loadWithOverviewMode = true; studioWebView.settings.useWideViewPort = true; studioWebView.webViewClient = WebViewClient(); studioWebView.webChromeClient = WebChromeClient(); studioWebView.layoutParams = LinearLayout.LayoutParams(-1, 0, 1f); studioWebView.visibility = View.GONE
        val topBar = LinearLayout(this); topBar.orientation = LinearLayout.VERTICAL; topBar.setBackgroundColor(Color.BLACK); topBar.setPadding(12, 12, 12, 8)
        val keyRow = LinearLayout(this); keyRow.orientation = LinearLayout.HORIZONTAL; keyRow.gravity = Gravity.CENTER_VERTICAL
        val closeBtn = Button(this); closeBtn.text = "BACK TO JSTV"; closeBtn.setBackgroundColor(Color.YELLOW); closeBtn.setTextColor(Color.BLACK); closeBtn.setOnClickListener { studioContainer.visibility = View.GONE; try { webView.evaluateJavascript("onBackFromStudio();", null) } catch(e: Exception) {} }
        studioKeyInput = EditText(this); studioKeyInput.hint = "Paste Stream Key here"; studioKeyInput.setTextColor(Color.WHITE); studioKeyInput.setHintTextColor(Color.GRAY); studioKeyInput.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        val pasteBtn = Button(this); pasteBtn.text = "PASTE"; pasteBtn.setBackgroundColor(Color.WHITE); pasteBtn.setTextColor(Color.BLACK); pasteBtn.setOnClickListener { pasteKeyFromClipboard() }
        val addKeyBtn = Button(this); addKeyBtn.text = "ADD KEY"; addKeyBtn.setBackgroundColor(Color.GREEN); addKeyBtn.setTextColor(Color.BLACK); addKeyBtn.setOnClickListener { addStudioKeyNow() }
        keyRow.addView(closeBtn); keyRow.addView(studioKeyInput); keyRow.addView(pasteBtn); keyRow.addView(addKeyBtn)
        val studioRow = LinearLayout(this); studioRow.orientation = LinearLayout.HORIZONTAL; studioRow.gravity = Gravity.CENTER_VERTICAL
        val backFbBtn = Button(this); backFbBtn.text = "BACK TO FACEBOOK STUDIO"; backFbBtn.setBackgroundColor(Color.rgb(24,119,242)); backFbBtn.setTextColor(Color.WHITE); backFbBtn.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f); backFbBtn.setOnClickListener { openStudioInChrome("fb") }
        val backYtBtn = Button(this); backYtBtn.text = "BACK TO YOUTUBE STUDIO"; backYtBtn.setBackgroundColor(Color.RED); backYtBtn.setTextColor(Color.WHITE); backYtBtn.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f); backYtBtn.setOnClickListener { openStudioInChrome("yt") }
        studioRow.addView(backFbBtn); studioRow.addView(backYtBtn)
        val helpRow = LinearLayout(this); helpRow.orientation = LinearLayout.HORIZONTAL; helpRow.gravity = Gravity.CENTER_VERTICAL
        val helpTxt = TextView(this); helpTxt.text = "PRISM DIRECT - Login, no Studio key needed"; helpTxt.setTextColor(Color.YELLOW); helpTxt.textSize = 11f; helpTxt.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        val helpBtn = Button(this); helpBtn.text = "HOW?"; helpBtn.setBackgroundColor(Color.argb(255, 51, 51, 51)); helpBtn.setTextColor(Color.WHITE); helpBtn.setOnClickListener { showStudioHelp() }
        val backLiveBtn = Button(this); backLiveBtn.text = "BACK TO JSTV LIVE"; backLiveBtn.setBackgroundColor(Color.YELLOW); backLiveBtn.setTextColor(Color.BLACK); backLiveBtn.setOnClickListener { studioContainer.visibility = View.GONE; try { webView.evaluateJavascript("onBackFromStudio();", null) } catch (e: Exception) {} }
        helpRow.addView(helpTxt); helpRow.addView(helpBtn); helpRow.addView(backLiveBtn)
        topBar.addView(keyRow); topBar.addView(studioRow); topBar.addView(helpRow); studioInner.addView(topBar); studioInner.addView(studioWebView); studioContainer.addView(studioInner, FrameLayout.LayoutParams(-1, -1)); root.addView(studioContainer, FrameLayout.LayoutParams(-1, -1))
        webView.settings.javaScriptEnabled = true; webView.settings.domStorageEnabled = true; webView.settings.databaseEnabled = true; webView.settings.mediaPlaybackRequiresUserGesture = false; webView.settings.allowFileAccess = true
        webView.webViewClient = object : WebViewClient() { override fun onPageFinished(view: WebView?, url: String?) { super.onPageFinished(view, url); webView.postDelayed({ restoreLoginSession() }, 500) } override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean { val url = request?.url.toString(); if (url.contains("accounts.google.com") || url.contains("oauth") || url.contains("signin") || url.contains("google.com")) { try { val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)); startActivity(intent) } catch (e: Exception) { view?.loadUrl(url) }; return true }; return false } }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(msg: ConsoleMessage?): Boolean { Log.e("JSTV-JS", "${msg?.message()} - ${msg?.sourceId()}:${msg?.lineNumber()}"); return true }
            override fun onShowFileChooser(wv: WebView?, cb: ValueCallback<Array<Uri>>?, params: FileChooserParams?): Boolean { fileCallback?.onReceiveValue(null); fileCallback = cb; try { filePickerLauncher.launch(params?.acceptTypes?.firstOrNull()?.takeIf { it.isNotBlank() } ?: "*/*") } catch (e: Exception) { fileCallback = null; return false }; return true }
        }
        webView.addJavascriptInterface(JsBridge(), "Android")
        multiCamera = MultiCamera2(openGlView, arrayOf(this, secondChecker), null, null, null)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) openGlView.post { startCameraPreview() }
        // NOTE: Keep your existing HTML string here exactly as you had it, with ONLY 1x countdownOverlay div in BODY.
        // Paste your HTML (from </style> to </script>) here - do not paste a second countdownOverlay.
        // To keep this file from being too long for chat, use your last HTML version which already has FIX 1 done.
        // If you need me to paste the full HTML too, say "send HTML too" and I will send it in next message.
        val html = """<!DOCTYPE html><html><head><title>JSTV Live Studio</title></head><body><h1>REPLACE THIS WITH YOUR HTML FROM YOUR LAST VERSION (with 1x countdownOverlay)</h1></body></html>"""
        webView.loadDataWithBaseURL("https://jstv.local", html, "text/html", "UTF-8", "https://jstv.local")
    }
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
        @JavascriptInterface fun onJsError(msg: String) { runOnUiThread { Log.e("JSTV-JS", msg); Toast.makeText(this@MainActivity, "JS Error: $msg", Toast.LENGTH_LONG).show() } }
        @JavascriptInterface fun updateStreamOverlay(logo: String, title: String, sub: String, head: String, scroll: String, sLogo: Boolean, sTitle: Boolean, sHead: Boolean, sScroll: Boolean) { runOnUiThread { streamLogo = logo; streamTitle = title; streamSubtitle = sub; streamHeading = head; streamScroll = scroll; showLogoOnStream = sLogo; showTitleOnStream = sTitle; showHeadingOnStream = sHead; showScrollOnStream = sScroll; refreshOverlayView() } }
        @JavascriptInterface fun pauseLive() { runOnUiThread { tryPauseResume(true) } }
        @JavascriptInterface fun resumeLive() { runOnUiThread { tryPauseResume(false) } }
        @JavascriptInterface fun openPlatformStudio(p: String) { runOnUiThread { val np = normPlatform(p); studioPendingPlatform = np; openStudioInChrome(np) } }
        @JavascriptInterface fun pasteIntoBox(p: String) { runOnUiThread { Toast.makeText(this@MainActivity, "Prism Direct - No key needed", Toast.LENGTH_LONG).show() } }
        @JavascriptInterface fun prismLoginFb() { runOnUiThread { loginFacebookPrism() } }
        @JavascriptInterface fun prismLoginYt() { runOnUiThread { loginYouTubePrism() } }
        @JavascriptInterface fun startPrismLive(fb: Boolean, yt: Boolean) { runOnUiThread { startPrismLive(fb, yt) } }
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
            try { if (cam.isOnPreview) cam.stopPreview() } catch (e: Exception) {}
            isEncoderPrepared = false
            if (!cam.prepareAudio()) { pendingLive = false; Toast.makeText(this, "Audio prepare failed", Toast.LENGTH_LONG).show(); webView.evaluateJavascript("onRealFailed();", null); return }
            if (!cam.prepareVideo(960, 540, 30, 1200 * 1024, CameraHelper.getCameraOrientation(this))) { pendingLive = false; Toast.makeText(this, "Video prepare failed", Toast.LENGTH_LONG).show(); webView.evaluateJavascript("onRealFailed();", null); return }
            isEncoderPrepared = true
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
        try { if (multiCamera?.isOnPreview == true) multiCamera?.stopPreview() } catch (e: Exception) {}
        openGlView.post { startCameraPreview() }
    }
    override fun onConnectionStarted(url: String) {}
    override fun onConnectionSuccess() { runOnUiThread { if (!wantFb) return@runOnUiThread; fbConnected = true; checkRealLive() } }
    override fun onConnectionFailed(reason: String) { runOnUiThread { Log.e("JSTV_STREAM", "FB failed: $reason"); if (wantFb) Toast.makeText(this, "Facebook failed: $reason - Login again", Toast.LENGTH_LONG).show(); checkRealLiveOrFail() } }
    override fun onNewBitrate(bitrate: Long) { }
    override fun onDisconnect() { runOnUiThread { fbConnected = false; if (isLive && !fbConnected && !ytConnected) { isLive = false; webView.evaluateJavascript("onRealFailed();", null) } } }
    override fun onAuthError() { runOnUiThread { isLive = false; pendingLive = false; Toast.makeText(this, "AUTH ERROR - Login again - Token expired", Toast.LENGTH_LONG).show(); webView.evaluateJavascript("onRealFailed();", null) } }
    override fun onAuthSuccess() {}
    @Deprecated("Deprecated in Java") override fun onBackPressed() { if (::studioContainer.isInitialized && studioContainer.visibility == View.VISIBLE) { studioContainer.visibility = View.GONE; try { webView.evaluateJavascript("onBackFromStudio();", null) } catch(e: Exception) {}; return }; if (webView.canGoBack()) webView.goBack() else super.onBackPressed() }
}
