package com.jsomi.jstv
import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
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
    @Volatile private var fbOk = false
    @Volatile private var customOk = false
    private var currentFacing = CameraHelper.Facing.BACK
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var jstvUserId = ""
    private var jstvUserEmail = ""
    private var jstvUserName = ""
    private var pendingAuthMode = "signin"
    private val firebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val filePickerLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri -> fileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null); fileCallback = null }
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { perms ->
        if (perms.values.all { it }) { if (::webView.isInitialized) webView.evaluateJavascript("onPermGranted()", null); if (::openGlView.isInitialized) openGlView.post { startCameraPreview() } } else { if (::webView.isInitialized) webView.evaluateJavascript("onPermDenied()", null); Toast.makeText(this, "Camera & Mic permissions are required", Toast.LENGTH_LONG).show() }
    }
    private fun prefs() = getSharedPreferences("jstv_users", MODE_PRIVATE)
    // JSTV user only - stream keys are per JSTV user, NOT per platform email
    private fun getDest(platform: String, field: String): String = prefs().getString("jstv_${jstvUserId}_${platform}_${field}", "") ?: ""
    private fun setDest(platform: String, field: String, value: String) { prefs().edit().putString("jstv_${jstvUserId}_${platform}_${field}", value).apply() }
    private fun saveLastLogin() { prefs().edit().putString("last_jstv_uid", jstvUserId).putString("last_jstv_email", jstvUserEmail).putString("last_jstv_name", jstvUserName).apply() }
    private fun markLive(source: String) {
        if (source == "fb") fbOk = true
        if (source == "custom") customOk = true
        if (!isLive) {
            isLive = true; pendingLive = false
            Toast.makeText(this, "✅ REAL LIVE - ON AIR", Toast.LENGTH_LONG).show()
            if (::webView.isInitialized) webView.evaluateJavascript("onRealLive();", null)
        }
    }
    // Custom = TikTok - second camera, same as before when it worked
    private val customChecker = object : ConnectChecker {
        override fun onConnectionStarted(url: String) {}
        override fun onConnectionSuccess() { runOnUiThread { Toast.makeText(this@MainActivity, "✅ TikTok CONNECTED", Toast.LENGTH_SHORT).show() } }
        override fun onConnectionFailed(reason: String) { runOnUiThread { customOk = false; Toast.makeText(this@MainActivity, "❌ TikTok FAILED: $reason", Toast.LENGTH_LONG).show() } }
        override fun onNewBitrate(bitrate: Long) { if (bitrate > 0 && !customOk) { customOk = true; runOnUiThread { markLive("custom") } } }
        override fun onDisconnect() { customOk = false; if (!fbOk && !customOk) { isLive = false; pendingLive = false } }
        override fun onAuthError() { runOnUiThread { customOk = false; Toast.makeText(this@MainActivity, "❌ TikTok AUTH - Wrong Key", Toast.LENGTH_LONG).show() } }
        override fun onAuthSuccess() {}
    }
    private fun isValidEmail(e: String): Boolean = e.contains("@") && e.contains(".") && e.length > 5
    // JSTV ALONE - Email auth only for JSTV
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
            }.addOnFailureListener { Toast.makeText(this, "Sign Up failed: ${it.message}", Toast.LENGTH_LONG).show() }
        } else {
            firebaseAuth.signInWithEmailAndPassword(email, pass).addOnSuccessListener { result ->
                val user = result.user!!; jstvUserId = user.uid; jstvUserEmail = user.email ?: email; jstvUserName = user.displayName ?: email.substringBefore("@"); saveLastLogin()
                val args = listOf(jstvUserName, jstvUserEmail, "signin", "false", "false").joinToString(",") { JSONObject.quote(it) }
                webView.evaluateJavascript("onGoogleLogin($args);", null); Toast.makeText(this, "Welcome back $jstvUserEmail", Toast.LENGTH_SHORT).show()
            }.addOnFailureListener { Toast.makeText(this, "Sign In failed: ${it.message}", Toast.LENGTH_LONG).show() }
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
        if (lastUid.isNotBlank() && fbUser != null && fbUser.uid == lastUid) {
            jstvUserId = lastUid; jstvUserEmail = lastEmail; jstvUserName = lastName
            val args = listOf(jstvUserName, jstvUserEmail, "signin", "false", "false").joinToString(",") { JSONObject.quote(it) }
            webView.evaluateJavascript("onGoogleLogin($args);", null)
        } else if (lastUid.isNotBlank() && lastEmail.isNotBlank() && fbUser == null) {
            jstvUserId = lastUid; jstvUserEmail = lastEmail; jstvUserName = lastName
            val args = listOf(jstvUserName, jstvUserEmail, "signin", "false", "false").joinToString(",") { JSONObject.quote(it) }
            webView.evaluateJavascript("onGoogleLogin($args);", null)
        }
    }
    // JSTV ALONE - Google auth only for JSTV
    private fun doGoogleLogin(forcePicker: Boolean, mode: String = "signin") {
        pendingAuthMode = mode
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
            } catch (e: GetCredentialException) { runOnUiThread { Toast.makeText(this@MainActivity, "Google login failed: ${e.message}", Toast.LENGTH_LONG).show() } }
            catch (e: Exception) { runOnUiThread { Toast.makeText(this@MainActivity, "Login error: ${e.message}", Toast.LENGTH_LONG).show() } }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN)
        val root = FrameLayout(this)
        openGlView = OpenGlView(this); openGlView.keepScreenOn = true
        root.addView(openGlView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        webView = WebView(this); webView.setBackgroundColor(Color.TRANSPARENT); webView.keepScreenOn = true
        root.addView(webView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        setContentView(root)
        // Back button - searched fix, Dispatcher, no onBackPressed override
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                try { if (::webView.isInitialized) { webView.evaluateJavascript("try{ if(document.getElementById('p4').classList.contains('show')){show('p3');} else if(document.getElementById('p3').classList.contains('show')){show('p2');} else if(document.getElementById('p2').classList.contains('show')){show('p1');} else {Android.onBackExit();} }catch(e){}", null) } else { finish() } } catch (e: Exception) { finish() }
            }
        })
        webView.settings.javaScriptEnabled = true; webView.settings.domStorageEnabled = true; webView.settings.databaseEnabled = true; webView.settings.mediaPlaybackRequiresUserGesture = false; webView.settings.allowFileAccess = true
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(wv: WebView?, cb: ValueCallback<Array<Uri>>?, params: FileChooserParams?): Boolean { fileCallback?.onReceiveValue(null); fileCallback = cb; try { filePickerLauncher.launch(params?.acceptTypes?.firstOrNull()?.takeIf { it.isNotBlank() } ?: "*/*") } catch (e: Exception) { fileCallback = null; return false }; return true }
        }
        webView.addJavascriptInterface(JsBridge(), "Android")
        try { rtmpCamera = RtmpCamera2(openGlView, this) } catch (e: Exception) { rtmpCamera = null }
        val perms = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (perms.any { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }) { permissionLauncher.launch(perms) } else { openGlView.post { startCameraPreview() } }
        val html = """
        <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no"><title>JSTV STUDIO</title>
        <style>*{box-sizing:border-box;margin:0}html,body{background:transparent !important;color:#fff;font-family:Arial;overflow-x:hidden}
        .page{display:none;min-height:100vh;padding:20px;background:#000}.show{display:block}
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
        #endBtn{background:red;color:#fff} #fileSwitchBtn{background:#fff;color:#000} #fileSwitchBtn.on{background:gold;color:#000}
        body.live-mode,body.clean-preview{overflow:hidden !important}
        body.live-mode .top,body.live-mode .center,body.live-mode .tabs,body.live-mode #studioPage,body.live-mode #channelsPage,body.live-mode #destinationPage,body.live-mode #quickPanel,body.clean-preview .top,body.clean-preview .center,body.clean-preview .tabs,body.clean-preview #studioPage,body.clean-preview #channelsPage,body.clean-preview #destinationPage,body.clean-preview #quickPanel{display:none !important}
        body.live-mode #p4,body.clean-preview #p4{padding:0 !important;position:fixed !important;inset:0 !important}
        body.live-mode #liveBadge{display:block !important} body.live-mode #liveBar{display:flex !important}
        body.clean-preview #previewBar{display:flex !important}
        #previewBar{display:none;position:fixed;top:12px;right:12px;z-index:40} #previewBar button{background:#fff;color:#000;border:0;border-radius:20px;padding:8px 14px;font-weight:bold}
        .drag{position:fixed;z-index:25;touch-action:none;cursor:move;user-select:none} .drag.selected{outline:2px dashed gold}
        @keyframes scrollX{0%{transform:translateX(0)}100%{transform:translateX(-50%)}} .scrollInner{display:inline-block;white-space:nowrap;animation:scrollX 15s linear infinite}
        .smallBtn{padding:8px 12px;border-radius:20px;border:0;font-weight:bold;margin:4px 2px}
        .onScreenItem{background:#222;border:1px solid #00ff88;border-radius:10px;padding:10px;margin:6px 0;display:flex;justify-content:space-between;align-items:center}
        .destRow{background:#222;border-radius:12px;padding:12px;margin:8px 0} .check{width:22px;height:22px;accent-color:#00ff88}
        .linkBtn{background:transparent;color:#8ab4f8;border:0;text-decoration:underline;font-size:14px;padding:8px;width:100%}
        </style></head><body>
        <div id="p1" class="page show"><div class="logo">JSTV</div><h1 style="text-align:center">JSTV</h1><p style="text-align:center;color:#aaa">Jehovah Shammah TV<br>Broadcast Studio</p><button class="btn" onclick="show('p2')">START</button></div>
        <div id="p2" class="page"><h2>Please grant permission<br>to use JSTV app.</h2><div class="card"><b>1. Camera</b><p style="color:#aaa">For live streaming</p><b>2. Microphone</b><p style="color:#aaa">For voice</p></div><p id="permMsg" style="color:#aaa;text-align:center">Status: Waiting</p><button class="btn" onclick="if(window.Android) Android.requestPermissions()">OK - ALLOW</button></div>
        <div id="p3" class="page"><div class="logo" style="width:60px;height:60px;font-size:18px;margin:10px 0">JSTV</div><h1 style="font-size:38px">Welcome</h1><p>to <b style="color:#4aa8ff">JSTV Studio</b></p><p style="color:#aaa;font-size:13px;margin:10px 0">JSTV login only. First time? Sign Up. Already have account? Sign In.</p>
        <input id="authName" placeholder="Your Name (for Sign Up)"><input id="authEmail" placeholder="Email - e.g. you@gmail.com">
        <div style="display:flex;gap:6px"><input id="authPass" type="password" placeholder="Password - 6+ characters" style="flex:1"><button class="smallBtn" style="background:#333;color:#fff" onclick="togglePass()">👁</button></div>
        <button class="btn btn-green" onclick="emailAuth('signup')">Sign Up with Email</button><button class="btn btn-blue" onclick="emailAuth('signin')">Sign In with Email</button><button class="linkBtn" onclick="forgotPassword()">Forgot Password? Send Reset Link</button>
        <p style="color:#888;font-size:12px;text-align:center">--- OR use Google for JSTV ---</p>
        <button class="btn" onclick="googleLogin('signup')">G Sign Up with Google - JSTV</button><button class="btn" onclick="googleLogin('signin')">G Sign In with Google - JSTV</button>
        <p id="loginStatus" style="color:#aaa;text-align:center">Not signed in - Login required</p><button class="btn btn-blue" onclick="enterStudio()">Enter Studio</button><br><br><button class="btn btn-dark" onclick="switchGoogleUser()">Switch Google Account</button></div>
        <div id="p4" class="page" style="padding:0"><div id="liveBadge">● LIVE</div><div id="liveBar"><button id="fileSwitchBtn" onclick="switchToFile()">📁 FILE</button><button id="endBtn" onclick="endLive()">END ✕</button></div><div id="previewBar"><button onclick="togglePreview()">✕ EXIT PREVIEW</button></div>
        <div class="top"><div style="display:flex;gap:10px"><div class="icon" onclick="openQuick()">...</div><div class="icon" onclick="flip()">FLIP</div></div><div style="display:flex;gap:10px"><div class="icon" onclick="togglePreview()">👁 PREVIEW</div></div></div>
        <div id="ovLogo" class="drag" style="display:none;top:90px;left:14px;background:gold;color:#000;font-weight:bold;padding:8px 12px;border-radius:50%;width:56px;height:56px;align-items:center;justify-content:center;text-align:center;font-size:11px" onclick="selectOv('ovLogo')"><span id="ovLogoInner">JSTV</span><img id="ovLogoImg" style="display:none;width:100%;height:100%;object-fit:cover;border-radius:50%"></div>
        <div id="ovTitle" class="drag" style="display:none;top:170px;left:14px;background:rgba(0,0,0,.75);border-left:4px solid gold;padding:10px 14px;border-radius:8px" onclick="selectOv('ovTitle')"><b id="ovTitleText" contenteditable="true" style="font-size:18px">Mtume Kevin Liyayi</b><br><span id="ovTitleSub" contenteditable="true" style="color:gold;font-size:13px">Jehovah Shammah TV</span></div>
        <div id="ovHeading" class="drag" style="display:none;top:240px;left:14px;background:rgba(0,0,0,.7);padding:10px 14px;border-radius:8px;text-align:center" onclick="selectOv('ovHeading')"><b id="ovHeadingText" contenteditable="true" style="font-size:22px">SUNDAY SERVICE LIVE</b></div>
        <div id="ovScroll" class="drag" style="display:none;bottom:200px;left:0;width:100%;background:rgba(0,0,0,.7);padding:8px;overflow:hidden" onclick="selectOv('ovScroll')"><div class="scrollInner" id="ovScrollText" contenteditable="true" style="font-size:15px">📖 Jehovah Shammah - The Lord is There - Ezekiel 48:35 - Welcome to JSTV Live - 📖 Jehovah Shammah - The Lord is There - Ezekiel 48:35 - Welcome to JSTV Live - </div></div>
        <div id="ovFile" class="drag" style="display:none;top:300px;left:14px;background:#222;padding:10px;border-radius:12px;text-align:center" onclick="selectOv('ovFile')"><div id="ovFileText">📁 File Overlay</div><video id="ovVideo" style="display:none;width:200px;border-radius:10px" loop muted playsinline></video><img id="ovImage" style="display:none;width:200px;border-radius:10px"></div>
        <div class="center"><div class="icon" onclick="openStudio()">STUDIO</div><button class="ready" id="mainBtn" onclick="mainAction()">Ready</button><div class="icon" onclick="openChannels()">TV</div></div><div class="tabs"><button class="on">LIVE</button></div></div>
        <div id="quickPanel" class="overlay"><h2>Quick Settings</h2><p id="quickUser">User: Not signed in</p><h3>Live History - Saved</h3><div id="historyListQuick"></div><button class="btn" onclick="switchGoogleUser()">Switch Google Account</button><button class="btn" style="background:red;color:#fff" onclick="signOut()">Sign Out - JSTV</button><button class="btn" onclick="document.getElementById('quickPanel').style.display='none'">Close</button></div>
        <div id="studioPage" class="overlay"><h2>My Studio <span style="float:right" onclick="closeStudio()">X</span></h2><p style="color:#aaa">Tap ADD TO SCREEN to show. Drag it on screen.</p>
        <div class="card" style="border:2px solid #00ff88"><h3>📺 ON SCREEN NOW</h3><div id="onScreenList"><p style="color:#aaa">Nothing on screen yet.</p></div><button class="btn btn-dark" onclick="clearAllOverlays()">Remove ALL From Screen</button></div>
        <div class="card"><b>1. LOGO</b><br><input id="editLogoText" value="JSTV" oninput="setLogoText(this.value)"><input type="file" id="logoFileInput" accept="image/*" onchange="loadLogoFile(this)"><input type="range" min="10" max="100" value="56" oninput="setOvSize('ovLogo',this.value)"><button class="btn btn-green" onclick="addToScreen('ovLogo')">+ ADD TO SCREEN</button><button class="btn btn-dark" onclick="removeFromScreen('ovLogo')">Remove</button></div>
        <div class="card"><b>2. TITLE</b><br><input id="editTitleText" value="Mtume Kevin Liyayi" oninput="document.getElementById('ovTitleText').innerText=this.value"><input id="editTitleSub" value="Jehovah Shammah TV" oninput="document.getElementById('ovTitleSub').innerText=this.value"><button class="btn btn-green" onclick="addToScreen('ovTitle')">+ ADD TO SCREEN</button><button class="btn btn-dark" onclick="removeFromScreen('ovTitle')">Remove</button></div>
        <div class="card"><b>3. HEADING</b><br><input id="editHeadingText" value="SUNDAY SERVICE LIVE" oninput="document.getElementById('ovHeadingText').innerText=this.value"><button class="btn btn-green" onclick="addToScreen('ovHeading')">+ ADD TO SCREEN</button><button class="btn btn-dark" onclick="removeFromScreen('ovHeading')">Remove</button></div>
        <div class="card"><b>4. SCROLLING TEXT</b><br><input id="editScrollText" value="📖 Jehovah Shammah - The Lord is There - Ezekiel 48:35 - Welcome to JSTV Live -"><button class="btn btn-green" onclick="addScrollToScreen()">+ ADD TO SCREEN</button><button class="btn btn-dark" onclick="removeFromScreen('ovScroll')">Remove</button></div>
        <div class="card"><b>5. FILES</b><br><input type="file" id="fileInput" accept="image/*,video/*" onchange="loadFile(this)"><button class="btn btn-green" onclick="addToScreen('ovFile')">+ ADD TO SCREEN</button><button class="btn btn-dark" onclick="removeFromScreen('ovFile')">Remove</button></div></div>
        <div id="channelsPage" class="overlay2"><h2>My Channels - Stream Key Only</h2><p id="channelsUser" style="color:#00ff88">User: Not signed in - Login to JSTV first</p><p style="color:#aaa;font-size:13px">No email for Facebook / TikTok. Just paste Stream Key from Facebook / TikTok Live Studio. JSTV login is separate.</p>
        <div class="card"><b>1. Facebook - STREAM KEY ONLY</b><br><label>Facebook Stream Key</label><input id="fbKey" placeholder="Paste Facebook Key - facebook.com/live/producer"><label>Page Name</label><input id="fbPageName" placeholder="e.g. Mtume Kevin Liyayi"><button class="btn btn-green" onclick="saveDest('facebook')">Save Facebook Key</button></div>
        <div class="card"><b>2. TikTok / Custom RTMP - STREAM KEY ONLY</b><br><label>RTMP URL - from TikTok Live Studio</label><input id="cuUrl" placeholder="rtmp://... - from TikTok"><label>Stream Key - from TikTok</label><input id="cuKey" placeholder="Stream Key - from TikTok"><label>Name</label><input id="cuName" placeholder="e.g. TikTok - @jstv"><button class="btn btn-green" onclick="saveDest('custom')">Save TikTok Key</button></div>
        <button class="big" onclick="openDestinationPicker()">GO LIVE - CHOOSE DESTINATIONS</button><button class="btn btn-dark" onclick="document.getElementById('channelsPage').style.display='none'">Close</button></div>
        <div id="destinationPage" class="overlay2"><h2>Choose Destinations - Stream Key Only</h2>
        <div class="destRow"><label style="display:flex;gap:10px"><input type="checkbox" class="check" id="destFb"> <b>1. Facebook</b></label></div>
        <div class="destRow"><label style="display:flex;gap:10px"><input type="checkbox" class="check" id="destCustom"> <b>2. TikTok / Custom RTMP</b></label></div>
        <label>Live Title</label><input id="liveTitle" value="SUNDAY SERVICE LIVE - Jehovah Shammah TV">
        <button class="big" onclick="startFromDestinationPicker()">START LIVE TO SELECTED</button><button class="btn btn-dark" onclick="document.getElementById('destinationPage').style.display='none'">Cancel</button></div>
        <script>
        let loggedInEmail='';
        function show(id){if(id==='p4' && !loggedInEmail){alert('Real login required first - JSTV only'); return;} document.querySelectorAll('.page').forEach(p=>p.classList.remove('show'));document.getElementById(id).classList.add('show');window.scrollTo(0,0);}
        function onPermGranted(){document.getElementById('permMsg').innerText='Granted ✅'; show('p3'); if(window.Android) Android.tryAutoLogin();}
        function onPermDenied(){document.getElementById('permMsg').innerText='Denied ❌ - Tap ALLOW again.';}
        function flip(){ if(window.Android) Android.flipCamera(); }
        function togglePreview(){document.body.classList.toggle('clean-preview');}
        function togglePass(){ let el=document.getElementById('authPass'); el.type = el.type==='password' ? 'text' : 'password'; }
        function googleLogin(mode){ if(window.Android) Android.googleLogin(mode||'signin'); }
        function emailAuth(mode){ let name=document.getElementById('authName').value.trim(); let email=document.getElementById('authEmail').value.trim(); let pass=document.getElementById('authPass').value; if(window.Android) Android.emailAuth(mode, name, email, pass); }
        function forgotPassword(){ let email=document.getElementById('authEmail').value.trim(); if(window.Android) Android.forgotPassword(email); }
        function signOut(){ if(window.Android) Android.signOut(); }
        function onLoggedOut(){ loggedInEmail=''; document.getElementById('loginStatus').innerText='Signed out - Login required'; document.getElementById('channelsUser').innerText='User: Not signed in'; show('p3'); }
        function switchGoogleUser(){ if(window.Android) Android.switchGoogleUser(); }
        function enterStudio(){ if(!loggedInEmail){alert('Login to JSTV first'); return;} show('p4'); }
        function onGoogleLogin(name,email,mode,isNewUser,blocked){ if(blocked==='true'){ loggedInEmail=''; document.getElementById('loginStatus').innerText='No account found for '+email+' - Please Sign Up first'; return; } loggedInEmail=email; document.getElementById('loginStatus').innerText='Welcome '+name+' ('+email+')'; document.getElementById('channelsUser').innerText='User: '+name+' ('+email+')'; document.getElementById('quickUser').innerText='User: '+name; if(window.Android) Android.loadUserDestinations(); }
        function saveDest(p){ let url='',key='',name=''; if(p==='facebook'){key=document.getElementById('fbKey').value.trim(); name=document.getElementById('fbPageName').value.trim();} if(p==='custom'){url=document.getElementById('cuUrl').value.trim(); key=document.getElementById('cuKey').value.trim(); name=document.getElementById('cuName').value.trim();} if(window.Android) Android.saveDest(p,url,key,name); alert(p+' key saved for this JSTV user'); }
        let selectedOv=null;
        function selectOv(id){document.querySelectorAll('.drag').forEach(d=>d.classList.remove('selected')); let el=document.getElementById(id); el.classList.add('selected'); selectedOv=id;}
        const ovNames={'ovLogo':'Logo','ovTitle':'Title','ovHeading':'Heading','ovScroll':'Scrolling Text','ovFile':'File Overlay'};
        function addToScreen(id){let el=document.getElementById(id); if(!el) return; el.style.display=(id==='ovLogo'?'flex':'block'); updateOnScreenList(); document.getElementById('studioPage').style.display='none';}
        function closeStudio(){document.getElementById('studioPage').style.display='none';}
        function removeFromScreen(id){document.getElementById(id).style.display='none'; updateOnScreenList();}
        function clearAllOverlays(){['ovLogo','ovTitle','ovHeading','ovScroll','ovFile'].forEach(id=>document.getElementById(id).style.display='none'); updateOnScreenList();}
        function updateOnScreenList(){let list=document.getElementById('onScreenList'); let on=[]; for(let id in ovNames){let el=document.getElementById(id); if(el.style.display!=='none'&&el.style.display!==''){on.push(id);}} if(on.length===0){list.innerHTML='<p style="color:#aaa">Nothing on screen yet.</p>'; return;} list.innerHTML=on.map(id=>'<div class="onScreenItem"><b>✅ '+ovNames[id]+'</b><button class="smallBtn" style="background:red;color:#fff" onclick="removeFromScreen(\''+id+'\')">Remove</button></div>').join('');}
        function setLogoText(v){document.getElementById('ovLogoInner').innerText=v; document.getElementById('ovLogoImg').style.display='none'; document.getElementById('ovLogoInner').style.display='block';}
        function loadLogoFile(inp){let f=inp.files[0]; if(!f) return; let url=URL.createObjectURL(f); let img=document.getElementById('ovLogoImg'); img.src=url; img.style.display='block'; document.getElementById('ovLogoInner').style.display='none'; addToScreen('ovLogo');}
        function setOvSize(id,px){let el=document.getElementById(id); el.style.width=px+'px'; el.style.height=px+'px';}
        function makeLoopText(t){t=(t||'').trim(); if(!t) return ''; return (t+'  •  '+t+'  •  '+t+'  •  ');}
        function addScrollToScreen(){let v=document.getElementById('editScrollText').value; document.getElementById('ovScrollText').innerText=makeLoopText(v); addToScreen('ovScroll');}
        function loadFile(inp){let f=inp.files[0]; if(!f) return; let url=URL.createObjectURL(f); let vid=document.getElementById('ovVideo'); let img=document.getElementById('ovImage'); if(f.type.startsWith('video')){vid.src=url; vid.style.display='block'; img.style.display='none'; vid.play();} else {img.src=url; img.style.display='block'; vid.style.display='none';} document.getElementById('ovFileText').innerText=f.name; addToScreen('ovFile');}
        function switchToFile(){let el=document.getElementById('ovFile');let btn=document.getElementById('fileSwitchBtn');let hasFile=document.getElementById('ovVideo').src||document.getElementById('ovImage').src;if(!hasFile){document.body.classList.remove('live-mode');document.getElementById('studioPage').style.display='block';return;}if(el.style.display==='none'||el.style.display===''){el.style.display='block';btn.classList.add('on');let vid=document.getElementById('ovVideo');if(vid.src)vid.play();}else{el.style.display='none';btn.classList.remove('on');}}
        function enterLiveMode(){document.body.classList.add('live-mode');document.getElementById('studioPage').style.display='none';document.getElementById('channelsPage').style.display='none';document.getElementById('destinationPage').style.display='none';}
        function exitLiveMode(){document.body.classList.remove('live-mode');document.getElementById('liveBadge').style.display='none';document.getElementById('fileSwitchBtn').classList.remove('on');}
        document.querySelectorAll('.drag').forEach(el=>{let sx=0,sy=0,ox=0,oy=0,dragging=false; el.addEventListener('touchstart',e=>{dragging=true; let t=e.touches[0]; sx=t.clientX; sy=t.clientY; ox=el.offsetLeft; oy=el.offsetTop;}, {passive:true}); el.addEventListener('touchmove',e=>{if(!dragging) return; let t=e.touches[0]; el.style.left=(ox+t.clientX-sx)+'px'; el.style.top=(oy+t.clientY-sy)+'px'; el.style.bottom='auto';}, {passive:true}); el.addEventListener('touchend',()=>{dragging=false;});});
        let isLive=false, liveStartTime=0, liveDests=[];
        function openDestinationPicker(){document.getElementById('channelsPage').style.display='none'; document.getElementById('destinationPage').style.display='block';}
        function startFromDestinationPicker(){let dests=[]; if(document.getElementById('destFb').checked) dests.push('facebook'); if(document.getElementById('destCustom').checked) dests.push('custom'); if(dests.length===0){alert('Tick at least 1 destination'); return;} let title=document.getElementById('liveTitle').value; liveDests=dests; liveStartTime=Date.now(); document.getElementById('mainBtn').innerText='CONNECTING...'; document.getElementById('destinationPage').style.display='none'; if(window.Android) Android.startLiveMulti(dests.join(','), title);}
        function onRealLive(){isLive=true; enterLiveMode(); document.getElementById('liveBadge').style.display='block'; document.getElementById('mainBtn').innerText='END LIVE';}
        function onRealFailed(){isLive=false; exitLiveMode(); document.getElementById('mainBtn').innerText='Ready'; alert('FAILED - Check Stream Keys.');}
        function mainAction(){if(!isLive){ openDestinationPicker(); } else { endLive(); }}
        function endLive(){if(!isLive) return; if(window.Android) Android.stopLive(); let mins=Math.round((Date.now()-liveStartTime)/60000); saveLiveHistory(liveDests, mins); isLive=false; exitLiveMode(); document.getElementById('mainBtn').innerText='Ready';}
        function saveLiveHistory(dests, mins){if(!loggedInEmail) return; let h=JSON.parse(localStorage.getItem('jstv_history')||'[]'); h.unshift({date:new Date().toLocaleString(), dests:dests.join(', '), mins:mins, email:loggedInEmail}); localStorage.setItem('jstv_history', JSON.stringify(h.slice(0,20))); renderHistory();}
        function renderHistory(){let h=JSON.parse(localStorage.getItem('jstv_history')||'[]'); let el=document.getElementById('historyListQuick'); if(!el) return; if(h.length===0){el.innerHTML='<p style="color:#aaa">No lives yet.</p>'; return;} el.innerHTML=h.map(x=>'<div class="card"><b>'+x.date+'</b><br>Streamed to: '+x.dests+'<br>Duration: '+x.mins+' min').join('');}
        function openQuick(){renderHistory(); document.getElementById('quickPanel').style.display='block';}
        function openStudio(){updateOnScreenList(); document.getElementById('studioPage').style.display='block';}
        function openChannels(){document.getElementById('channelsPage').style.display='block'; if(window.Android) Android.loadUserDestinations();}
        function fillDests(fbKey,fbName,cuName,cuUrl,cuKey){ document.getElementById('fbKey').value=fbKey; document.getElementById('fbPageName').value=fbName; document.getElementById('cuName').value=cuName; document.getElementById('cuUrl').value=cuUrl; document.getElementById('cuKey').value=cuKey; }
        renderHistory();
        </script></body></html>
        """.trimIndent()
        webView.loadDataWithBaseURL("https://jstv.local", html, "text/html", "UTF-8", null)
    }
    private fun hasPermissions(): Boolean { return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED }
    private fun startCameraPreview() {
        try { if (!hasPermissions()) return; val cam = rtmpCamera ?: return; if (cam.isOnPreview) return; val rot = CameraHelper.getCameraOrientation(this); cam.startPreview(currentFacing, 1280, 720, rot) } catch (e: Exception) { try { openGlView.postDelayed({ startCameraPreview() }, 500) } catch (e2: Exception) {} }
    }
    override fun onConfigurationChanged(newConfig: Configuration) { super.onConfigurationChanged(newConfig); if (isLive) return; try { if (rtmpCamera?.isOnPreview == true) rtmpCamera?.stopPreview() } catch (e: Exception) {}; try { openGlView.postDelayed({ startCameraPreview() }, 300) } catch (e: Exception) {} }
    override fun onResume() { super.onResume(); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); try { openGlView.post { startCameraPreview() } } catch (e: Exception) {} }
    override fun onPause() { super.onPause(); if (!isLive && rtmpCamera?.isOnPreview == true) { try { rtmpCamera?.stopPreview() } catch (e: Exception) {} } }
    override fun onDestroy() { super.onDestroy(); try { if (rtmpCamera?.isOnPreview == true) rtmpCamera?.stopPreview() } catch (e: Exception) {}; try { rtmpCamera2?.stopStream() } catch (e: Exception) {} }
    inner class JsBridge {
        @JavascriptInterface fun googleLogin(mode: String) { runOnUiThread { doGoogleLogin(false, mode) } }
        @JavascriptInterface fun emailAuth(mode: String, name: String, email: String, pass: String) { runOnUiThread { doEmailAuth(mode, name, email, pass) } }
        @JavascriptInterface fun forgotPassword(email: String) { runOnUiThread { doForgotPassword(email) } }
        @JavascriptInterface fun signOut() { runOnUiThread { doSignOut() } }
        @JavascriptInterface fun tryAutoLogin() { runOnUiThread { tryAutoLogin() } }
        @JavascriptInterface fun onBackExit() { runOnUiThread { finish() } }
        @JavascriptInterface fun switchGoogleUser() { runOnUiThread { CoroutineScope(Dispatchers.Main).launch { try { CredentialManager.create(this@MainActivity).clearCredentialState(ClearCredentialStateRequest()) } catch (e: Exception) {} }; doGoogleLogin(true, pendingAuthMode) } }
        @JavascriptInterface fun requestPermissions() { runOnUiThread { try { permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) } catch (e: Exception) {} } }
        @JavascriptInterface fun saveDest(p: String, url: String, key: String, name: String) { runOnUiThread { if (jstvUserId.isBlank()) { Toast.makeText(this@MainActivity, "Login to JSTV first", Toast.LENGTH_LONG).show(); return@runOnUiThread }; setDest(p, "url", url); setDest(p, "key", key); setDest(p, "name", name); Toast.makeText(this@MainActivity, "$p key saved", Toast.LENGTH_SHORT).show() } }
        @JavascriptInterface fun loadUserDestinations() { runOnUiThread { val fbK = getDest("facebook", "key"); val fbN = getDest("facebook", "name"); val cuN = getDest("custom", "name"); val cuU = getDest("custom", "url"); val cuK = getDest("custom", "key"); val args = listOf(fbK, fbN, cuN, cuU, cuK).joinToString(",") { JSONObject.quote(it) }; webView.evaluateJavascript("fillDests($args);", null) } }
        @JavascriptInterface fun startLiveMulti(destsCsv: String, title: String) { runOnUiThread { if (jstvUserId.isBlank()) { Toast.makeText(this@MainActivity, "Login to JSTV first", Toast.LENGTH_LONG).show(); return@runOnUiThread }; startRealMulti(destsCsv) } }
        @JavascriptInterface fun stopLive() { runOnUiThread { stopRealStream() } }
        @JavascriptInterface fun flipCamera() { runOnUiThread { try { currentFacing = if (currentFacing == CameraHelper.Facing.BACK) CameraHelper.Facing.FRONT else CameraHelper.Facing.BACK; rtmpCamera?.switchCamera() } catch (e: Exception) {} } }
        @JavascriptInterface fun restartPreview() { runOnUiThread { startCameraPreview() } }
    }
    // ORIGINAL WORKING - Facebook + TikTok, no server, stream key only
    private fun startRealMulti(destsCsv: String) {
        if (isLive || pendingLive) return
        val dests = destsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (dests.isEmpty()) { Toast.makeText(this, "Tick at least 1 destination", Toast.LENGTH_LONG).show(); return }
        pendingLive = true; fbOk = false; customOk = false
        val rot = CameraHelper.getCameraOrientation(this)
        if (dests.contains("facebook")) {
            val key = getDest("facebook", "key")
            if (key.isBlank()) { Toast.makeText(this, "Facebook key missing - save it in Channels", Toast.LENGTH_LONG).show() }
            else {
                try { val cam = rtmpCamera ?: return; if (!cam.prepareAudio()) { Toast.makeText(this, "Mic failed", Toast.LENGTH_LONG).show(); return }; if (!cam.prepareVideo(1280, 720, 30, 1500 * 1024, 2, rot)) { Toast.makeText(this, "Facebook encoder failed", Toast.LENGTH_LONG).show() } else cam.startStream("rtmps://live-api-s.facebook.com:443/rtmp/${key.trim()}") } catch (e: Exception) { Toast.makeText(this, "Facebook failed: ${e.message}", Toast.LENGTH_LONG).show() }
            }
        }
        if (dests.contains("custom")) {
            val url = getDest("custom", "url"); val key = getDest("custom", "key")
            if (url.isBlank() || key.isBlank()) { Toast.makeText(this, "TikTok URL + Key missing", Toast.LENGTH_LONG).show() }
            else {
                try { if (rtmpCamera2 == null) { try { rtmpCamera2 = RtmpCamera2(openGlView, customChecker) } catch (e: Exception) { rtmpCamera2 = null } }; val cam2 = rtmpCamera2 ?: return; try { cam2.prepareAudio() } catch (e: Exception) {}; if (!cam2.prepareVideo(1280, 720, 30, 1500 * 1024, 2, rot)) { Toast.makeText(this, "TikTok encoder failed", Toast.LENGTH_LONG).show() } else { val base = url.trim().removeSuffix("/"); cam2.startStream("$base/${key.trim()}") } } catch (e: Exception) { Toast.makeText(this, "TikTok failed: ${e.message}", Toast.LENGTH_LONG).show() }
            }
        }
        Toast.makeText(this, "CONNECTING...", Toast.LENGTH_SHORT).show()
        try { openGlView.postDelayed({ if (pendingLive && !isLive) { pendingLive = false; stopRealStream(); if (::webView.isInitialized) webView.evaluateJavascript("onRealFailed();", null) } }, 15000) } catch (e: Exception) {}
    }
    private fun stopRealStream() {
        try { rtmpCamera?.stopStream() } catch (e: Exception) {}; try { rtmpCamera2?.stopStream() } catch (e: Exception) {}
        isLive = false; pendingLive = false; fbOk = false; customOk = false
        try { openGlView.postDelayed({ startCameraPreview() }, 300) } catch (e: Exception) {}
    }
    override fun onConnectionStarted(url: String) {}
    override fun onConnectionSuccess() { runOnUiThread { Toast.makeText(this, "✅ Facebook CONNECTED", Toast.LENGTH_SHORT).show() } }
    override fun onConnectionFailed(reason: String) { runOnUiThread { fbOk = false; Toast.makeText(this, "❌ Facebook FAILED: $reason", Toast.LENGTH_LONG).show() } }
    override fun onNewBitrate(bitrate: Long) { if (bitrate > 0 && !fbOk) { fbOk = true; runOnUiThread { markLive("fb") } } }
    override fun onDisconnect() { fbOk = false; if (!fbOk && !customOk) { isLive = false; pendingLive = false } }
    override fun onAuthError() { runOnUiThread { fbOk = false; Toast.makeText(this, "❌ Facebook AUTH - Wrong Key", Toast.LENGTH_LONG).show() } }
    override fun onAuthSuccess() {}
}
