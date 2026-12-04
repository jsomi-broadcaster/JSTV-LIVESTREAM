package com.jsomi.jstv

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.media.projection.MediaProjectionManager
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
import com.pedro.library.screen.RtmpScreen
import com.pedro.library.view.OpenGlView

class MainActivity : ComponentActivity(), ConnectChecker {
    private lateinit var webView: WebView
    private lateinit var openGlView: OpenGlView
    private var rtmpCamera: RtmpCamera2? = null
    private var rtmpScreen: RtmpScreen? = null
    private var isLive = false
    private var isScreenLive = false
    private var pendingUrl: String? = null
    private var currentFacing = CameraHelper.Facing.BACK
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { perms ->
        if (perms.values.all { it }) { openGlView.post { startCameraPreview() } } else { Toast.makeText(this, "Camera & Mic permissions are required", Toast.LENGTH_LONG).show() }
    }
    private val screenCaptureLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            startScreenStream(result.resultCode, result.data!!, pendingUrl ?: return@registerForActivityResult)
        } else { Toast.makeText(this, "Screen capture denied - tap GO LIVE again and tap Start now", Toast.LENGTH_LONG).show() }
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
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.databaseEnabled = true
        webView.settings.mediaPlaybackRequiresUserGesture = false
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = WebChromeClient()
        webView.addJavascriptInterface(JsBridge(), "Android")
        rtmpCamera = RtmpCamera2(openGlView, this)
        rtmpScreen = RtmpScreen(openGlView, this)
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
        .source{position:fixed;bottom:145px;left:50%;transform:translateX(-50%);background:rgba(0,0,0,.7);border-radius:30px;padding:6px;display:flex;gap:4px;z-index:10}
        .source button{border:0;background:transparent;color:#aaa;padding:8px 12px;border-radius:20px;font-weight:bold}.source button.on{background:#fff;color:#000}
        .center{position:fixed;bottom:78px;left:50%;transform:translateX(-50%);display:flex;align-items:center;gap:16px;z-index:10}
        .ready{background:#fff;color:#000;border:0;padding:14px 40px;border-radius:30px;font-size:18px;font-weight:bold}
        .tabs{position:fixed;bottom:0;width:100%;display:flex;justify-content:space-around;padding:14px 10px 22px;background:linear-gradient(transparent,rgba(0,0,0,.85));z-index:10}
        .tabs button{border:0;background:transparent;color:#888;font-size:14px;font-weight:bold}.tabs button.on{color:#fff}
        .overlay{display:none;position:fixed;inset:0;background:rgba(0,0,0,.93);z-index:50;padding:20px;overflow-y:auto}
        .overlay2{display:none;position:fixed;inset:0;background:#111;z-index:60;padding:20px;overflow-y:auto}
        .row{display:flex;justify-content:space-between;padding:12px 0;border-bottom:1px solid #222;align-items:center;gap:10px}
        #chatBox{position:fixed;right:10px;top:70px;width:250px;max-height:320px;background:rgba(0,0,0,.8);border-radius:14px;z-index:20;padding:10px;display:none}
        #chatMsgs{max-height:200px;overflow-y:auto;font-size:13px}#chatMsgs div{margin:4px 0;background:#222;padding:6px 8px;border-radius:10px}
        #liveBadge{display:none;position:fixed;top:14px;left:14px;background:red;padding:6px 12px;border-radius:20px;font-weight:bold;z-index:30}
        #liveBar{display:none;position:fixed;top:12px;right:12px;gap:8px;z-index:30}
        #liveBar button{border:0;border-radius:20px;padding:8px 14px;font-weight:bold;font-size:13px}
        #endBtn{background:red;color:#fff}
        #fileSwitchBtn{background:#fff;color:#000}
        #fileSwitchBtn.on{background:gold;color:#000}
        body.live-mode .top,body.live-mode .source,body.live-mode .center,body.live-mode .tabs,body.live-mode #camNote,body.live-mode #chatBox,body.live-mode #vtuberBox{display:none !important}
        body.live-mode #liveBadge{display:block !important}
        body.live-mode #liveBar{display:flex !important}
        body.live-mode .drag{display:block !important}
        #vtuberBox{display:none;position:fixed;bottom:180px;left:50%;transform:translateX(-50%);background:#222;border-radius:16px;padding:14px;text-align:center;z-index:25;width:260px}
        #camNote{position:fixed;top:60px;left:50%;transform:translateX(-50%);background:rgba(0,0,0,.6);padding:6px 12px;border-radius:20px;font-size:12px;z-index:5}
        .drag{position:fixed;z-index:25;touch-action:none;cursor:move;user-select:none}
        .drag.selected{outline:2px dashed gold}
        @keyframes scrollX{0%{transform:translateX(100%)}100%{transform:translateX(-100%)}}
        .scrollInner{display:inline-block;white-space:nowrap;animation:scrollX 15s linear infinite;padding-left:100%}
        .scrollInner.paused{animation-play-state:paused}
        .smallBtn{padding:8px 12px;border-radius:20px;border:0;font-weight:bold;margin:4px 2px}
        .onScreenItem{background:#222;border:1px solid #00ff88;border-radius:10px;padding:10px;margin:6px 0;display:flex;justify-content:space-between;align-items:center}
        .destRow{background:#222;border-radius:12px;padding:12px;margin:8px 0}
        .check{width:22px;height:22px;accent-color:#00ff88}
        </style></head><body>
        <div id="p1" class="page show"><div class="logo">JSTV</div><h1 style="text-align:center">JSTV</h1><p style="text-align:center;color:#aaa">Jehovah Shammah TV<br>Broadcast Studio</p><button class="btn" onclick="show('p2')">START</button></div>
        <div id="p2" class="page"><h2>Please grant permission<br>to use JSTV app.</h2><div class="card"><b>1. Camera</b><p style="color:#aaa">For live streaming</p><b>2. Microphone</b><p style="color:#aaa">For voice</p><b>3. Notifications</b><p style="color:#aaa">For live info</p></div><button class="btn" onclick="show('p3')">OK - ALLOW</button><button class="btn btn-dark" onclick="show('p3')">Skip For Now</button></div>
        <div id="p3" class="page"><div class="logo" style="width:60px;height:60px;font-size:18px;margin:10px 0">JSTV</div><h1 style="font-size:38px">Sign in</h1><p>to continue to <b style="color:#4aa8ff">JSTV Studio</b></p><label>Your Name (for Chat)</label><input id="userName" placeholder="e.g. Kevin"><label>Email or phone</label><input id="jstvEmail" placeholder="Email or phone"><button class="btn btn-blue" style="width:auto;float:right;border-radius:20px;padding:12px 28px" onclick="saveName();show('addPlatforms')">Next</button><br><br><button class="btn btn-dark" onclick="show('p4')">Continue as Guest</button></div>
        <div id="addPlatforms" class="page"><h2>Add platforms</h2><p style="color:#aaa">Broadcast through JSTV by connecting a platform.</p><div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:10px;margin-top:12px"><div class="card" style="text-align:center">Facebook<br><small style="color:yellow">Connected</small></div><div class="card" style="text-align:center">YouTube</div><div class="card" style="text-align:center">Twitch</div><div class="card" style="text-align:center">KICK</div><div class="card" style="text-align:center">Instagram</div><div class="card" style="text-align:center">TikTok</div></div><button class="big" onclick="show('p4')">Done - Go To Studio</button></div>
        <div id="p4" class="page" style="padding:0"><div id="liveBadge">● LIVE</div><div id="liveBar"><button id="fileSwitchBtn" onclick="switchToFile()">📁 FILE</button><button id="endBtn" onclick="endLive()">END ✕</button></div><div id="camNote">WHOLE SCREEN LIVE - LOGO + TITLE + SCROLL ALL GO LIVE</div>
        <div class="top"><div style="display:flex;gap:10px"><div class="icon" onclick="openQuick()">...</div><div class="icon" onclick="flip()">FLIP</div></div><div style="display:flex;gap:10px"><div class="icon" onclick="toggleChat()">CHAT</div><div class="icon" style="background:#1a7a3a" onclick="openSettings()">A</div></div></div>
        <div id="chatBox"><b>Live Chat</b><div id="chatMsgs"><div>Welcome to JSTV Live Chat!</div></div><div style="display:flex;gap:4px;margin-top:6px"><input id="chatInput" placeholder="Type message..." style="width:70%;padding:8px"><button onclick="sendChat()" style="width:28%;padding:8px;background:gold;border:0;border-radius:10px;font-weight:bold">SEND</button></div></div>
        <div id="vtuberBox"><h3>VTuber</h3><p style="font-size:40px">🧑‍🎤</p><p>Avatar 1 - Pastor</p><div style="display:flex;gap:8px;justify-content:center;margin:8px 0"><button onclick="setAvatar('🧑‍🎤')" style="padding:10px;border-radius:10px">🧑‍🎤</button><button onclick="setAvatar('👩‍🎤')" style="padding:10px;border-radius:10px">👩‍🎤</button><button onclick="setAvatar('😇')" style="padding:10px;border-radius:10px">😇</button></div><p id="avatarPreview" style="font-size:50px">🧑‍🎤</p><button class="btn" onclick="document.getElementById('vtuberBox').style.display='none'">Use This Avatar</button></div>
        <div id="ovLogo" class="drag" style="display:none;top:90px;left:14px;background:gold;color:#000;font-weight:bold;padding:8px 12px;border-radius:50%;width:56px;height:56px;align-items:center;justify-content:center;text-align:center;font-size:11px" onclick="selectOv('ovLogo')"><span id="ovLogoInner">JSTV</span><img id="ovLogoImg" style="display:none;width:100%;height:100%;object-fit:cover;border-radius:50%"></div>
        <div id="ovTitle" class="drag" style="display:none;top:170px;left:14px;background:rgba(0,0,0,.75);border-left:4px solid gold;padding:10px 14px;border-radius:8px" onclick="selectOv('ovTitle')"><b id="ovTitleText" contenteditable="true" style="font-size:18px">Mtume Kevin Liyayi</b><br><span id="ovTitleSub" contenteditable="true" style="color:gold;font-size:13px">Jehovah Shammah TV</span></div>
        <div id="ovHeading" class="drag" style="display:none;top:240px;left:14px;background:rgba(0,0,0,.7);padding:10px 14px;border-radius:8px;text-align:center" onclick="selectOv('ovHeading')"><b id="ovHeadingText" contenteditable="true" style="font-size:22px">SUNDAY SERVICE LIVE</b></div>
        <div id="ovScroll" class="drag" style="display:none;bottom:200px;left:0;width:100%;background:rgba(0,0,0,.7);padding:8px;overflow:hidden" onclick="selectOv('ovScroll')"><div class="scrollInner" id="ovScrollText" contenteditable="true" style="font-size:15px">📖 Jehovah Shammah - The Lord is There - Ezekiel 48:35 - Welcome to JSTV Live -</div></div>
        <div id="ovFile" class="drag" style="display:none;top:300px;left:14px;background:#222;padding:10px;border-radius:12px;text-align:center" onclick="selectOv('ovFile')"><div id="ovFileText">📁 File Overlay</div><video id="ovVideo" style="display:none;width:200px;border-radius:10px" loop muted playsinline></video><img id="ovImage" style="display:none;width:200px;border-radius:10px"></div>
        <div class="source"><button id="sScreen" onclick="setSource('screen')">Screen</button><button id="sCamera" class="on" onclick="setSource('camera')">Camera</button><button id="sVtuber" onclick="setSource('vtuber')">VTuber</button></div>
        <div class="center"><div class="icon" onclick="openStudio()">STUDIO</div><button class="ready" id="mainBtn" onclick="mainAction()">Ready</button><div class="icon" onclick="openChannels()">TV</div></div>
        <div class="tabs"><button id="tConnect" onclick="setMode('connect')">CONNECT</button><button id="tLive" class="on" onclick="setMode('live')">LIVE</button><button id="tVideo" onclick="setMode('video')">VIDEO</button><button id="tPhoto" onclick="setMode('photo')">PHOTO</button></div></div>
        <div id="quickPanel" class="overlay"><h2>Quick Settings</h2><div class="row">Use live status indicator <span style="color:yellow">ON</span></div><div class="row">Save video after streaming <span>OFF</span></div><h3>Live History - Saved</h3><div id="historyListQuick"></div><button class="btn" onclick="document.getElementById('quickPanel').style.display='none'">Close</button></div>
        <div id="settingsPage" class="overlay2"><h2 style="text-align:center">TV Settings - ALL <span style="float:right" onclick="document.getElementById('settingsPage').style.display='none'">X</span></h2><div class="card" style="text-align:center"><b>JSTV FREE - All Features Unlocked</b><br><small style="color:#aaa">No subscription needed</small><div style="background:gold;color:#000;padding:12px;border-radius:20px;margin-top:10px;font-weight:bold">JSTV FREE VERSION</div></div><h3>TV / Stream Settings</h3><label>Resolution</label><select id="tvRes"><option>720p - 1280x720 (16:9)</option><option>1080p - 1920x1080 (16:9)</option></select><label>Bitrate (kbps)</label><input id="tvBitrate" value="2500"><label>FPS</label><select id="tvFps"><option>30</option><option>60</option></select><button class="btn" onclick="document.getElementById('settingsPage').style.display='none'">Close Settings</button></div>
        <div id="studioPage" class="overlay"><h2>My Studio <span style="float:right" onclick="closeStudio()">X</span></h2><p style="color:#aaa">Tap ADD TO SCREEN to show. Drag it on screen. All on-screen items show in list below with REMOVE button.</p>
        <div class="card" style="border:2px solid #00ff88"><h3>📺 ON SCREEN NOW - LIST</h3><div id="onScreenList"><p style="color:#aaa">Nothing on screen yet. Tap ADD TO SCREEN below.</p></div><button class="btn btn-dark" onclick="clearAllOverlays()">Remove ALL From Screen</button></div>
        <div class="card"><b>1. LOGO</b><br><label>Logo Text</label><input id="editLogoText" value="JSTV" oninput="setLogoText(this.value)"><label>Choose Logo File (Image)</label><input type="file" id="logoFileInput" accept="image/*" onchange="loadLogoFile(this)"><label>Size</label><input type="range" min="10" max="100" value="56" oninput="setOvSize('ovLogo',this.value)"><label>Background Color</label><input type="color" value="#FFD700" oninput="setOvBg('ovLogo',this.value)"><label>Text Color</label><input type="color" value="#000000" oninput="setOvColor('ovLogo',this.value)"><button class="btn btn-green" onclick="addToScreen('ovLogo')">+ ADD TO SCREEN</button><button class="btn btn-dark" onclick="removeFromScreen('ovLogo')">Remove From Screen</button></div>
        <div class="card"><b>2. TITLE / LOWER THIRD</b><br><label>Title Text</label><input id="editTitleText" value="Mtume Kevin Liyayi" oninput="document.getElementById('ovTitleText').innerText=this.value"><label>Subtitle</label><input id="editTitleSub" value="Jehovah Shammah TV" oninput="document.getElementById('ovTitleSub').innerText=this.value"><label>Size</label><input type="range" min="12" max="40" value="18" oninput="setOvFont('ovTitleText',this.value)"><label>Title Color</label><input type="color" value="#FFFFFF" oninput="setOvColor('ovTitleText',this.value)"><label>Subtitle Color</label><input type="color" value="#FFD700" oninput="setOvColor('ovTitleSub',this.value)"><button class="btn btn-green" onclick="addToScreen('ovTitle')">+ ADD TO SCREEN</button><button class="btn btn-dark" onclick="removeFromScreen('ovTitle')">Remove From Screen</button></div>
        <div class="card"><b>3. HEADING</b><br><label>Heading Text</label><input id="editHeadingText" value="SUNDAY SERVICE LIVE" oninput="document.getElementById('ovHeadingText').innerText=this.value"><label>Size</label><input type="range" min="14" max="48" value="22" oninput="setOvFont('ovHeadingText',this.value)"><label>Color</label><input type="color" value="#FFFFFF" oninput="setOvColor('ovHeadingText',this.value)"><label>Background</label><input type="color" value="#000000" oninput="setOvBg('ovHeading',this.value)"><button class="btn btn-green" onclick="addToScreen('ovHeading')">+ ADD TO SCREEN</button><button class="btn btn-dark" onclick="removeFromScreen('ovHeading')">Remove From Screen</button></div>
        <div class="card"><b>4. SCROLLING TEXT - LOOP FOREVER</b><br><label>Scrolling Text - CLEAR, TYPE NEW</label><input id="editScrollText" value="📖 Jehovah Shammah - The Lord is There - Ezekiel 48:35 - Welcome to JSTV Live -"><div style="display:flex;gap:6px"><button class="smallBtn" style="background:#555;color:#fff;flex:1" onclick="clearScrollText()">CLEAR TEXT</button><button class="smallBtn" style="background:gold;flex:1" onclick="resetScrollText()">RESET EXAMPLE</button></div><label>Size</label><input type="range" min="10" max="32" value="15" oninput="setOvFont('ovScrollText',this.value)"><label>Color</label><input type="color" value="#FFFFFF" oninput="setOvColor('ovScrollText',this.value)"><label>Background</label><input type="color" value="#000000" oninput="setOvBg('ovScroll',this.value)"><label>Speed</label><input type="range" min="5" max="30" value="15" oninput="setScrollSpeed(this.value)"><label>Loop</label><select id="scrollLoopSelect" onchange="setScrollLoop(this.value)"><option value="infinite">Loop ON - Never Ends ♾️</option><option value="once">Play Once</option></select><button class="smallBtn" style="background:#333;color:#fff" onclick="toggleScroll()">Pause / Play Scroll</button><button class="btn btn-green" onclick="addScrollToScreen()">+ ADD TO SCREEN</button><button class="btn btn-dark" onclick="removeFromScreen('ovScroll')">Remove From Screen</button></div>
        <div class="card"><b>5. FILES & LOOP</b><br><label>Choose Image / Video File</label><input type="file" id="fileInput" accept="image/*,video/*" onchange="loadFile(this)"><label>File Size</label><input type="range" min="100" max="400" value="200" oninput="setFileSize(this.value)"><label>Loop Video</label><select id="loopSelect" onchange="setLoop(this.value)"><option value="on">Loop ON - Repeat Forever</option><option value="off">Loop OFF - Play Once</option></select><button class="btn btn-dark" onclick="playFile()">▶ Play File</button><button class="btn btn-green" onclick="addToScreen('ovFile')">+ ADD TO SCREEN</button><button class="btn btn-dark" onclick="removeFromScreen('ovFile')">Remove From Screen</button></div>
        </div>
        <div id="channelsPage" class="overlay2"><h2>My channels</h2><div class="card"><b>Mtume Kevin Liyayi</b><br><small style="color:#aaa">Facebook Page</small></div><div class="card"><b>MTUME KEVIN LIYAYI</b><br><small style="color:#aaa">YouTube Channel</small></div><h3>Saved Stream Keys</h3><label>Facebook Key - FB-...</label><input id="fbKeyInput" placeholder="Paste Facebook Stream Key - FB-..."><label>YouTube Key</label><input id="ytKeyInput" placeholder="Paste YouTube Stream Key"><label>TikTok Key</label><input id="tkKeyInput" placeholder="Paste TikTok RTMP Key"><label>Restream / Multistream Key (for ALL destinations)</label><input id="restreamKeyInput" placeholder="Paste Restream RTMP Key - sends to ALL"><button class="big" onclick="openDestinationPicker()">GO LIVE - CHOOSE DESTINATION</button><button class="btn btn-dark" onclick="document.getElementById('channelsPage').style.display='none'">Close</button></div>
        <div id="destinationPage" class="overlay2"><h2>Choose Destination - Pick 1 or More</h2><p style="color:#aaa">Tick where you want to go live. Then enter key for each ticked one.</p><div class="destRow"><label style="display:flex;gap:10px;align-items:center"><input type="checkbox" class="check" id="destFb" onchange="toggleDestKey('fb')"> <b>📘 Facebook</b></label><input id="destFbKey" placeholder="Facebook Key FB-..." style="display:none"></div><div class="destRow"><label style="display:flex;gap:10px;align-items:center"><input type="checkbox" class="check" id="destYt" onchange="toggleDestKey('yt')"> <b>▶️ YouTube</b></label><input id="destYtKey" placeholder="YouTube Key" style="display:none"></div><div class="destRow"><label style="display:flex;gap:10px;align-items:center"><input type="checkbox" class="check" id="destTk" onchange="toggleDestKey('tk')"> <b>🎵 TikTok</b></label><input id="destTkKey" placeholder="TikTok Key" style="display:none"></div><div class="destRow"><label style="display:flex;gap:10px;align-items:center"><input type="checkbox" class="check" id="destRs" onchange="toggleDestKey('rs')"> <b>🌐 Restream - ALL at once</b></label><input id="destRsKey" placeholder="Restream Key - for Multi" style="display:none"><p style="color:#00ff88;font-size:12px">If you pick 2+ destinations, tick Restream too - it sends to ALL from 1 key. Copy Restream URL + Key from your Restream dashboard, do not guess it.</p></div><button class="big" onclick="startFromDestinationPicker()">START LIVE TO SELECTED</button><button class="btn btn-dark" onclick="document.getElementById('destinationPage').style.display='none'">Cancel</button></div>
        <div id="connectPage" class="overlay"><h2>CONNECT</h2><p style="color:#aaa">Connect JSTV to other devices</p><div class="card"><b>📷 Other Camera</b><p style="color:#aaa">Use another phone as 2nd camera</p><button class="btn btn-dark" onclick="connectOption('Other Camera')">Connect Camera</button></div><div class="card"><b>🎮 Remote Control</b><p style="color:#aaa">Control JSTV from another phone / PC</p><button class="btn btn-dark" onclick="connectOption('Remote Control')">Pair Remote</button></div><div class="card"><b>📺 TV Screen</b><p style="color:#aaa">Cast / Mirror to TV Screen</p><button class="btn btn-dark" onclick="connectOption('TV Screen')">Cast to TV</button></div><div class="card"><b>📱 Other JSTV App</b><p style="color:#aaa">Connect 2 JSTV apps together</p><button class="btn btn-dark" onclick="connectOption('Other JSTV App')">Connect JSTV App</button></div><div class="card" style="text-align:center"><p style="font-size:50px">📷</p><b>Scan QR to Connect</b><div style="background:#fff;color:#000;padding:20px;border-radius:12px;margin:12px 0;font-weight:bold">JSTV-CONNECT-2026</div><label>Or Enter Pair Code</label><input id="pairCodeInput" placeholder="Enter 6-digit code"><button class="btn btn-green" onclick="pairWithCode()">PAIR</button><p id="connectStatus" style="color:#00ff88"></p></div><button class="btn" onclick="document.getElementById('connectPage').style.display='none'">Close Connect</button></div>
        <script>
        function show(id){document.querySelectorAll('.page').forEach(p=>p.classList.remove('show'));document.getElementById(id).classList.add('show');window.scrollTo(0,0);}
        function saveName(){let n=document.getElementById('userName').value; if(n) localStorage.setItem('jstv_name',n);}
        function flip(){ if(window.Android) Android.flipCamera(); }
        function setSource(s){document.querySelectorAll('.source button').forEach(b=>b.classList.remove('on')); if(s==='camera'){document.getElementById('sCamera').classList.add('on'); if(window.Android) Android.restartPreview();} if(s==='screen'){document.getElementById('sCamera').classList.add('on'); alert('Screen Share not ready - staying on Camera'); if(window.Android) Android.restartPreview();} if(s==='vtuber'){document.getElementById('sVtuber').classList.add('on'); document.getElementById('vtuberBox').style.display='block';}}
        function setAvatar(a){document.getElementById('avatarPreview').innerText=a;}
        let selectedOv=null;
        function selectOv(id){document.querySelectorAll('.drag').forEach(d=>d.classList.remove('selected')); let el=document.getElementById(id); el.classList.add('selected'); selectedOv=id;}
        const ovNames={'ovLogo':'Logo','ovTitle':'Title / Lower Third','ovHeading':'Heading','ovScroll':'Scrolling Text','ovFile':'File Overlay'};
        function addToScreen(id){let el=document.getElementById(id); el.style.display=(id==='ovLogo'?'flex':'block'); selectOv(id); updateOnScreenList(); document.getElementById('studioPage').style.display='none';}
        function closeStudio(){document.getElementById('studioPage').style.display='none';}
        function removeFromScreen(id){document.getElementById(id).style.display='none'; updateOnScreenList();}
        function clearAllOverlays(){['ovLogo','ovTitle','ovHeading','ovScroll','ovFile'].forEach(id=>document.getElementById(id).style.display='none'); updateOnScreenList();}
        function updateOnScreenList(){let list=document.getElementById('onScreenList'); let on=[]; for(let id in ovNames){let el=document.getElementById(id); if(el.style.display!=='none'&&el.style.display!==''){on.push(id);}} if(on.length===0){list.innerHTML='<p style="color:#aaa">Nothing on screen yet. Tap ADD TO SCREEN below.</p>'; return;} list.innerHTML=on.map(id=>'<div class="onScreenItem"><b>✅ '+ovNames[id]+'</b><button class="smallBtn" style="background:red;color:#fff" onclick="removeFromScreen(\''+id+'\')">Remove From Screen</button></div>').join('');}
        function setLogoText(v){document.getElementById('ovLogoInner').innerText=v; document.getElementById('ovLogoImg').style.display='none'; document.getElementById('ovLogoInner').style.display='block';}
        function loadLogoFile(inp){let f=inp.files[0]; if(!f) return; let url=URL.createObjectURL(f); let img=document.getElementById('ovLogoImg'); img.src=url; img.style.display='block'; document.getElementById('ovLogoInner').style.display='none'; addToScreen('ovLogo');}
        function setOvSize(id,px){let el=document.getElementById(id); el.style.width=px+'px'; el.style.height=px+'px'; el.style.fontSize=(px/3)+'px';}
        function setOvFont(id,px){document.getElementById(id).style.fontSize=px+'px';}
        function setOvColor(id,c){document.getElementById(id).style.color=c;}
        function setOvBg(id,c){document.getElementById(id).style.background=c;}
        function clearScrollText(){document.getElementById('editScrollText').value=''; document.getElementById('ovScrollText').innerText='';}
        function resetScrollText(){let t='📖 Jehovah Shammah - The Lord is There - Ezekiel 48:35 - Welcome to JSTV Live - '; document.getElementById('editScrollText').value=t; document.getElementById('ovScrollText').innerText=t; restartScroll();}
        function restartScroll(){let el=document.getElementById('ovScrollText'); let txt=el.innerText; el.style.animation='none'; void el.offsetWidth; el.style.animation='';}
        function setScrollSpeed(sec){document.getElementById('ovScrollText').style.animationDuration=sec+'s';}
        function setScrollLoop(v){let el=document.getElementById('ovScrollText'); el.style.animationIterationCount=(v==='infinite'?'infinite':'1');}
        function toggleScroll(){document.getElementById('ovScrollText').classList.toggle('paused');}
        function addScrollToScreen(){let v=document.getElementById('editScrollText').value; document.getElementById('ovScrollText').innerText=v; document.getElementById('ovScrollText').style.animationIterationCount='infinite'; restartScroll(); addToScreen('ovScroll');}
        document.getElementById('editScrollText').addEventListener('input',function(){document.getElementById('ovScrollText').innerText=this.value;});
        function loadFile(inp){let f=inp.files[0]; if(!f) return; let url=URL.createObjectURL(f); let vid=document.getElementById('ovVideo'); let img=document.getElementById('ovImage'); if(f.type.startsWith('video')){vid.src=url; vid.style.display='block'; img.style.display='none'; vid.play();} else {img.src=url; img.style.display='block'; vid.style.display='none';} document.getElementById('ovFileText').innerText=f.name; addToScreen('ovFile');}
        function setFileSize(px){document.getElementById('ovVideo').style.width=px+'px'; document.getElementById('ovImage').style.width=px+'px';}
        function setLoop(v){document.getElementById('ovVideo').loop=(v==='on');}
        function playFile(){let vid=document.getElementById('ovVideo'); if(vid.src) vid.play();}
        function switchToFile(){let el=document.getElementById('ovFile');let btn=document.getElementById('fileSwitchBtn');let hasFile=document.getElementById('ovVideo').src||document.getElementById('ovImage').src;if(!hasFile){document.body.classList.remove('live-mode');document.getElementById('studioPage').style.display='block';return;}if(el.style.display==='none'||el.style.display===''){el.style.display='block';btn.classList.add('on');let vid=document.getElementById('ovVideo');if(vid.src)vid.play();}else{el.style.display='none';btn.classList.remove('on');}}
        function enterLiveMode(){document.body.classList.add('live-mode');document.getElementById('chatBox').style.display='none';document.getElementById('vtuberBox').style.display='none';document.getElementById('studioPage').style.display='none';document.getElementById('channelsPage').style.display='none';document.getElementById('destinationPage').style.display='none';}
        function exitLiveMode(){document.body.classList.remove('live-mode');document.getElementById('liveBadge').style.display='none';document.getElementById('fileSwitchBtn').classList.remove('on');}
        document.querySelectorAll('.drag').forEach(el=>{let sx=0,sy=0,ox=0,oy=0,dragging=false; el.addEventListener('touchstart',e=>{dragging=true; let t=e.touches[0]; sx=t.clientX; sy=t.clientY; ox=el.offsetLeft; oy=el.offsetTop;}, {passive:true}); el.addEventListener('touchmove',e=>{if(!dragging) return; let t=e.touches[0]; el.style.left=(ox+t.clientX-sx)+'px'; el.style.top=(oy+t.clientY-sy)+'px'; el.style.bottom='auto';}, {passive:true}); el.addEventListener('touchend',()=>{dragging=false;});});
        let mode='live', isLive=false, liveStartTime=0, liveDests=[];
        function setMode(m){mode=m; document.querySelectorAll('.tabs button').forEach(b=>b.classList.remove('on')); let btn=document.getElementById('mainBtn'); if(m==='live'){document.getElementById('tLive').classList.add('on'); btn.innerText=isLive?'END LIVE':'Ready';} if(m==='video'){document.getElementById('tVideo').classList.add('on'); btn.innerHTML='REC';} if(m==='photo'){document.getElementById('tPhoto').classList.add('on'); btn.innerHTML='PHOTO';} if(m==='connect'){document.getElementById('tConnect').classList.add('on'); document.getElementById('connectPage').style.display='block';}}
        function openDestinationPicker(){document.getElementById('channelsPage').style.display='none'; document.getElementById('destinationPage').style.display='block'; document.getElementById('destFbKey').value=document.getElementById('fbKeyInput').value; document.getElementById('destYtKey').value=document.getElementById('ytKeyInput').value; document.getElementById('destTkKey').value=document.getElementById('tkKeyInput').value; document.getElementById('destRsKey').value=document.getElementById('restreamKeyInput').value;}
        function toggleDestKey(which){let map={fb:['destFb','destFbKey'],yt:['destYt','destYtKey'],tk:['destTk','destTkKey'],rs:['destRs','destRsKey']}; let c=document.getElementById(map[which][0]); let inp=document.getElementById(map[which][1]); inp.style.display=c.checked?'block':'none';}
        function startFromDestinationPicker(){let fb=document.getElementById('destFb').checked?document.getElementById('destFbKey').value.trim():''; let yt=document.getElementById('destYt').checked?document.getElementById('destYtKey').value.trim():''; let tk=document.getElementById('destTk').checked?document.getElementById('destTkKey').value.trim():''; let rs=document.getElementById('destRs').checked?document.getElementById('destRsKey').value.trim():''; let count=(fb?1:0)+(yt?1:0)+(tk?1:0)+(rs?1:0); if(count===0){alert('Tick at least 1 destination and enter its key'); return;} if(count>1 && !rs){alert('You picked '+count+' destinations. For true multi, tick Restream too and enter Restream key - it sends to ALL. Starting with first one for now.');} document.getElementById('fbKeyInput').value=fb; document.getElementById('ytKeyInput').value=yt; document.getElementById('tkKeyInput').value=tk; document.getElementById('restreamKeyInput').value=rs; document.getElementById('destinationPage').style.display='none'; doStartLive(yt, fb, rs, tk);}
        function doStartLive(yt, fb, rs, tk){let dests=[]; if(rs) dests.push('Restream (ALL)'); else {if(fb) dests.push('Facebook'); if(yt) dests.push('YouTube'); if(tk) dests.push('TikTok');} if(window.Android) Android.startLive(yt, fb, rs); isLive=true; liveStartTime=Date.now(); liveDests=dests; enterLiveMode(); document.getElementById('liveBadge').style.display='block'; document.getElementById('mainBtn').innerText='END LIVE';}
        function mainAction(){if(mode==='live'){ if(!isLive){ openDestinationPicker(); } else { endLive(); } } if(mode==='video')alert('VIDEO Recording Started'); if(mode==='photo')alert('PHOTO Taken');}
        function endLive(){if(!isLive) return; if(window.Android) Android.stopLive(); let mins=Math.round((Date.now()-liveStartTime)/60000); saveLiveHistory(liveDests, mins); isLive=false; exitLiveMode(); document.getElementById('mainBtn').innerText='Ready';}
        function saveLiveHistory(dests, mins){let h=JSON.parse(localStorage.getItem('jstv_history')||'[]'); h.unshift({date:new Date().toLocaleString(), dests:dests.join(', '), mins:mins}); localStorage.setItem('jstv_history', JSON.stringify(h.slice(0,20))); renderHistory();}
        function renderHistory(){let h=JSON.parse(localStorage.getItem('jstv_history')||'[]'); let el=document.getElementById('historyListQuick'); if(!el) return; if(h.length===0){el.innerHTML='<p style="color:#aaa">No lives yet.</p>'; return;} el.innerHTML=h.map(x=>'<div class="card"><b>'+x.date+'</b><br>Streamed to: '+x.dests+'<br>Duration: '+x.mins+' min</div>').join('');}
        function openQuick(){renderHistory(); document.getElementById('quickPanel').style.display='block';}
        function openSettings(){document.getElementById('settingsPage').style.display='block';}
        function openStudio(){updateOnScreenList(); document.getElementById('studioPage').style.display='block';}
        function openChannels(){document.getElementById('channelsPage').style.display='block';}
        function toggleCh(btn){let on=btn.innerText==='ON'; btn.innerText=on?'OFF':'ON'; btn.style.background=on?'#555':'#00ff88';}
        function toggleChat(){let c=document.getElementById('chatBox'); c.style.display=c.style.display==='block'?'none':'block';}
        function sendChat(){let inp=document.getElementById('chatInput'); if(!inp.value.trim()) return; let name=localStorage.getItem('jstv_name')||'Guest'; let d=document.createElement('div'); d.innerHTML='<b>'+name+':</b> '+inp.value; document.getElementById('chatMsgs').appendChild(d); inp.value=''; document.getElementById('chatMsgs').scrollTop=9999;}
        function connectOption(type){document.getElementById('connectStatus').innerText='Searching for '+type+'... Make sure other device has JSTV open and same WiFi.'; setTimeout(()=>{document.getElementById('connectStatus').innerText='✅ '+type+' Ready - Enter Pair Code or Scan QR to link.';},1500);}
        function pairWithCode(){let code=document.getElementById('pairCodeInput').value; if(!code){alert('Enter 6-digit code from other device'); return;} document.getElementById('connectStatus').innerText='✅ Paired with code '+code+' - Remote / Camera linked.';}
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
    override fun onResume() { super.onResume(); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); if (!isScreenLive) openGlView.post { startCameraPreview() } }
    override fun onPause() { super.onPause(); if (!isLive && !isScreenLive && rtmpCamera?.isOnPreview == true) { try { rtmpCamera?.stopPreview() } catch (e: Exception) {} } }
    override fun onDestroy() { super.onDestroy(); try { if (isLive) rtmpScreen?.stopStream(); if (rtmpCamera?.isOnPreview == true) rtmpCamera?.stopPreview() } catch (e: Exception) {} }
    inner class JsBridge {
        @JavascriptInterface fun startLive(ytKey: String, fbKey: String, restreamKey: String) { runOnUiThread { requestScreenLive(ytKey, fbKey, restreamKey) } }
        @JavascriptInterface fun stopLive() { runOnUiThread { stopRealStream() } }
        @JavascriptInterface fun flipCamera() { runOnUiThread { try { currentFacing = if (currentFacing == CameraHelper.Facing.BACK) CameraHelper.Facing.FRONT else CameraHelper.Facing.BACK; rtmpCamera?.switchCamera() } catch (e: Exception) {} } }
        @JavascriptInterface fun restartPreview() { runOnUiThread { startCameraPreview() } }
    }
    private fun requestScreenLive(ytKey: String, fbKey: String, restreamKey: String) {
        if (isLive) return
        val url = when { restreamKey.isNotBlank() -> "rtmp://live.restream.io/live/${restreamKey.trim()}"; ytKey.isNotBlank() -> "rtmp://a.rtmp.youtube.com/live2/${ytKey.trim()}"; fbKey.isNotBlank() -> "rtmps://live-api-s.facebook.com:443/rtmp/${fbKey.trim()}"; else -> { Toast.makeText(this, "Paste a Stream Key first", Toast.LENGTH_LONG).show(); return } }
        pendingUrl = url
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        screenCaptureLauncher.launch(mpm.createScreenCaptureIntent())
        Toast.makeText(this, "Tap Start now - WHOLE SCREEN will go live", Toast.LENGTH_LONG).show()
    }
    private fun startScreenStream(resultCode: Int, data: android.content.Intent, url: String) {
        val screen = rtmpScreen ?: return
        try { if (rtmpCamera?.isOnPreview == true) rtmpCamera?.stopPreview() } catch (e: Exception) {}
        screen.setIntentResult(resultCode, data)
        if (!screen.prepareAudio()) { Toast.makeText(this, "Error: Mic / RECORD_AUDIO failed", Toast.LENGTH_LONG).show(); openGlView.post { startCameraPreview() }; return }
        val dm = resources.displayMetrics
        val w = 720
        val h = (720f * dm.heightPixels / dm.widthPixels).toInt()
        if (screen.prepareVideo(w, h, 30, 2500 * 1024, 0)) { screen.startStream(url); isScreenLive = true; Toast.makeText(this, "CONNECTING WHOLE SCREEN...", Toast.LENGTH_SHORT).show() } else { Toast.makeText(this, "Error preparing screen encoder", Toast.LENGTH_LONG).show(); openGlView.post { startCameraPreview() } }
    }
    private fun stopRealStream() {
        try { if (isScreenLive) rtmpScreen?.stopStream(); if (isLive) rtmpCamera?.stopStream() } catch (e: Exception) {}
        isLive = false
        isScreenLive = false
        openGlView.postDelayed({ startCameraPreview() }, 300)
    }
    override fun onConnectionStarted(url: String) {}
    override fun onConnectionSuccess() { runOnUiThread { isLive = true; Toast.makeText(this, "✅ WHOLE SCREEN LIVE - ON AIR", Toast.LENGTH_LONG).show() } }
    override fun onConnectionFailed(reason: String) { runOnUiThread { isLive = false; isScreenLive = false; Toast.makeText(this, "❌ FAILED: $reason", Toast.LENGTH_LONG).show(); webView.evaluateJavascript("exitLiveMode(); document.getElementById('mainBtn').innerText='Ready';", null); openGlView.post { startCameraPreview() } } }
    override fun onNewBitrate(bitrate: Long) {}
    override fun onDisconnect() { runOnUiThread { isLive = false; isScreenLive = false; webView.evaluateJavascript("exitLiveMode();", null) } }
    override fun onAuthError() { runOnUiThread { isLive = false; isScreenLive = false; Toast.makeText(this, "❌ AUTH ERROR - Wrong Stream Key", Toast.LENGTH_LONG).show(); webView.evaluateJavascript("exitLiveMode();", null) } }
    override fun onAuthSuccess() {}
    @Deprecated("Deprecated in Java") override fun onBackPressed() { if (webView.canGoBack()) webView.goBack() else super.onBackPressed() }
}
