package com.jsomi.jstv
import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.Gravity
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.firebase.auth.FirebaseAuth
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.video.CameraHelper
import com.pedro.library.rtmp.RtmpCamera2
import com.pedro.library.view.OpenGlView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.security.SecureRandom
class MainActivity : ComponentActivity(), ConnectChecker {
    private lateinit var webView: WebView
    private lateinit var openGlView: OpenGlView
    private var rtmpCamera: RtmpCamera2? = null
    private var rtmpCamera2: RtmpCamera2? = null
    private var isLive = false
    private var pendingLive = false
    private var isLive2 = false
    private var currentFacing = CameraHelper.Facing.BACK
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var jstvUserId = ""
    private var jstvUserEmail = ""
    private var jstvUserName = ""
    private var pendingAuthMode = "signin"
    private val firebaseAuth by lazy { FirebaseAuth.getInstance() }
    private lateinit var studioWebView: WebView
    private lateinit var studioContainer: FrameLayout
    private var streamLogo = "JSTV"
    private var streamTitle = "Mtume Kevin Liyayi"
    private var streamSubtitle = "Jehovah Shammah TV"
    private var streamHeading = "SUNDAY SERVICE LIVE"
    private var streamScroll = "Jehovah Shammah - The Lord is There - Ezekiel 48:35 - Welcome to JSTV Live"
    private var showLogoOnStream = false
    private var showTitleOnStream = false
    private var showHeadingOnStream = false
    private var showScrollOnStream = false
    private var overlayView: LinearLayout? = null
    private var overlayLogoTv: TextView? = null
    private var overlayTitleTv: TextView? = null
    private var overlayHeadingTv: TextView? = null
    private var overlayScrollTv: TextView? = null
    private fun buildOverlayView(): LinearLayout {
        if (overlayView != null) return overlayView!!
        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setBackgroundColor(Color.TRANSPARENT)
        val logo = TextView(this); logo.text = streamLogo; logo.textSize = 28f; logo.setTypeface(null, Typeface.BOLD); logo.setTextColor(Color.YELLOW); logo.setBackgroundColor(Color.TRANSPARENT); logo.setPadding(20, 10, 20, 10)
        val title = TextView(this); title.text = streamTitle + "\n" + streamSubtitle; title.textSize = 20f; title.setTypeface(null, Typeface.BOLD); title.setTextColor(Color.WHITE); title.setBackgroundColor(Color.argb(150, 0, 0, 0)); title.setPadding(20, 10, 20, 10)
        val head = TextView(this); head.text = streamHeading; head.textSize = 22f; head.setTypeface(null, Typeface.BOLD); head.setTextColor(Color.WHITE); head.setBackgroundColor(Color.argb(150, 0, 0, 0)); head.gravity = Gravity.CENTER; head.setPadding(20, 10, 20, 10)
        val scroll = TextView(this); scroll.text = streamScroll; scroll.textSize = 16f; scroll.setTextColor(Color.WHITE); scroll.setBackgroundColor(Color.argb(150, 0, 0, 0)); scroll.setPadding(20, 8, 20, 8)
        overlayLogoTv = logo; overlayTitleTv = title; overlayHeadingTv = head; overlayScrollTv = scroll
        layout.addView(logo); layout.addView(head); layout.addView(title); layout.addView(scroll)
        layout.measure(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        layout.layout(0, 0, 1280, 720)
        overlayView = layout
        return layout
    }
    private fun refreshOverlayView() {
        try {
            overlayLogoTv?.text = streamLogo
            overlayTitleTv?.text = streamTitle + "\n" + streamSubtitle
            overlayHeadingTv?.text = streamHeading
            overlayScrollTv?.text = streamScroll
            overlayLogoTv?.visibility = if (showLogoOnStream) android.view.View.VISIBLE else android.view.View.GONE
            overlayTitleTv?.visibility = if (showTitleOnStream) android.view.View.VISIBLE else android.view.View.GONE
            overlayHeadingTv?.visibility = if (showHeadingOnStream) android.view.View.VISIBLE else android.view.View.GONE
            overlayScrollTv?.visibility = if (showScrollOnStream) android.view.View.VISIBLE else android.view.View.GONE
            overlayView?.measure(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            overlayView?.layout(0, 0, 1280, 720)
            overlayView?.invalidate()
        } catch (e: Exception) {}
    }
    private fun applyOverlaysToStream(cam: RtmpCamera2?) {
        if (cam == null) return
        try {
            if (!showLogoOnStream && !showTitleOnStream && !showHeadingOnStream && !showScrollOnStream) return
            val view = buildOverlayView()
            refreshOverlayView()
            val filterClass = Class.forName("com.pedro.encoder.input.gl.render.filters.AndroidViewFilterRender")
            val filter = filterClass.getDeclaredConstructor().newInstance()
            val setView = filterClass.getMethod("setView", android.view.View::class.java)
            setView.invoke(filter, view)
            val glInterfaceMethod = cam.javaClass.methods.firstOrNull { it.name == "getGlInterface" } ?: return
            val glInterface = glInterfaceMethod.invoke(cam) ?: return
            val setFilter = glInterface.javaClass.methods.firstOrNull { it.name == "setFilter" && it.parameterTypes.size == 1 } ?: return
            setFilter.invoke(glInterface, filter)
        } catch (e: Exception) {}
    }
    private val secondChecker = object : ConnectChecker {
        override fun onConnectionStarted(url: String) {}
        override fun onConnectionSuccess() { runOnUiThread { isLive2 = true; Toast.makeText(this@MainActivity, "✅ 2ND STREAM LIVE - JSTV DIRECT", Toast.LENGTH_LONG).show() } }
        override fun onConnectionFailed(reason: String) { runOnUiThread { isLive2 = false; Toast.makeText(this@MainActivity, "2nd stream failed: $reason", Toast.LENGTH_LONG).show() } }
        override fun onNewBitrate(bitrate: Long) { if (bitrate > 0 && !isLive2) { isLive2 = true } }
        override fun onDisconnect() { isLive2 = false }
        override fun onAuthError() { runOnUiThread { Toast.makeText(this@MainActivity, "❌ 2nd stream AUTH ERROR - Wrong Key", Toast.LENGTH_LONG).show() } }
        override fun onAuthSuccess() {}
    }
    private val filePickerLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri -> fileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null); fileCallback = null }
    // ONLY CHANGE - PERMISSION ORDER: 1.Camera -> 2.Mic -> 3.Notifications -> Camera opens
    private val cameraPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
    private val micPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openGlView.post { startCameraPreview() }
        }
    }
    private val notificationPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        openGlView.post { startCameraPreview() }
    }
    private fun askPermissionsInOrder() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        } else if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else if (android.os.Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openGlView.post { startCameraPreview() }
        }
    }
    private fun prefs() = getSharedPreferences("jstv_users", MODE_PRIVATE)
    private fun saveLastLogin() { prefs().edit().putString("last_jstv_uid", jstvUserId).putString("last_jstv_email", jstvUserEmail).putString("last_jstv_name", jstvUserName).apply() }
    private fun isValidEmail(e: String): Boolean = e.contains("@") && e.contains(".") && e.length > 5
    private fun doEmailAuth(mode: String, name: String, email: String, pass: String) {
        if (!isValidEmail(email)) { Toast.makeText(this, "Enter valid email", Toast.LENGTH_LONG).show(); return }
        if (pass.length < 6) { Toast.makeText(this, "Password must be 6+ characters", Toast.LENGTH_LONG).show(); return }
        if (mode == "signup" && name.isBlank()) { Toast.makeText(this, "Enter your name for Sign Up", Toast.LENGTH_LONG).show(); return }
        if (mode == "signup") {
            firebaseAuth.createUserWithEmailAndPassword(email, pass).addOnSuccessListener { result ->
                val user = result.user!!; jstvUserId = user.uid; jstvUserEmail = user.email ?: email; jstvUserName = name.ifBlank { email.substringBefore("@") }
                prefs().edit().putBoolean("registered_${user.uid}", true).apply(); saveLastLogin()
                val args = listOf(jstvUserName, jstvUserEmail, "signup", "true", "false").joinToString(",") { JSONObject.quote(it) }
                webView.evaluateJavascript("onGoogleLogin($args);", null); Toast.makeText(this, "Account created for $jstvUserEmail", Toast.LENGTH_SHORT).show()
            }.addOnFailureListener { e ->
                val m = e.message ?: ""
                if (m.contains("already in use")) Toast.makeText(this, "You already have an account - Tap Sign In with Email, NOT Sign Up", Toast.LENGTH_LONG).show()
                else Toast.makeText(this, "Sign Up failed: $m", Toast.LENGTH_LONG).show()
            }
        } else {
            firebaseAuth.signInWithEmailAndPassword(email, pass).addOnSuccessListener { result ->
                val user = result.user!!; jstvUserId = user.uid; jstvUserEmail = user.email ?: email; jstvUserName = user.displayName ?: email.substringBefore("@"); saveLastLogin()
                val args = listOf(jstvUserName, jstvUserEmail, "signin", "false", "false").joinToString(",") { JSONObject.quote(it) }
                webView.evaluateJavascript("onGoogleLogin($args);", null); Toast.makeText(this, "Welcome back $jstvUserEmail", Toast.LENGTH_SHORT).show()
            }.addOnFailureListener { e ->
                val m = e.message ?: ""
                if (m.contains("incorrect") || m.contains("invalid") || m.contains("credential")) Toast.makeText(this, "Wrong password - Tap Forgot Password to reset it", Toast.LENGTH_LONG).show()
                else Toast.makeText(this, "Sign In failed: $m", Toast.LENGTH_LONG).show()
            }
        }
    }
    private fun doForgotPassword(email: String) {
        if (!isValidEmail(email)) { Toast.makeText(this, "Enter your email first", Toast.LENGTH_LONG).show(); return }
        firebaseAuth.sendPasswordResetEmail(email).addOnSuccessListener { Toast.makeText(this, "Reset link sent to $email", Toast.LENGTH_LONG).show() }.addOnFailureListener { Toast.makeText(this, "Reset failed: ${it.message}", Toast.LENGTH_LONG).show() }
    }
    private fun doSignOut() {
        try { firebaseAuth.signOut() } catch (e: Exception) {}
        jstvUserId = ""; jstvUserEmail = ""; jstvUserName = ""
        prefs().edit().remove("last_jstv_uid").remove("last_jstv_email").remove("last_jstv_name").apply()
        webView.evaluateJavascript("onLoggedOut();", null); Toast.makeText(this, "Signed out", Toast.LENGTH_SHORT).show()
    }
    private fun tryAutoLogin() {
        val lastUid = prefs().getString("last_jstv_uid", "") ?: ""; val lastEmail = prefs().getString("last_jstv_email", "") ?: ""; val lastName = prefs().getString("last_jstv_name", "") ?: ""
        val fbUser = try { firebaseAuth.currentUser } catch (e: Exception) { null }
        if (lastUid.isNotBlank() && lastEmail.isNotBlank() && (fbUser == null || fbUser.uid == lastUid)) {
            jstvUserId = lastUid; jstvUserEmail = lastEmail; jstvUserName = lastName
            val args = listOf(jstvUserName, jstvUserEmail, "signin", "false", "false").joinToString(",") { JSONObject.quote(it) }
            webView.evaluateJavascript("onGoogleLogin($args);", null)
        }
    }
    private fun doGoogleLogin(forcePicker: Boolean, mode: String = "signin") {
        pendingAuthMode = mode
        Toast.makeText(this, "Choose an account to continue to JSTV Live", Toast.LENGTH_SHORT).show()
        val nonce = Base64.encodeToString(SecureRandom().generateSeed(32), Base64.NO_WRAP or Base64.URL_SAFE)
        val googleIdOption = GetGoogleIdOption.Builder().setFilterByAuthorizedAccounts(!forcePicker).setServerClientId("963989598148-7d0dspfualn2dm9b47eru19lhp0s5dpt.apps.googleusercontent.com").setAutoSelectEnabled(false).setNonce(nonce).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
        val cm = CredentialManager.create(this)
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val result = cm.getCredential(this@MainActivity, request)
                val idToken = result.credential.data.getString("idToken") ?: ""
                val payload = idToken.split(".")[1]
                val data = JSONObject(String(Base64.decode(payload, Base64.URL_SAFE)))
                val tmpId = data.optString("sub"); val tmpEmail = data.optString("email"); val tmpName = data.optString("name")
                val isRegistered = prefs().getBoolean("registered_$tmpId", false)
                runOnUiThread {
                    if (mode == "signup") {
                        if (isRegistered) { jstvUserId = tmpId; jstvUserEmail = tmpEmail; jstvUserName = tmpName; saveLastLogin(); Toast.makeText(this@MainActivity, "You already have an account - Tap Sign In", Toast.LENGTH_LONG).show(); val args = listOf(tmpName, tmpEmail, "signup", "false", "false").joinToString(",") { JSONObject.quote(it) }; webView.evaluateJavascript("onGoogleLogin($args);", null) }
                        else { prefs().edit().putBoolean("registered_$tmpId", true).apply(); jstvUserId = tmpId; jstvUserEmail = tmpEmail; jstvUserName = tmpName; saveLastLogin(); Toast.makeText(this@MainActivity, "Account created for $tmpEmail", Toast.LENGTH_SHORT).show(); val args = listOf(tmpName, tmpEmail, "signup", "true", "false").joinToString(",") { JSONObject.quote(it) }; webView.evaluateJavascript("onGoogleLogin($args);", null) }
                    } else {
                        if (!isRegistered) { Toast.makeText(this@MainActivity, "No account found - Please Sign Up first", Toast.LENGTH_LONG).show(); val args = listOf(tmpName, tmpEmail, "signin", "true", "true").joinToString(",") { JSONObject.quote(it) }; webView.evaluateJavascript("onGoogleLogin($args);", null) }
                        else { jstvUserId = tmpId; jstvUserEmail = tmpEmail; jstvUserName = tmpName; saveLastLogin(); Toast.makeText(this@MainActivity, "Welcome back $tmpEmail", Toast.LENGTH_SHORT).show(); val args = listOf(tmpName, tmpEmail, "signin", "false", "false").joinToString(",") { JSONObject.quote(it) }; webView.evaluateJavascript("onGoogleLogin($args);", null) }
                    }
                }
            } catch (e: GetCredentialException) { runOnUiThread { val m = e.message ?: ""; if (m.contains("cancelled") || m.contains("Canceled")) Toast.makeText(this@MainActivity, "You closed Google picker - Tap again and choose your Gmail", Toast.LENGTH_LONG).show(); else Toast.makeText(this@MainActivity, "Google login failed: $m", Toast.LENGTH_LONG).show() } }
            catch (e: Exception) { runOnUiThread { Toast.makeText(this@MainActivity, "Login error: ${e.message}", Toast.LENGTH_LONG).show() } }
        }
    }
    private fun doFacebookLogin() {
        Toast.makeText(this, "Continue with Facebook - JSTV: Use Google or Email for now, Facebook login coming", Toast.LENGTH_LONG).show()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN)
        val root = FrameLayout(this)
        openGlView = OpenGlView(this)
        openGlView.keepScreenOn = true
        root.addView(openGlView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        webView = WebView(this)
        webView.setBackgroundColor(Color.TRANSPARENT)
        webView.keepScreenOn = true
        root.addView(webView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        setContentView(root)
        studioContainer = FrameLayout(this)
        studioContainer.setBackgroundColor(Color.BLACK)
        studioContainer.visibility = android.view.View.GONE
        studioWebView = WebView(this)
        studioWebView.settings.javaScriptEnabled = true
        studioWebView.settings.domStorageEnabled = true
        studioWebView.settings.databaseEnabled = true
        studioWebView.settings.mediaPlaybackRequiresUserGesture = false
        studioWebView.webViewClient = WebViewClient()
        studioWebView.webChromeClient = WebChromeClient()
        studioContainer.addView(studioWebView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val closeBtn = android.widget.Button(this)
        closeBtn.text = "⬅ BACK TO JSTV - PASTE KEY HERE"
        closeBtn.setBackgroundColor(Color.YELLOW)
        closeBtn.setTextColor(Color.BLACK)
        closeBtn.setOnClickListener { studioContainer.visibility = android.view.View.GONE; try { webView.evaluateJavascript("onBackFromStudio();", null) } catch(e: Exception) {} }
        studioContainer.addView(closeBtn, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        root.addView(studioContainer, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.databaseEnabled = true
        webView.settings.mediaPlaybackRequiresUserGesture = false
        webView.settings.allowFileAccess = true
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(wv: WebView?, cb: ValueCallback<Array<Uri>>?, params: FileChooserParams?): Boolean {
                fileCallback?.onReceiveValue(null); fileCallback = cb
                try { filePickerLauncher.launch(params?.acceptTypes?.firstOrNull()?.takeIf { it.isNotBlank() } ?: "*/*") } catch (e: Exception) { fileCallback = null; return false }
                return true
            }
        }
        webView.addJavascriptInterface(JsBridge(), "Android")
        rtmpCamera = RtmpCamera2(openGlView, this)
        rtmpCamera2 = RtmpCamera2(openGlView, secondChecker)
        val perms = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (perms.any { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }) { /* Wait for OK on p2 - ask in order 1.Camera 2.Mic 3.Notifications */ } else { openGlView.post { startCameraPreview() } }
        val html = """
        <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no"><title>JSTV Live Studio</title>
        <style>*{box-sizing:border-box;margin:0}html,body{background:transparent !important;color:#fff;font-family:Arial;overflow-x:hidden}
        .page{display:none;min-height:100vh;padding:20px;background:#000}.show{display:block}
        #p1{background:#000 !important}
        #p2{background:#fff !important;color:#111 !important}
        #p3{background:#000 !important}
        #p4{background:transparent !important}
        .logo{width:90px;height:90px;background:gold;border-radius:50%;margin:30px auto 10px;display:flex;align-items:center;justify-content:center;font-size:30px;color:#000;font-weight:bold}
        .btn{width:100%;padding:15px;border-radius:30px;border:0;background:#fff;color:#000;font-weight:bold;margin:8px 0;font-size:16px}
        .btn-dark{background:#222;color:#fff}.btn-blue{background:#8ab4f8}.btn-green{background:#00ff88;color:#000}
        .card{background:#1a1a1a;border-radius:14px;padding:14px;margin:10px 0}
        input,select{width:100%;padding:12px;border-radius:10px;background:#222;color:#fff;border:1px solid #333;margin:6px 0}
        input[type=color]{height:44px;padding:4px} input[type=range]{padding:0}
        .big{width:100%;padding:16px;background:red;color:#fff;border:0;border-radius:14px;font-size:18px;font-weight:bold}
        .top{position:fixed;top:0;width:100%;display:flex;justify-content:space-between;padding:14px;z-index:10}
        .icon{width:42px;height:42px;background:rgba(0,0,0,.6);border-radius:50%;display:flex;align-items:center;justify-content:center;font-size:18px}
        .center{position:fixed;bottom:78px;left:50%;transform:translateX(-50%);display:flex;align-items:center;gap:16px;z-index:10}
        .ready{background:#fff;color:#000;border:0;padding:14px 40px;border-radius:30px;font-size:18px;font-weight:bold}
        .tabs{position:fixed;bottom:0;width:100%;display:flex;justify-content:space-around;padding:14px 10px 22px;background:linear-gradient(transparent,rgba(0,0,0,.85));z-index:10}
        .tabs button{border:0;background:transparent;color:#888;font-size:14px;font-weight:bold}.tabs button.on{color:#fff}
        .overlay{display:none;position:fixed;inset:0;background:rgba(0,0,0,.93);z-index:50;padding:20px;overflow-y:auto}
        .overlay2{display:none;position:fixed;inset:0;background:#111;z-index:60;padding:20px;overflow-y:auto}
        #liveBadge{display:none;position:fixed;top:14px;left:14px;background:red;padding:6px 12px;border-radius:20px;font-weight:bold;z-index:30}
        #liveBar{display:none;position:fixed;top:12px;right:12px;gap:8px;z-index:30}
        #liveBar button{border:0;border-radius:20px;padding:8px 14px;font-weight:bold;font-size:13px}
        #endBtn{background:red;color:#fff}
        #fileSwitchBtn{background:#fff;color:#000}
        #fileSwitchBtn.on{background:gold;color:#000}
        body.live-mode,body.clean-preview{overflow:hidden !important}
        body.live-mode .top,body.live-mode .center,body.live-mode .tabs,body.live-mode #studioPage,body.live-mode #channelsPage,body.live-mode #destinationPage,body.live-mode #quickPanel,body.clean-preview .top,body.clean-preview .center,body.clean-preview .tabs,body.clean-preview #studioPage,body.clean-preview #channelsPage,body.clean-preview #destinationPage,body.clean-preview #quickPanel{display:none !important}
        body.live-mode #p4,body.clean-preview #p4{padding:0 !important;position:fixed !important;inset:0 !important}
        body.live-mode #liveBadge{display:block !important;top:12px !important;left:12px !important;font-size:15px !important;padding:8px 14px !important}
        body.live-mode #liveBar{display:flex !important;top:12px !important;right:12px !important}
        body.live-mode .drag,body.clean-preview .drag{display:block !important;z-index:25 !important}
        body.live-mode #ovLogo,body.clean-preview #ovLogo{display:flex !important}
        body.live-mode #ovTitle,body.clean-preview #ovTitle{display:block !important}
        body.live-mode #ovHeading,body.clean-preview #ovHeading{display:block !important}
        body.live-mode #ovScroll,body.clean-preview #ovScroll{display:block !important}
        body.clean-preview #previewBar{display:flex !important}
        #previewBar{display:none;position:fixed;top:12px;right:12px;z-index:40}
        #previewBar button{background:#fff;color:#000;border:0;border-radius:20px;padding:8px 14px;font-weight:bold}
        .drag{position:fixed;z-index:25;touch-action:none;cursor:move;user-select:none}
        .drag.selected{outline:2px dashed gold}
        @keyframes scrollX{0%{transform:translateX(0)}100%{transform:translateX(-50%)}}
        .scrollInner{display:inline-block;white-space:nowrap;animation:scrollX 15s linear infinite;animation-iteration-count:infinite !important}
        .smallBtn{padding:8px 12px;border-radius:20px;border:0;font-weight:bold;margin:4px 2px}
        .onScreenItem{background:#222;border:1px solid #00ff88;border-radius:10px;padding:10px;margin:6px 0;display:flex;justify-content:space-between;align-items:center}
        .destRow{background:#222;border-radius:12px;padding:12px;margin:8px 0}
        .check{width:22px;height:22px;accent-color:#00ff88}
        .linkBtn{background:transparent;color:#8ab4f8;border:0;text-decoration:underline;font-size:14px;padding:8px;width:100%}
        .prismRow{display:flex;align-items:flex-start;gap:12px;padding:14px 0;border-bottom:1px solid #eee}
        .prismIcon{width:44px;height:44px;min-width:44px;border-radius:10px;background:#f2f2f2;display:flex;align-items:center;justify-content:center;font-size:22px}
        .fbBtn{background:#1877F2;color:#fff !important}
        .googleBtn{background:#fff;color:#111 !important;border:1px solid #ddd !important}
        </style></head><body>
        <div id="p1" class="page show"><div class="logo">JSTV</div><h1 style="text-align:center">JSTV</h1><p style="text-align:center;color:#aaa">Jehovah Shammah TV<br>Broadcast Studio</p><button class="btn" onclick="show('p2')">START</button></div>
        <div id="p2" class="page"><div style="text-align:center;padding:20px 10px 10px"><div style="width:64px;height:64px;background:gold;border-radius:50%;margin:0 auto 12px;display:flex;align-items:center;justify-content:center;font-weight:bold;color:#000;font-size:18px">JSTV</div><h2 style="font-size:22px;color:#111">Please grant the following<br>permission to use JSTV app.</h2></div><div class="prismRow"><div class="prismIcon">📷</div><div><b style="color:#111">1. Camera (Required)</b><p style="color:#666;font-size:13px">Permission required for live streaming, video recording, and photo shoots.</p></div></div><div class="prismRow"><div class="prismIcon">🎤</div><div><b style="color:#111">2. Microphone (Required)</b><p style="color:#666;font-size:13px">Permission required for voice recording during live streaming and video shoots.</p></div></div><div class="prismRow"><div class="prismIcon">🔔</div><div><b style="color:#111">3. Notifications</b><p style="color:#666;font-size:13px">Permission required for the indication of information related to Live Streaming.</p></div></div><div style="padding:20px 0"><button class="btn" style="background:#111;color:#fff" onclick="requestJstvPermissions()">OK</button></div></div>
        <div id="p3" class="page"><div style="text-align:center;padding:10px 0 6px"><div style="width:56px;height:56px;background:gold;border-radius:50%;margin:0 auto 10px;display:flex;align-items:center;justify-content:center;font-weight:bold;color:#000;font-size:16px;box-shadow:0 4px 14px rgba(255,215,0,.4)">JSTV</div><h1 style="font-size:30px">JSTV Live Studio</h1><p style="color:#aaa;font-size:13px;margin:8px 0 18px">Powerful video production kit<br>for JSTV creators</p></div><button class="btn fbBtn" onclick="facebookLogin()">f &nbsp; Continue with Facebook</button><button class="btn googleBtn" onclick="googleLogin('signin')">G &nbsp; Google</button><p style="color:#666;font-size:12px;text-align:center;margin:14px 0 4px">---------------- OR ----------------</p><p style="color:#aaa;font-size:13px;text-align:center">JSTV login - Sign up / in with email</p><input id="authName" placeholder="Your Name (for Sign Up)"><input id="authEmail" placeholder="Email - e.g. you@gmail.com"><div style="display:flex;gap:6px"><input id="authPass" type="password" placeholder="Password - 6+ characters" style="flex:1"><button class="smallBtn" style="background:#333;color:#fff" onclick="togglePass()">👁</button></div><button class="btn btn-green" onclick="emailAuth('signup')">Sign Up with Email</button><button class="btn btn-blue" onclick="emailAuth('signin')">Sign In with Email</button><button class="linkBtn" onclick="forgotPassword()">Forgot Password? Send Reset Link</button><p id="loginStatus" style="color:#aaa;text-align:center">Not signed in - Login required</p><button class="btn btn-blue" onclick="enterStudio()">Enter Studio</button><br><button class="btn btn-dark" onclick="switchGoogleUser()">Switch Google Account</button><p style="color:#555;font-size:11px;text-align:center;margin-top:10px">To continue, Google will share your name, email and profile picture with JSTV Live.</p></div>
        <div id="p4" class="page" style="padding:0"><div id="liveBadge">● LIVE - JSTV DIRECT + SETUP IN VIDEO</div><div id="liveBar"><button id="fileSwitchBtn" onclick="switchToFile()">📁 FILE</button><button id="endBtn" onclick="endLive()">END ✕</button></div><div id="previewBar"><button onclick="togglePreview()">✕ EXIT PREVIEW</button></div>
        <div class="top"><div style="display:flex;gap:10px"><div class="icon" onclick="openQuick()">...</div><div class="icon" onclick="flip()">FLIP</div></div><div style="display:flex;gap:10px"><div class="icon" onclick="togglePreview()">👁 PREVIEW</div></div></div>
        <div id="ovLogo" class="drag" style="display:none;top:90px;left:14px;background:gold;color:#000;font-weight:bold;padding:8px 12px;border-radius:50%;width:56px;height:56px;align-items:center;justify-content:center;text-align:center;font-size:11px" onclick="selectOv('ovLogo')"><span id="ovLogoInner">JSTV</span><img id="ovLogoImg" style="display:none;width:100%;height:100%;object-fit:cover;border-radius:50%"></div>
        <div id="ovTitle" class="drag" style="display:none;top:170px;left:14px;background:rgba(0,0,0,.75);border-left:4px solid gold;padding:10px 14px;border-radius:8px" onclick="selectOv('ovTitle')"><b id="ovTitleText" contenteditable="true" style="font-size:18px">Mtume Kevin Liyayi</b><br><span id="ovTitleSub" contenteditable="true" style="color:gold;font-size:13px">Jehovah Shammah TV</span></div>
        <div id="ovHeading" class="drag" style="display:none;top:240px;left:14px;background:rgba(0,0,0,.7);padding:10px 14px;border-radius:8px;text-align:center" onclick="selectOv('ovHeading')"><b id="ovHeadingText" contenteditable="true" style="font-size:22px">SUNDAY SERVICE LIVE</b></div>
        <div id="ovScroll" class="drag" style="display:none;bottom:200px;left:0;width:100%;background:rgba(0,0,0,.7);padding:8px;overflow:hidden" onclick="selectOv('ovScroll')"><div class="scrollInner" id="ovScrollText" contenteditable="true" style="font-size:15px">📖 Jehovah Shammah - The Lord is There - Ezekiel 48:35 - Welcome to JSTV Live - 📖 Jehovah Shammah - The Lord is There - Ezekiel 48:35 - Welcome to JSTV Live - </div></div>
        <div id="ovFile" class="drag" style="display:none;top:300px;left:14px;background:#222;padding:10px;border-radius:12px;text-align:center" onclick="selectOv('ovFile')"><div id="ovFileText">📁 File Overlay</div><video id="ovVideo" style="display:none;width:200px;border-radius:10px" loop muted playsinline></video><img id="ovImage" style="display:none;width:200px;border-radius:10px"></div>
        <div class="center"><div class="icon" onclick="openStudio()">STUDIO</div><button class="ready" id="mainBtn" onclick="mainAction()">Ready</button><div class="icon" onclick="openChannels()">TV</div></div>
        <div class="tabs"><button class="on">LIVE - JSTV DIRECT + SETUP IN VIDEO</button></div></div>
        <div id="quickPanel" class="overlay"><h2>Quick Settings</h2><p id="quickUser">User: Not signed in</p><h3>Live History - Saved</h3><div id="historyListQuick"></div><button class="btn" onclick="switchGoogleUser()">Switch Google Account</button><button class="btn" style="background:red;color:#fff" onclick="signOut()">Sign Out - JSTV</button><button class="btn" onclick="document.getElementById('quickPanel').style.display='none'">Close</button></div>
        <div id="studioPage" class="overlay"><h2>My Studio - ✅ Setup Goes INTO Video <span style="float:right" onclick="closeStudio()">X</span></h2><p style="color:#00ff88">What you ADD TO SCREEN now goes INTO the video stream to Facebook/YouTube too.</p>
        <div class="card" style="border:2px solid #00ff88"><h3>📺 ON SCREEN NOW - IN STREAM TOO</h3><div id="onScreenList"><p style="color:#aaa">Nothing on screen yet. Tap ADD TO SCREEN below.</p></div><button class="btn btn-dark" onclick="clearAllOverlays()">Remove ALL From Screen + Stream</button></div>
        <div class="card"><b>1. LOGO - In Stream</b><br><label>Logo Text</label><input id="editLogoText" value="JSTV" oninput="setLogoText(this.value)"><label>Choose Logo File (Image)</label><input type="file" id="logoFileInput" accept="image/*" onchange="loadLogoFile(this)"><label>Size</label><input type="range" min="10" max="100" value="56" oninput="setOvSize('ovLogo',this.value)"><label>Background Color</label><input type="color" value="#FFD700" oninput="setOvBg('ovLogo',this.value)"><label>Text Color</label><input type="color" value="#000000" oninput="setOvColor('ovLogo',this.value)"><button class="btn btn-green" onclick="addToScreen('ovLogo')">+ ADD TO SCREEN + STREAM</button><button class="btn btn-dark" onclick="removeFromScreen('ovLogo')">Remove From Screen + Stream</button></div>
        <div class="card"><b>2. TITLE / LOWER THIRD - In Stream</b><br><label>Title Text</label><input id="editTitleText" value="Mtume Kevin Liyayi" oninput="document.getElementById('ovTitleText').innerText=this.value;syncOverlay()"><label>Subtitle</label><input id="editTitleSub" value="Jehovah Shammah TV" oninput="document.getElementById('ovTitleSub').innerText=this.value;syncOverlay()"><label>Size</label><input type="range" min="12" max="40" value="18" oninput="setOvFont('ovTitleText',this.value)"><label>Title Color</label><input type="color" value="#FFFFFF" oninput="setOvColor('ovTitleText',this.value)"><label>Subtitle Color</label><input type="color" value="#FFD700" oninput="setOvColor('ovTitleSub',this.value)"><button class="btn btn-green" onclick="addToScreen('ovTitle')">+ ADD TO SCREEN + STREAM</button><button class="btn btn-dark" onclick="removeFromScreen('ovTitle')">Remove From Screen + Stream</button></div>
        <div class="card"><b>3. HEADING - In Stream</b><br><label>Heading Text</label><input id="editHeadingText" value="SUNDAY SERVICE LIVE" oninput="document.getElementById('ovHeadingText').innerText=this.value;syncOverlay()"><label>Size</label><input type="range" min="14" max="48" value="22" oninput="setOvFont('ovHeadingText',this.value)"><label>Color</label><input type="color" value="#FFFFFF" oninput="setOvColor('ovHeadingText',this.value)"><label>Background</label><input type="color" value="#000000" oninput="setOvBg('ovHeading',this.value)"><button class="btn btn-green" onclick="addToScreen('ovHeading')">+ ADD TO SCREEN + STREAM</button><button class="btn btn-dark" onclick="removeFromScreen('ovHeading')">Remove From Screen + Stream</button></div>
        <div class="card"><b>4. SCROLLING TEXT - In Stream</b><br><label>Scrolling Text</label><input id="editScrollText" value="📖 Jehovah Shammah - The Lord is There - Ezekiel 48:35 - Welcome to JSTV Live -" oninput="syncOverlay()"><div style="display:flex;gap:6px"><button class="smallBtn" style="background:#555;color:#fff;flex:1" onclick="clearScrollText()">CLEAR TEXT</button><button class="smallBtn" style="background:gold;flex:1" onclick="resetScrollText()">RESET EXAMPLE</button></div><label>Size</label><input type="range" min="10" max="32" value="15" oninput="setOvFont('ovScrollText',this.value)"><label>Color</label><input type="color" value="#FFFFFF" oninput="setOvColor('ovScrollText',this.value)"><label>Background</label><input type="color" value="#000000" oninput="setOvBg('ovScroll',this.value)"><label>Speed</label><input type="range" min="5" max="30" value="15" oninput="setScrollSpeed(this.value)"><button class="smallBtn" style="background:#333;color:#fff" onclick="toggleScroll()">Pause / Play Scroll</button><button class="btn btn-green" onclick="addScrollToScreen()">+ ADD TO SCREEN + STREAM</button><button class="btn btn-dark" onclick="removeFromScreen('ovScroll')">Remove From Screen + Stream</button></div>
        <div class="card"><b>5. FILES & LOOP</b><br><label>Choose Image / Video File</label><input type="file" id="fileInput" accept="image/*,video/*" onchange="loadFile(this)"><label>File Size</label><input type="range" min="100" max="400" value="200" oninput="setFileSize(this.value)"><label>Loop Video</label><select id="loopSelect" onchange="setLoop(this.value)"><option value="on">Loop ON - Repeat Forever</option><option value="off">Loop OFF - Play Once</option></select><button class="btn btn-dark" onclick="playFile()">▶ Play File</button><button class="btn btn-green" onclick="addToScreen('ovFile')">+ ADD TO SCREEN</button><button class="btn btn-dark" onclick="removeFromScreen('ovFile')">Remove From Screen</button></div>
        </div>
        <div id="channelsPage" class="overlay2"><h2>My channels - JSTV DIRECT - No Restream</h2><p style="color:#00ff88;font-size:13px">✅ 100% JSTV - No Restream branding - Setup goes INTO video</p><div class="card"><b>Mtume Kevin Liyayi</b><br><small style="color:#aaa">Facebook Page - Direct</small><br><button class="btn" style="background:#1877F2;color:#fff" onclick="if(window.Android)Android.openPlatformStudio('facebook')">🎬 Open Facebook Studio Inside App</button></div><div class="card"><b>MTUME KEVIN LIYAYI</b><br><small style="color:#aaa">YouTube Channel - Direct</small><br><button class="btn" style="background:#FF0000;color:#fff" onclick="if(window.Android)Android.openPlatformStudio('youtube')">🎬 Open YouTube Studio Inside App</button></div><h3>Saved Stream Keys - JSTV Direct</h3><label>Facebook Key</label><input id="fbKeyInput" placeholder="Paste Facebook Stream Key"><label>YouTube Key</label><input id="ytKeyInput" placeholder="Paste YouTube Stream Key"><button class="big" onclick="openDestinationPicker()">GO LIVE - JSTV DIRECT</button><button class="btn btn-dark" onclick="document.getElementById('channelsPage').style.display='none'">Close</button></div>
        <div id="destinationPage" class="overlay2"><h2>Choose Destination - JSTV DIRECT</h2><p style="color:#aaa">Tick 1 = That channel only. Tick 2 = Facebook + YouTube Direct at same time. Setup goes with video.</p><div class="destRow"><label style="display:flex;gap:10px;align-items:center"><input type="checkbox" class="check" id="destFb" onchange="toggleDestKey('fb')"> <b>📘 Facebook - Direct</b></label><input id="destFbKey" placeholder="Facebook Key" style="display:none"></div><div class="destRow"><label style="display:flex;gap:10px;align-items:center"><input type="checkbox" class="check" id="destYt" onchange="toggleDestKey('yt')"> <b>▶️ YouTube - Direct</b></label><input id="destYtKey" placeholder="YouTube Key" style="display:none"></div><button class="big" onclick="startFromDestinationPicker()">START LIVE - JSTV DIRECT + SETUP</button><button class="btn btn-dark" onclick="document.getElementById('destinationPage').style.display='none'">Cancel</button></div>
        <script>
        let loggedInEmail='';
        function show(id){if(id==='p4'&&!loggedInEmail){alert('Login to JSTV first - Sign Up or Sign In');return;}document.querySelectorAll('.page').forEach(p=>p.classList.remove('show'));document.getElementById(id).classList.add('show');window.scrollTo(0,0);}
        function requestJstvPermissions(){ if(window.Android) Android.requestPermissionsInOrder(); show('p3'); }
        function onBackFromStudio(){ document.getElementById('channelsPage').style.display='block'; alert('Welcome back! Paste the Stream Key you just copied, then tap GO LIVE'); }
        function togglePass(){let el=document.getElementById('authPass');el.type=el.type==='password'?'text':'password';}
        function googleLogin(m){if(window.Android)Android.googleLogin(m||'signin');}
        function facebookLogin(){if(window.Android)Android.facebookLogin();}
        function emailAuth(m){let n=document.getElementById('authName').value.trim();let e=document.getElementById('authEmail').value.trim();let p=document.getElementById('authPass').value;if(window.Android)Android.emailAuth(m,n,e,p);}
        function forgotPassword(){let e=document.getElementById('authEmail').value.trim();if(window.Android)Android.forgotPassword(e);}
        function signOut(){if(window.Android)Android.signOut();}
        function onLoggedOut(){loggedInEmail='';document.getElementById('loginStatus').innerText='Signed out - Login required';document.getElementById('quickUser').innerText='User: Not signed in';show('p3');}
        function switchGoogleUser(){if(window.Android)Android.switchGoogleUser();}
        function enterStudio(){if(!loggedInEmail){alert('Login to JSTV first');return;}show('p4');}
        function onGoogleLogin(n,e,m,nu,b){if(b==='true'){loggedInEmail='';document.getElementById('loginStatus').innerText='No account found for '+e+' - Please Sign Up first';return;}loggedInEmail=e;document.getElementById('loginStatus').innerText='Welcome '+n+' ('+e+')';document.getElementById('quickUser').innerText='User: '+n+' ('+e+')';setTimeout(function(){show('p4');},800);}
        function flip(){ if(window.Android) Android.flipCamera(); }
        function togglePreview(){document.body.classList.toggle('clean-preview');}
        let selectedOv=null;
        function selectOv(id){document.querySelectorAll('.drag').forEach(d=>d.classList.remove('selected')); let el=document.getElementById(id); el.classList.add('selected'); selectedOv=id;}
        const ovNames={'ovLogo':'Logo','ovTitle':'Title / Lower Third','ovHeading':'Heading','ovScroll':'Scrolling Text','ovFile':'File Overlay'};
        function syncOverlay(){ if(!window.Android) return; let logo=document.getElementById('ovLogoInner').innerText; let title=document.getElementById('ovTitleText').innerText; let sub=document.getElementById('ovTitleSub').innerText; let head=document.getElementById('ovHeadingText').innerText; let scroll=document.getElementById('editScrollText').value; let showLogo=document.getElementById('ovLogo').style.display!=='none'&&document.getElementById('ovLogo').style.display!==''; let showTitle=document.getElementById('ovTitle').style.display!=='none'&&document.getElementById('ovTitle').style.display!==''; let showHead=document.getElementById('ovHeading').style.display!=='none'&&document.getElementById('ovHeading').style.display!==''; let showScroll=document.getElementById('ovScroll').style.display!=='none'&&document.getElementById('ovScroll').style.display!==''; Android.updateStreamOverlay(logo,title,sub,head,scroll,showLogo,showTitle,showHead,showScroll); }
        function addToScreen(id){let el=document.getElementById(id); if(!el) return; el.style.display=(id==='ovLogo'?'flex':'block'); el.style.visibility='visible'; selectOv(id); updateOnScreenList(); syncOverlay(); document.getElementById('studioPage').style.display='none';}
        function closeStudio(){document.getElementById('studioPage').style.display='none';}
        function removeFromScreen(id){document.getElementById(id).style.display='none'; updateOnScreenList(); syncOverlay();}
        function clearAllOverlays(){['ovLogo','ovTitle','ovHeading','ovScroll','ovFile'].forEach(id=>document.getElementById(id).style.display='none'); updateOnScreenList(); syncOverlay();}
        function updateOnScreenList(){let list=document.getElementById('onScreenList'); let on=[]; for(let id in ovNames){let el=document.getElementById(id); if(el.style.display!=='none'&&el.style.display!==''){on.push(id);}} if(on.length===0){list.innerHTML='<p style="color:#aaa">Nothing on screen yet. Tap ADD TO SCREEN below.</p>'; return;} list.innerHTML=on.map(id=>'<div class="onScreenItem"><b>✅ '+ovNames[id]+' - IN STREAM TOO</b><button class="smallBtn" style="background:red;color:#fff" onclick="removeFromScreen(\''+id+'\')">Remove From Screen + Stream</button></div>').join('');}
        function setLogoText(v){document.getElementById('ovLogoInner').innerText=v; document.getElementById('ovLogoImg').style.display='none'; document.getElementById('ovLogoInner').style.display='block'; syncOverlay();}
        function loadLogoFile(inp){let f=inp.files[0]; if(!f) return; let url=URL.createObjectURL(f); let img=document.getElementById('ovLogoImg'); img.src=url; img.style.display='block'; document.getElementById('ovLogoInner').style.display='none'; addToScreen('ovLogo');}
        function setOvSize(id,px){let el=document.getElementById(id); el.style.width=px+'px'; el.style.height=px+'px'; el.style.fontSize=(px/3)+'px';}
        function setOvFont(id,px){document.getElementById(id).style.fontSize=px+'px';}
        function setOvColor(id,c){document.getElementById(id).style.color=c;}
        function setOvBg(id,c){document.getElementById(id).style.background=c;}
        function makeLoopText(t){t=(t||'').trim(); if(!t) return ''; return (t+'  •  '+t+'  •  '+t+'  •  ');}
        function clearScrollText(){document.getElementById('editScrollText').value=''; document.getElementById('ovScrollText').innerText=''; syncOverlay();}
        function resetScrollText(){let t='📖 Jehovah Shammah - The Lord is There - Ezekiel 48:35 - Welcome to JSTV Live -'; document.getElementById('editScrollText').value=t; document.getElementById('ovScrollText').innerText=makeLoopText(t); restartScroll(); syncOverlay();}
        function restartScroll(){let el=document.getElementById('ovScrollText'); el.style.animation='none'; el.style.animationIterationCount='infinite'; void el.offsetWidth; el.style.animation='';}
        function setScrollSpeed(sec){document.getElementById('ovScrollText').style.animationDuration=sec+'s';}
        function toggleScroll(){document.getElementById('ovScrollText').classList.toggle('paused');}
        function addScrollToScreen(){let v=document.getElementById('editScrollText').value; document.getElementById('ovScrollText').innerText=makeLoopText(v); document.getElementById('ovScrollText').style.animationIterationCount='infinite'; restartScroll(); addToScreen('ovScroll');}
        document.getElementById('editScrollText').addEventListener('input',function(){document.getElementById('ovScrollText').innerText=makeLoopText(this.value); restartScroll(); syncOverlay();});
        function loadFile(inp){let f=inp.files[0]; if(!f) return; let url=URL.createObjectURL(f); let vid=document.getElementById('ovVideo'); let img=document.getElementById('ovImage'); if(f.type.startsWith('video')){vid.src=url; vid.style.display='block'; img.style.display='none'; vid.play();} else {img.src=url; img.style.display='block'; vid.style.display='none';} document.getElementById('ovFileText').innerText=f.name; addToScreen('ovFile');}
        function setFileSize(px){document.getElementById('ovVideo').style.width=px+'px'; document.getElementById('ovImage').style.width=px+'px';}
        function setLoop(v){document.getElementById('ovVideo').loop=(v==='on');}
        function playFile(){let vid=document.getElementById('ovVideo'); if(vid.src) vid.play();}
        function switchToFile(){let el=document.getElementById('ovFile');let btn=document.getElementById('fileSwitchBtn');let hasFile=document.getElementById('ovVideo').src||document.getElementById('ovImage').src;if(!hasFile){document.body.classList.remove('live-mode');document.getElementById('studioPage').style.display='block';return;}if(el.style.display==='none'||el.style.display===''){el.style.display='block';btn.classList.add('on');let vid=document.getElementById('ovVideo');if(vid.src)vid.play();}else{el.style.display='none';btn.classList.remove('on');}}
        function enterLiveMode(){document.body.classList.add('live-mode');document.body.classList.remove('clean-preview');document.getElementById('studioPage').style.display='none';document.getElementById('channelsPage').style.display='none';document.getElementById('destinationPage').style.display='none'; syncOverlay();}
        function exitLiveMode(){document.body.classList.remove('live-mode');document.getElementById('liveBadge').style.display='none';document.getElementById('fileSwitchBtn').classList.remove('on');}
        document.querySelectorAll('.drag').forEach(el=>{let sx=0,sy=0,ox=0,oy=0,dragging=false; el.addEventListener('touchstart',e=>{dragging=true; let t=e.touches[0]; sx=t.clientX; sy=t.clientY; ox=el.offsetLeft; oy=el.offsetTop;}, {passive:true}); el.addEventListener('touchmove',e=>{if(!dragging) return; let t=e.touches[0]; el.style.left=(ox+t.clientX-sx)+'px'; el.style.top=(oy+t.clientY-sy)+'px'; el.style.bottom='auto';}, {passive:true}); el.addEventListener('touchend',()=>{dragging=false;});});
        let isLive=false, liveStartTime=0, liveDests=[];
        function openDestinationPicker(){document.getElementById('channelsPage').style.display='none'; document.getElementById('destinationPage').style.display='block'; document.getElementById('destFbKey').value=document.getElementById('fbKeyInput').value; document.getElementById('destYtKey').value=document.getElementById('ytKeyInput').value;}
        function toggleDestKey(which){let map={fb:['destFb','destFbKey'],yt:['destYt','destYtKey']}; let c=document.getElementById(map[which][0]); let inp=document.getElementById(map[which][1]); inp.style.display=c.checked?'block':'none';}
        function startFromDestinationPicker(){let fb=document.getElementById('destFb').checked?document.getElementById('destFbKey').value.trim():''; let yt=document.getElementById('destYt').checked?document.getElementById('destYtKey').value.trim():''; let count=(fb?1:0)+(yt?1:0); if(count===0){alert('Tick at least 1 destination and enter its key'); return;} document.getElementById('fbKeyInput').value=fb; document.getElementById('ytKeyInput').value=yt; document.getElementById('destinationPage').style.display='none'; doStartLive(yt, fb);}
        function doStartLive(yt, fb){let dests=[]; if(fb) dests.push('Facebook Direct'); if(yt) dests.push('YouTube Direct'); liveDests=dests; liveStartTime=Date.now(); document.getElementById('mainBtn').innerText='CONNECTING - JSTV DIRECT + SETUP...'; syncOverlay(); if(window.Android) Android.startLive(yt, fb);}
        function onRealLive(){isLive=true; enterLiveMode(); document.getElementById('liveBadge').style.display='block'; document.getElementById('mainBtn').innerText='END LIVE';}
        function onRealFailed(){isLive=false; exitLiveMode(); document.getElementById('mainBtn').innerText='Ready';}
        function mainAction(){if(!isLive){ openDestinationPicker(); } else { endLive(); }}
        function endLive(){if(!isLive) return; if(window.Android) Android.stopLive(); let mins=Math.round((Date.now()-liveStartTime)/60000); saveLiveHistory(liveDests, mins); isLive=false; exitLiveMode(); document.getElementById('mainBtn').innerText='Ready';}
        function saveLiveHistory(dests, mins){let h=JSON.parse(localStorage.getItem('jstv_history')||'[]'); h.unshift({date:new Date().toLocaleString(), dests:dests.join(', '), mins:mins}); localStorage.setItem('jstv_history', JSON.stringify(h.slice(0,20))); renderHistory();}
        function renderHistory(){let h=JSON.parse(localStorage.getItem('jstv_history')||'[]'); let el=document.getElementById('historyListQuick'); if(!el) return; if(h.length===0){el.innerHTML='<p style="color:#aaa">No lives yet.</p>'; return;} el.innerHTML=h.map(x=>'<div class="card"><b>'+x.date+'</b><br>Streamed to: '+x.dests+'<br>Duration: '+x.mins+' min</div>').join('');}
        function openQuick(){renderHistory(); document.getElementById('quickPanel').style.display='block';}
        function openStudio(){updateOnScreenList(); document.getElementById('studioPage').style.display='block';}
        function openChannels(){document.getElementById('channelsPage').style.display='block';}
        renderHistory();
        </script></body></html>
        """.trimIndent()
        webView.loadDataWithBaseURL("https://jstv.local", html, "text/html", "UTF-8", null)
    }
    private fun hasPermissions(): Boolean { return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }
    private fun startCameraPreview() {
        try {
            if (!hasPermissions()) return
            val cam = rtmpCamera ?: return
            if (cam.isOnPreview) return
            if (cam.isStreaming) return
            val rot = CameraHelper.getCameraOrientation(this)
            cam.startPreview(currentFacing, 1280, 720, rot)
        } catch (e: Exception) { openGlView.postDelayed({ startCameraPreview() }, 500) }
    }
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (isLive) return
        try { if (rtmpCamera?.isOnPreview == true) rtmpCamera?.stopPreview() } catch (e: Exception) {}
        openGlView.postDelayed({ startCameraPreview() }, 300)
    }
    override fun onResume() { super.onResume(); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); if (!isLive) openGlView.post { startCameraPreview() } }
    override fun onPause() { super.onPause(); if (!isLive && rtmpCamera?.isOnPreview == true) { try { rtmpCamera?.stopPreview() } catch (e: Exception) {} } }
    override fun onDestroy() { super.onDestroy(); try { if (rtmpCamera?.isOnPreview == true) rtmpCamera?.stopPreview() } catch (e: Exception) {}; try { rtmpCamera2?.stopStream() } catch (e: Exception) {} }
    inner class JsBridge {
        @JavascriptInterface fun requestPermissionsInOrder() { runOnUiThread { askPermissionsInOrder() } }
        @JavascriptInterface fun googleLogin(mode: String) { runOnUiThread { doGoogleLogin(false, mode) } }
        @JavascriptInterface fun facebookLogin() { runOnUiThread { doFacebookLogin() } }
        @JavascriptInterface fun emailAuth(mode: String, name: String, email: String, pass: String) { runOnUiThread { doEmailAuth(mode, name, email, pass) } }
        @JavascriptInterface fun forgotPassword(email: String) { runOnUiThread { doForgotPassword(email) } }
        @JavascriptInterface fun signOut() { runOnUiThread { doSignOut() } }
        @JavascriptInterface fun tryAutoLogin() { runOnUiThread { tryAutoLogin() } }
        @JavascriptInterface fun switchGoogleUser() { runOnUiThread { CoroutineScope(Dispatchers.Main).launch { try { CredentialManager.create(this@MainActivity).clearCredentialState(ClearCredentialStateRequest()) } catch (e: Exception) {} }; doGoogleLogin(true, pendingAuthMode) } }
        @JavascriptInterface fun updateStreamOverlay(logo: String, title: String, sub: String, head: String, scroll: String, sLogo: Boolean, sTitle: Boolean, sHead: Boolean, sScroll: Boolean) { runOnUiThread { streamLogo = logo; streamTitle = title; streamSubtitle = sub; streamHeading = head; streamScroll = scroll; showLogoOnStream = sLogo; showTitleOnStream = sTitle; showHeadingOnStream = sHead; showScrollOnStream = sScroll; refreshOverlayView(); if (isLive) { applyOverlaysToStream(rtmpCamera); applyOverlaysToStream(rtmpCamera2) } } }
        @JavascriptInterface fun openPlatformStudio(p: String) { runOnUiThread {
            val url = when(p) { "facebook" -> "https://www.facebook.com/live/producer"; "youtube" -> "https://studio.youtube.com/channel/UC/live/streaming"; else -> "https://www.google.com" }
            studioWebView.loadUrl(url); studioContainer.visibility = android.view.View.VISIBLE
            Toast.makeText(this@MainActivity, "Login to $p inside JSTV - Copy Stream Key - Tap BACK TO JSTV on top", Toast.LENGTH_LONG).show()
        }}
        @JavascriptInterface fun closePlatformStudio() { runOnUiThread { studioContainer.visibility = android.view.View.GONE } }
        @JavascriptInterface fun startLive(ytKey: String, fbKey: String) { runOnUiThread { startRealStream(ytKey, fbKey) } }
        @JavascriptInterface fun stopLive() { runOnUiThread { stopRealStream() } }
        @JavascriptInterface fun flipCamera() { runOnUiThread { try { currentFacing = if (currentFacing == CameraHelper.Facing.BACK) CameraHelper.Facing.FRONT else CameraHelper.Facing.BACK; if (isLive) { rtmpCamera?.switchCamera(); try { rtmpCamera2?.switchCamera() } catch(e: Exception) {} } else rtmpCamera?.switchCamera() } catch (e: Exception) {} } }
        @JavascriptInterface fun restartPreview() { runOnUiThread { startCameraPreview() } }
    }
    private fun startSingleStream(cam: RtmpCamera2?, url: String, isSecond: Boolean): Boolean {
        if (cam == null) return false
        try { if (cam.isStreaming) return true } catch(e: Exception) {}
        try { if (cam.isOnPreview) cam.stopPreview() } catch(e: Exception) {}
        try { Thread.sleep(200) } catch(e: Exception) {}
        if (!cam.prepareAudio()) { Toast.makeText(this, "Error: Mic failed", Toast.LENGTH_LONG).show(); return false }
        val rot = CameraHelper.getCameraOrientation(this)
        val ok = if (!isSecond) cam.prepareVideo(1280, 720, 25, 1500 * 1024, 2, rot)
                 else cam.prepareVideo(960, 540, 20, 800 * 1024, 2, rot)
        if (!ok) { Toast.makeText(this, "Error preparing camera - try again", Toast.LENGTH_LONG).show(); return false }
        applyOverlaysToStream(cam)
        cam.startStream(url)
        return true
    }
    private fun startRealStream(ytKey: String, fbKey: String) {
        if (isLive || pendingLive) return
        val ytUrl = if (ytKey.isNotBlank()) "rtmp://a.rtmp.youtube.com/live2/${ytKey.trim()}" else ""
        val fbUrl = if (fbKey.isNotBlank()) "rtmps://live-api-s.facebook.com:443/rtmp/${fbKey.trim()}" else ""
        if (ytUrl.isBlank() && fbUrl.isBlank()) { Toast.makeText(this, "Paste a Stream Key first", Toast.LENGTH_LONG).show(); return }
        val primaryUrl = if (fbUrl.isNotBlank()) fbUrl else ytUrl
        val secondaryUrl = if (fbUrl.isNotBlank() && ytUrl.isNotBlank()) ytUrl else ""
        pendingLive = true
        Toast.makeText(this, if (secondaryUrl.isNotBlank()) "CONNECTING JSTV DIRECT x2 - Video + Setup Together..." else "CONNECTING JSTV DIRECT - Video + Setup Together...", Toast.LENGTH_SHORT).show()
        val ok1 = startSingleStream(rtmpCamera, primaryUrl, false)
        if (!ok1) { pendingLive = false; return }
        if (secondaryUrl.isNotBlank()) {
            try {
                val cam2 = rtmpCamera2
                if (cam2 != null && !cam2.isStreaming) {
                    try { if (cam2.isOnPreview) cam2.stopPreview() } catch(e: Exception) {}
                    if (cam2.prepareAudio()) {
                        val rot2 = CameraHelper.getCameraOrientation(this)
                        if (cam2.prepareVideo(960, 540, 20, 800 * 1024, 2, rot2)) { applyOverlaysToStream(cam2); cam2.startStream(secondaryUrl) }
                    }
                }
            } catch(e: Exception) { Toast.makeText(this, "2nd stream not started - 1st stream still live: ${e.message}", Toast.LENGTH_LONG).show() }
        }
    }
    private fun stopRealStream() {
        try { rtmpCamera?.stopStream() } catch (e: Exception) {}
        try { rtmpCamera2?.stopStream() } catch (e: Exception) {}
        isLive = false; isLive2 = false; pendingLive = false
        try { val lp = window.attributes; lp.screenBrightness = -1f; window.attributes = lp } catch(e: Exception) {}
        openGlView.postDelayed({ startCameraPreview() }, 300)
    }
    override fun onConnectionStarted(url: String) {}
    override fun onConnectionSuccess() {
        runOnUiThread {
            pendingLive = true
            Toast.makeText(this, "✅ CONNECTED - SENDING VIDEO + SETUP NOW...", Toast.LENGTH_SHORT).show()
            webView.evaluateJavascript("document.getElementById('mainBtn').innerText='SENDING...';", null)
        }
    }
    override fun onConnectionFailed(reason: String) { runOnUiThread { isLive = false; pendingLive = false; Toast.makeText(this, "❌ FAILED: $reason - Check Key + Internet", Toast.LENGTH_LONG).show(); webView.evaluateJavascript("onRealFailed();", null); openGlView.post { startCameraPreview() } } }
    override fun onNewBitrate(bitrate: Long) {
        if (pendingLive && bitrate > 0) {
            pendingLive = false
            runOnUiThread { isLive = true; Toast.makeText(this, "✅ REAL LIVE - JSTV DIRECT + SETUP IN VIDEO - ON AIR", Toast.LENGTH_LONG).show(); webView.evaluateJavascript("onRealLive();", null); try { val lp = window.attributes; lp.screenBrightness = 0.4f; window.attributes = lp } catch(e: Exception) {} }
        }
    }
    override fun onDisconnect() { runOnUiThread { isLive = false; pendingLive = false; webView.evaluateJavascript("onRealFailed();", null) } }
    override fun onAuthError() { runOnUiThread { isLive = false; pendingLive = false; Toast.makeText(this, "❌ AUTH ERROR - Wrong Stream Key - Get fresh key from Studio", Toast.LENGTH_LONG).show(); webView.evaluateJavascript("onRealFailed();", null) } }
    override fun onAuthSuccess() {}
    @Deprecated("Deprecated in Java") override fun onBackPressed() {
        if (::studioContainer.isInitialized && studioContainer.visibility == android.view.View.VISIBLE) { studioContainer.visibility = android.view.View.GONE; try { webView.evaluateJavascript("onBackFromStudio();", null) } catch(e: Exception) {}; return }
        if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }
}
