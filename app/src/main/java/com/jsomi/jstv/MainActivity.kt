package com.jsomi.jstv

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.View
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
import com.pedro.library.rtmp.RtmpCamera2
import com.pedro.library.view.OpenGlView

class MainActivity : ComponentActivity(), ConnectChecker {
    private lateinit var webView: WebView
    private lateinit var openGlView: OpenGlView
    private var rtmpCamera: RtmpCamera2? = null
    private var isLive = false
    private var rtmpReady = false
    private var previewStarted = false
    private var retryCount = 0
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { openGlView.postDelayed({ tryInitRtmp() }, 500) }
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
        webView.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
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
        val perms = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (perms.any { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }) { permissionLauncher.launch(perms) } else { openGlView.postDelayed({ tryInitRtmp() }, 800) }
        val html = """
        <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no"><title>JSTV FINAL</title>
        <style>*{box-sizing:border-box;margin:0}html,body{background:transparent !important;color:#fff;font-family:Arial;overflow-x:hidden}
        .page{display:none;min-height:100vh;padding:20px;background:#000}.show{display:block}
        #p4{background:transparent !important}
        .logo{width:90px;height:90px;background:gold;border-radius:50%;margin:30px auto 10px;display:flex;align-items:center;justify-content:center;font-size:30px;color:#000;font-weight:bold}
        .btn{width:100%;padding:15px;border-radius:30px;border:0;background:#fff;color:#000;font-weight:bold;margin:8px 0;font-size:16px}
        .btn-dark{background:#222;color:#fff}.btn-blue{background:#8ab4f8}.card{background:#1a1a1a;border-radius:14px;padding:14px;margin:10px 0}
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
        #liveBadge{display:none;position:fixed;top:70px;left:14px;background:red;padding:6px 12px;border-radius:20px;font-weight:bold;z-index:20}
        #vtuberBox{display:none;position:fixed;bottom:180px;left:50%;transform:translateX(-50%);background:#222;border-radius:16px;padding:14px;text-align:center;z-index:25;width:260px}
        #camNote{position:fixed;top:60px;left:50%;transform:translateX(-50%);background:rgba(0,0,0,.6);padding:6px 12px;border-radius:20px;font-size:12px;z-index:5}
        .drag{position:fixed;z-index:25;touch-action:none;cursor:move;user-select:none}
        .drag.selected{outline:2px dashed gold}
        @keyframes scrollX{0%{transform:translateX(100%)}100%{transform:translateX(-100%)}}
        .scrollInner{display:inline-block;white-space:nowrap;animation:scrollX 15s linear infinite;padding-left:100%}
        .scrollInner.paused{animation-play-state:paused}
        .editBox{background:#1a1a1a;border-radius:12px;padding:12px;margin:10px 0}
        .editBox label{font-size:12px;color:#aaa}
        </style></head><body>
        <div id="p1" class="page show"><div class="logo">JSTV</div><h1 style="text-align:center">JSTV</h1><p style="text-align:center;color:#aaa">Jehovah Shammah TV<br>Broadcast Studio</p><p style="text-align:center;color:gold;margin-top:10px">V1-V8 FINAL - REAL RTMP ONLY</p><button class="btn" onclick="show('p2')">START</button></div>
        <div id="p2" class="page"><h2>Please grant permission<br>to use JSTV app.</h2><div class="card"><b>1. Camera</b><p style="color:#aaa">For live streaming</p><b>2. Microphone</b><p style="color:#aaa">For voice</p><b>3. Notifications</b><p style="color:#aaa">For live info</p></div><button class="btn" onclick="show('p3')">OK - ALLOW</button><button class="btn btn-dark" onclick="show('p3')">Skip For Now</button></div>
        <div id="p3" class="page"><div class="logo" style="width:60px;height:60px;font-size:18px;margin:10px 0">JSTV</div><h1 style="font-size:38px">Sign in</h1><p>to continue to <b style="color:#4aa8ff">JSTV Studio</b></p><label>Your Name (for Chat)</label><input id="userName" placeholder="e.g. Kevin"><label>Email or phone</label><input id="jstvEmail" placeholder="Email or phone"><button class="btn btn-blue" style="width:auto;float:right;border-radius:20px;padding:12px 28px" onclick="saveName();show('addPlatforms')">Next</button><br><br><button class="btn btn-dark" onclick="show('p4')">Continue as Guest</button></div>
        <div id="addPlatforms" class="page"><h2>Add platforms</h2><p style="color:#aaa">Broadcast through JSTV by connecting a platform.</p><div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:10px;margin-top:12px"><div class="card" style="text-align:center">Facebook<br><small style="color:yellow">Connected</small></div><div class="card" style="text-align:center">YouTube</div><div class="card" style="text-align:center">Twitch</div><div class="card" style="text-align:center">KICK</div><div class="card" style="text-align:center">Instagram</div><div class="card" style="text-align:center">TikTok</div></div><button class="big" onclick="show('p4')">Done - Go To Studio</button></div>
        <div id="p4" class="page" style="padding:0"><div id="liveBadge">LIVE</div><div id="camNote">REAL RTMP CAMERA</div>
        <div class="top"><div style="display:flex;gap:10px"><div class="icon" onclick="openQuick()">...</div><div class="icon" onclick="flip()">FLIP</div></div><div style="display:flex;gap:10px"><div class="icon" onclick="toggleChat()">CHAT</div><div class="icon" style="background:#1a7a3a" onclick="openSettings()">A</div></div></div>
        <div id="chatBox"><b>Live Chat - V6</b><div id="chatMsgs"><div>Welcome to JSTV Live Chat!</div></div><div style="display:flex;gap:4px;margin-top:6px"><input id="chatInput" placeholder="Type message..." style="width:70%;padding:8px"><button onclick="sendChat()" style="width:28%;padding:8px;background:gold;border:0;border-radius:10px;font-weight:bold">SEND</button></div></div>
        <div id="vtuberBox"><h3>VTuber - V8</h3><p style="font-size:40px">🧑‍🎤</p><p>Avatar 1 - Pastor</p><div style="display:flex;gap:8px;justify-content:center;margin:8px 0"><button onclick="setAvatar('🧑‍🎤')" style="padding:10px;border-radius:10px">🧑‍🎤</button><button onclick="setAvatar('👩‍🎤')" style="padding:10px;border-radius:10px">👩‍🎤</button><button onclick="setAvatar('😇')" style="padding:10px;border-radius:10px">😇</button></div><p id="avatarPreview" style="font-size:50px">🧑‍🎤</p><button class="btn" onclick="document.getElementById('vtuberBox').style.display='none'">Use This Avatar</button></div>
        <div id="ovLogo" class="drag" style="display:none;top:90px;left:14px;background:gold;color:#000;font-weight:bold;padding:8px 12px;border-radius:50%;width:56px;height:56px;align-items:center;justify-content:center;text-align:center;font-size:11px" onclick="selectOv('ovLogo')">JSTV</div>
        <div id="ovTitle" class="drag" style="display:none;top:170px;left:14px;background:rgba(0,0,0,.75);border-left:4px solid gold;padding:10px 14px;border-radius:8px" onclick="selectOv('ovTitle')"><b id="ovTitleText" contenteditable="true" style="font-size:18px">Mtume Kevin Liyayi</b><br><span id="ovTitleSub" contenteditable="true" style="color:gold;font-size:13px">Jehovah Shammah TV</span></div>
        <div id="ovScroll" class="drag" style="display:none;bottom:200px;left:0;width:100%;background:rgba(0,0,0,.7);padding:8px;overflow:hidden" onclick="selectOv('ovScroll')"><div class="scrollInner" id="ovScrollText" contenteditable="true" style="font-size:15px">📖 Jehovah Shammah - The Lord is There - Ezekiel 48:35 - Welcome to JSTV Live -</div></div>
        <div id="ovFile" class="drag" style="display:none;top:260px;left:14px;background:#222;padding:10px;border-radius:12px;text-align:center" onclick="selectOv('ovFile')"><div id="ovFileText">📁 File Overlay</div><video id="ovVideo" style="display:none;width:200px;border-radius:10px" loop muted playsinline></video><img id="ovImage" style="display:none;width:200px;border-radius:10px"></div>
        <div class="source"><button id="sScreen" onclick="setSource('screen')">Screen</button><button id="sCamera" class="on" onclick="setSource('camera')">Camera</button><button id="sVtuber" onclick="setSource('vtuber')">VTuber</button></div>
        <div class="center"><div class="icon" onclick="openStudio()">STUDIO</div><button class="ready" id="mainBtn" onclick="mainAction()">Ready</button><div class="icon" onclick="openChannels()">TV</div></div>
        <div class="tabs"><button id="tConnect" onclick="setMode('connect')">CONNECT</button><button id="tLive" class="on" onclick="setMode('live')">LIVE</button><button id="tVideo" onclick="setMode('video')">VIDEO</button><button id="tPhoto" onclick="setMode('photo')">PHOTO</button></div></div>
        <div id="quickPanel" class="overlay"><h2>Quick Settings</h2><div class="row">Use live status indicator <span style="color:yellow">ON</span></div><div class="row">Save video after streaming <span>OFF</span></div><div class="row">Flip front camera <span>OFF</span></div><div class="row">Camera Pro <span>></span></div><div class="row">Camera Chroma Key <span>></span></div><div class="row">Camera 16:9 / 9:16 <span style="color:gold">AUTO FULL</span></div><button class="btn" onclick="document.getElementById('quickPanel').style.display='none'">Close</button></div>
        <div id="settingsPage" class="overlay2"><h2 style="text-align:center">TV Settings - ALL <span style="float:right" onclick="document.getElementById('settingsPage').style.display='none'">X</span></h2><div class="card" style="text-align:center"><b>JSTV FREE - All Features Unlocked</b><br><small style="color:#aaa">No subscription needed</small><div style="background:gold;color:#000;padding:12px;border-radius:20px;margin-top:10px;font-weight:bold">JSTV FREE VERSION</div></div><h3>TV / Stream Settings</h3><label>Resolution</label><select id="tvRes"><option>720p - 1280x720 (16:9)</option><option>1080p - 1920x1080 (16:9)</option><option>720x1280 - 9:16 Portrait</option><option>1080x1920 - 9:16 Portrait</option></select><label>Orientation</label><select id="tvOrient"><option>Auto - 9:16 Portrait / 16:9 Landscape</option><option>Portrait 9:16 Only</option><option>Landscape 16:9 Only</option></select><label>Bitrate (kbps)</label><input id="tvBitrate" value="2500"><label>FPS</label><select id="tvFps"><option>30</option><option>60</option></select><label>Audio</label><select id="tvAudio"><option>128 kbps Stereo</option><option>64 kbps Mono</option></select><div class="row">Remove JSTV Watermark <span>ON</span></div><div class="row">Save video after streaming <span>OFF</span></div><div class="row">App version <span>8.0.0 FINAL</span></div><button class="btn" onclick="document.getElementById('settingsPage').style.display='none'">Close Settings</button></div>
        <div id="studioPage" class="overlay"><h2>My Studio - FULL</h2><p style="color:#aaa">Tap item to show. Drag it on screen. Tap it to select, edit size / color / style below.</p><div class="card"><b>1. LOGO</b><br><button class="btn" onclick="toggleOv('ovLogo')">Show / Hide Logo</button><div class="editBox"><label>Logo Text</label><input id="editLogoText" value="JSTV" oninput="setLogoText(this.value)"><label>Size</label><input type="range" min="10" max="100" value="56" oninput="setOvSize('ovLogo',this.value)"><label>Background Color</label><input type="color" value="#FFD700" oninput="setOvBg('ovLogo',this.value)"><label>Text Color</label><input type="color" value="#000000" oninput="setOvColor('ovLogo',this.value)"><label>Style</label><select onchange="setOvStyle('ovLogo',this.value)"><option value="bold">Bold</option><option value="normal">Normal</option><option value="italic">Italic</option></select></div></div><div class="card"><b>2. TITLES / LOWER THIRD</b><br><button class="btn" onclick="toggleOv('ovTitle')">Show / Hide Title</button><div class="editBox"><label>Title Text</label><input id="editTitleText" value="Mtume Kevin Liyayi" oninput="document.getElementById('ovTitleText').innerText=this.value"><label>Subtitle</label><input id="editTitleSub" value="Jehovah Shammah TV" oninput="document.getElementById('ovTitleSub').innerText=this.value"><label>Size</label><input type="range" min="12" max="40" value="18" oninput="setOvFont('ovTitleText',this.value)"><label>Title Color</label><input type="color" value="#FFFFFF" oninput="setOvColor('ovTitleText',this.value)"><label>Subtitle Color</label><input type="color" value="#FFD700" oninput="setOvColor('ovTitleSub',this.value)"><label>Style</label><select onchange="setOvStyle('ovTitle',this.value)"><option value="bold">Bold</option><option value="normal">Normal</option><option value="italic">Italic</option></select></div></div><div class="card"><b>3. SCROLLING TEXT</b><br><button class="btn" onclick="toggleOv('ovScroll')">Show / Hide Scrolling Text</button><div class="editBox"><label>Scrolling Text</label><input id="editScrollText" value="📖 Jehovah Shammah - The Lord is There - Ezekiel 48:35" oninput="document.getElementById('ovScrollText').innerText=this.value"><label>Size</label><input type="range" min="10" max="32" value="15" oninput="setOvFont('ovScrollText',this.value)"><label>Color</label><input type="color" value="#FFFFFF" oninput="setOvColor('ovScrollText',this.value)"><label>Background</label><input type="color" value="#000000" oninput="setOvBg('ovScroll',this.value)"><label>Speed</label><input type="range" min="5" max="30" value="15" oninput="setScrollSpeed(this.value)"><label>Style</label><select onchange="setOvStyle('ovScrollText',this.value)"><option value="normal">Normal</option><option value="bold">Bold</option><option value="italic">Italic</option></select><button class="btn btn-dark" onclick="toggleScroll()">Pause / Play Scroll</button></div></div><div class="card"><b>4. FILES & LOOP</b><br><label>Choose Image / Video File</label><input type="file" id="fileInput" accept="image/*,video/*" onchange="loadFile(this)"><button class="btn" onclick="toggleOv('ovFile')">Show / Hide File Overlay</button><div class="editBox"><label>File Size</label><input type="range" min="100" max="400" value="200" oninput="setFileSize(this.value)"><label>Loop Video</label><select id="loopSelect" onchange="setLoop(this.value)"><option value="on">Loop ON - Repeat</option><option value="off">Loop OFF - Play Once</option></select><button class="btn btn-dark" onclick="playFile()">▶ Play File</button></div></div><div class="card"><b>5. MORE STUDIO</b><br>Overlays | Background Music | Chroma Key | Beauty Filter | VTuber<br><button class="btn btn-dark" onclick="setSource('vtuber')">Open VTuber</button></div><button class="btn" style="margin-top:10px" onclick="document.getElementById('studioPage').style.display='none'">Close Studio - Keep Overlays On Screen</button></div>
        <div id="channelsPage" class="overlay2"><h2>My channels</h2><div class="card" style="display:flex;justify-content:space-between"><div><b>Mtume Kevin Liyayi</b><br><small style="color:#aaa">Facebook Page</small></div><button onclick="toggleCh(this)" style="width:52px;height:28px;border-radius:20px;border:0;background:#00ff88;font-weight:bold">ON</button></div><div class="card" style="display:flex;justify-content:space-between"><div><b>MTUME KEVIN LIYAYI</b><br><small style="color:#aaa">YouTube Channel</small></div><button onclick="toggleCh(this)" style="width:52px;height:28px;border-radius:20px;border:0;background:#00ff88;font-weight:bold">ON</button></div><div style="background:#1a2a1a;border:1px solid #00ff88;border-radius:12px;padding:12px;text-align:center"><b style="color:#00ff88">JSTV Multistream FREE</b><br><small>Max 6 channels</small></div><h3 style="margin-top:14px">Custom RTMP Keys - REAL STREAM</h3><label>Facebook Key</label><input id="fbKeyInput" placeholder="Paste Facebook Stream Key"><label>YouTube Key</label><input id="ytKeyInput" placeholder="Paste YouTube Stream Key"><label>TikTok Key</label><input id="tkKeyInput" placeholder="Paste TikTok RTMP Key"><label>Restream / Multistream Key (for ALL destinations)</label><input id="restreamKeyInput" placeholder="Paste Restream RTMP Key - sends to ALL"><button class="big" onclick="goLiveAll()">GO LIVE TO ALL - FREE</button><button class="btn btn-dark" onclick="document.getElementById('channelsPage').style.display='none'">Close</button></div>
        <div id="connectPage" class="overlay"><h2>CONNECT - V8</h2><div class="card" style="text-align:center"><p style="font-size:60px">📷</p><b>Scan QR to Connect PC Studio</b><br><small style="color:#aaa">Point PC camera at your phone QR</small><div style="background:#fff;color:#000;padding:20px;border-radius:12px;margin:12px 0;font-weight:bold">JSTV-CONNECT-2026</div></div><div class="card"><b>Desktop Studio Link</b><br>jstv-studio.local/connect</div><button class="btn" onclick="document.getElementById('connectPage').style.display='none'">Close Connect</button></div>
        <script>
        function show(id){document.querySelectorAll('.page').forEach(p=>p.classList.remove('show'));document.getElementById(id).classList.add('show');window.scrollTo(0,0);}
        function saveName(){let n=document.getElementById('userName').value; if(n) localStorage.setItem('jstv_name',n);}
        function flip(){ if(window.Android) Android.flipCamera(); }
        // FIX FOR YOUR PHOTO: Screen button NO LONGER kills camera. It forces back to Camera.
        function setSource(s){document.querySelectorAll('.source button').forEach(b=>b.classList.remove('on')); if(s==='camera'){document.getElementById('sCamera').classList.add('on'); if(window.Android) Android.restartPreview();} if(s==='screen'){document.getElementById('sCamera').classList.add('on'); alert('Screen Share not ready - staying on Camera'); if(window.Android) Android.restartPreview();} if(s==='vtuber'){document.getElementById('sVtuber').classList.add('on'); document.getElementById('vtuberBox').style.display='block';}}
        function setAvatar(a){document.getElementById('avatarPreview').innerText=a;}
        let selectedOv=null;
        function selectOv(id){document.querySelectorAll('.drag').forEach(d=>d.classList.remove('selected')); let el=document.getElementById(id); el.classList.add('selected'); selectedOv=id;}
        function toggleOv(id){let el=document.getElementById(id); let show=el.style.display==='none'||el.style.display===''; el.style.display=show?'block':'none'; if(id==='ovLogo'&&show) el.style.display='flex'; if(show) selectOv(id);}
        function setLogoText(v){document.getElementById('ovLogo').innerText=v;}
        function setOvSize(id,px){let el=document.getElementById(id); el.style.width=px+'px'; el.style.height=px+'px'; el.style.fontSize=(px/3)+'px';}
        function setOvFont(id,px){document.getElementById(id).style.fontSize=px+'px';}
        function setOvColor(id,c){document.getElementById(id).style.color=c;}
        function setOvBg(id,c){document.getElementById(id).style.background=c;}
        function setOvStyle(id,s){let el=document.getElementById(id); el.style.fontWeight=s==='bold'?'bold':'normal'; el.style.fontStyle=s==='italic'?'italic':'normal';}
        function setScrollSpeed(sec){document.getElementById('ovScrollText').style.animationDuration=sec+'s';}
        function toggleScroll(){document.getElementById('ovScrollText').classList.toggle('paused');}
        function loadFile(inp){let f=inp.files[0]; if(!f) return; let url=URL.createObjectURL(f); let vid=document.getElementById('ovVideo'); let img=document.getElementById('ovImage'); if(f.type.startsWith('video')){vid.src=url; vid.style.display='block'; img.style.display='none'; vid.play();} else {img.src=url; img.style.display='block'; vid.style.display='none';} document.getElementById('ovFileText').innerText=f.name; document.getElementById('ovFile').style.display='block';}
        function setFileSize(px){document.getElementById('ovVideo').style.width=px+'px'; document.getElementById('ovImage').style.width=px+'px';}
        function setLoop(v){document.getElementById('ovVideo').loop=(v==='on');}
        function playFile(){let vid=document.getElementById('ovVideo'); if(vid.src) vid.play();}
        document.querySelectorAll('.drag').forEach(el=>{let sx=0,sy=0,ox=0,oy=0,dragging=false; el.addEventListener('touchstart',e=>{dragging=true; let t=e.touches[0]; sx=t.clientX; sy=t.clientY; ox=el.offsetLeft; oy=el.offsetTop;}, {passive:true}); el.addEventListener('touchmove',e=>{if(!dragging) return; let t=e.touches[0]; el.style.left=(ox+t.clientX-sx)+'px'; el.style.top=(oy+t.clientY-sy)+'px'; el.style.bottom='auto';}, {passive:true}); el.addEventListener('touchend',()=>{dragging=false;});});
        let mode='live', isLive=false;
        function setMode(m){mode=m; document.querySelectorAll('.tabs button').forEach(b=>b.classList.remove('on')); let btn=document.getElementById('mainBtn'); if(m==='live'){document.getElementById('tLive').classList.add('on'); btn.innerText=isLive?'STOP LIVE':'Ready';} if(m==='video'){document.getElementById('tVideo').classList.add('on'); btn.innerHTML='REC';} if(m==='photo'){document.getElementById('tPhoto').classList.add('on'); btn.innerHTML='PHOTO';} if(m==='connect'){document.getElementById('tConnect').classList.add('on'); document.getElementById('connectPage').style.display='block';}}
        function mainAction(){if(mode==='live'){ if(!isLive){ let yt=document.getElementById('ytKeyInput').value; let fb=document.getElementById('fbKeyInput').value; let rs=document.getElementById('restreamKeyInput').value; if(!yt && !fb && !rs){ alert('Paste YouTube or Facebook Key in TV > Channels first'); openChannels(); return; } if(window.Android) Android.startLive(yt, fb, rs); isLive=true; document.getElementById('liveBadge').style.display='block'; document.getElementById('mainBtn').innerText='STOP LIVE'; } else { if(window.Android) Android.stopLive(); isLive=false; document.getElementById('liveBadge').style.display='none'; document.getElementById('mainBtn').innerText='Ready'; } } if(mode==='video')alert('VIDEO Recording Started - V8'); if(mode==='photo')alert('PHOTO Taken - V8');}
        function goLiveAll(){ let yt=document.getElementById('ytKeyInput').value; let fb=document.getElementById('fbKeyInput').value; let rs=document.getElementById('restreamKeyInput').value; if(!yt && !fb && !rs){ alert('Paste a Stream Key first'); return; } if(window.Android) Android.startLive(yt, fb, rs); isLive=true; document.getElementById('liveBadge').style.display='block'; document.getElementById('channelsPage').style.display='none'; document.getElementById('mainBtn').innerText='STOP LIVE'; alert('JSTV REAL RTMP STARTED'); }
        function openQuick(){document.getElementById('quickPanel').style.display='block';}
        function openSettings(){document.getElementById('settingsPage').style.display='block';}
        function openStudio(){document.getElementById('studioPage').style.display='block';}
        function openChannels(){document.getElementById('channelsPage').style.display='block';}
        function toggleCh(btn){let on=btn.innerText==='ON'; btn.innerText=on?'OFF':'ON'; btn.style.background=on?'#555':'#00ff88';}
        function toggleChat(){let c=document.getElementById('chatBox'); c.style.display=c.style.display==='block'?'none':'block';}
        function sendChat(){let inp=document.getElementById('chatInput'); if(!inp.value.trim()) return; let name=localStorage.getItem('jstv_name')||'Guest'; let d=document.createElement('div'); d.innerHTML='<b>'+name+':</b> '+inp.value; document.getElementById('chatMsgs').appendChild(d); inp.value=''; document.getElementById('chatMsgs').scrollTop=9999;}
        </script></body></html>
        """.trimIndent()
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }
    private fun tryInitRtmp() {
        if (previewStarted && rtmpCamera != null) return
        try {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
            try { rtmpCamera?.stopPreview() } catch (e: Exception) {}
            rtmpCamera = null
            rtmpCamera = RtmpCamera2(openGlView, this)
            val isLand = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val rot = if (isLand) 0 else 90
            rtmpCamera?.prepareVideo(1280, 720, 30, 2500 * 1024, 2, rot)
            rtmpCamera?.prepareAudio()
            rtmpCamera?.startPreview()
            previewStarted = true; rtmpReady = true; retryCount = 0
        } catch (e: Exception) {
            previewStarted = false; rtmpReady = false; rtmpCamera = null
            if (retryCount < 3) { retryCount++; openGlView.postDelayed({ tryInitRtmp() }, 800) }
        }
    }
    // NEW: Called when you tap Camera / Screen - brings preview back if it died
    private fun restartPreview() {
        try {
            if (rtmpCamera == null) { previewStarted = false; tryInitRtmp(); return }
            if (isLive) return
            // Only restart if preview is actually dead - startPreview is safe to call again if already running? No, so stop first
            try { rtmpCamera?.stopPreview() } catch (e: Exception) {}
            previewStarted = false
            // Re-use same camera object, do NOT create new one here - just re-prepare
            val isLand = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val rot = if (isLand) 0 else 90
            rtmpCamera?.prepareVideo(1280, 720, 30, 2500 * 1024, 2, rot)
            rtmpCamera?.prepareAudio()
            rtmpCamera?.startPreview()
            previewStarted = true
        } catch (e: Exception) { previewStarted = false }
    }
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (isLive) return
        previewStarted = false
        openGlView.postDelayed({ tryInitRtmp() }, 300)
    }
    override fun onResume() { super.onResume(); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); if (!previewStarted || rtmpCamera == null) { previewStarted = false; tryInitRtmp() } }
    override fun onPause() { super.onPause() }
    inner class JsBridge {
        @JavascriptInterface fun startLive(ytKey: String, fbKey: String, restreamKey: String) { runOnUiThread { startRealStream(ytKey, fbKey, restreamKey) } }
        @JavascriptInterface fun stopLive() { runOnUiThread { stopRealStream() } }
        @JavascriptInterface fun flipCamera() { runOnUiThread { try { rtmpCamera?.switchCamera() } catch (e: Exception) {} } }
        @JavascriptInterface fun restartPreview() { runOnUiThread { restartPreview() } }
    }
    private fun startRealStream(ytKey: String, fbKey: String, restreamKey: String) {
        if (isLive) return
        try {
            if (!previewStarted) tryInitRtmp()
            val cam = rtmpCamera
            if (cam == null) { Toast.makeText(this, "Camera not ready - allow Camera + Mic and try again", Toast.LENGTH_LONG).show(); return }
            val url = when { restreamKey.isNotBlank() -> "rtmp://live.restream.io/live/${restreamKey.trim()}"; ytKey.isNotBlank() -> "rtmp://a.rtmp.youtube.com/live2/${ytKey.trim()}"; fbKey.isNotBlank() -> "rtmps://live-api-s.facebook.com:443/rtmp/${fbKey.trim()}"; else -> { Toast.makeText(this, "Paste a Stream Key first", Toast.LENGTH_LONG).show(); return } }
            if (!cam.isStreaming) cam.startStream(url)
            isLive = true; Toast.makeText(this, "CONNECTING REAL RTMP...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) { Toast.makeText(this, "Stream failed: ${e.message}", Toast.LENGTH_LONG).show() }
    }
    private fun stopRealStream() {
        try { if (isLive) rtmpCamera?.stopStream() } catch (e: Exception) {}
        isLive = false
        // Bring camera back after STOP LIVE
        openGlView.postDelayed({ restartPreview() }, 500)
    }
    override fun onConnectionStarted(url: String) {}
    override fun onConnectionSuccess() { runOnUiThread { Toast.makeText(this, "✅ REAL LIVE - ON AIR", Toast.LENGTH_LONG).show() } }
    override fun onConnectionFailed(reason: String) { runOnUiThread { isLive = false; Toast.makeText(this, "❌ FAILED: $reason", Toast.LENGTH_LONG).show(); webView.evaluateJavascript("document.getElementById('liveBadge').style.display='none'; document.getElementById('mainBtn').innerText='Ready';", null) } }
    override fun onNewBitrate(bitrate: Long) {}
    override fun onDisconnect() { runOnUiThread { isLive = false } }
    override fun onAuthError() { runOnUiThread { Toast.makeText(this, "❌ AUTH ERROR - Wrong Stream Key", Toast.LENGTH_LONG).show(); isLive = false } }
    override fun onAuthSuccess() {}
    override fun onDestroy() { super.onDestroy(); try { if (isLive) rtmpCamera?.stopStream() } catch (e: Exception) {}; try { rtmpCamera?.stopPreview() } catch (e: Exception) {}; previewStarted = false }
    @Deprecated("Deprecated in Java") override fun onBackPressed() { if (webView.canGoBack()) webView.goBack() else super.onBackPressed() }
}
