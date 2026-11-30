package com.jsomi.jstv

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.all { it }) {
            webView.evaluateJavascript("startCam()", null)
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        webView = WebView(this)
        setContentView(webView)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.mediaPlaybackRequiresUserGesture = false
        webView.settings.allowFileAccess = true
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread { request.grant(request.resources) }
            }
        }
        val perms = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (perms.any { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }) {
            permissionLauncher.launch(perms)
        }
        val html = """
        <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width, initial-scale=1">
        <style>*{box-sizing:border-box;margin:0}body{background:#000;color:#fff;font-family:Arial}
        .page{display:none;min-height:100vh;padding:20px}.show{display:block}
        .logo{width:90px;height:90px;background:gold;border-radius:50%;margin:30px auto 10px;display:flex;align-items:center;justify-content:center;font-size:30px;color:#000;font-weight:bold}
        .btn{width:100%;padding:15px;border-radius:30px;border:0;background:#fff;color:#000;font-weight:bold;margin:8px 0;font-size:16px}
        .btn-dark{background:#222;color:#fff}.btn-blue{background:#8ab4f8}.card{background:#1a1a1a;border-radius:14px;padding:14px;margin:10px 0}
        input{width:100%;padding:12px;border-radius:10px;background:#222;color:#fff;border:1px solid #333;margin:6px 0}
        .big{width:100%;padding:16px;background:red;color:#fff;border:0;border-radius:14px;font-size:18px;font-weight:bold}
        #cam{position:fixed;top:0;left:0;width:100%;height:100%;object-fit:cover;z-index:0;background:#000}
        .top{position:fixed;top:0;width:100%;display:flex;justify-content:space-between;padding:14px;z-index:10}
        .icon{width:42px;height:42px;background:rgba(0,0,0,.6);border-radius:50%;display:flex;align-items:center;justify-content:center;font-size:16px}
        .source{position:fixed;bottom:145px;left:50%;transform:translateX(-50%);background:rgba(0,0,0,.7);border-radius:30px;padding:6px;display:flex;gap:4px;z-index:10}
        .source button{border:0;background:transparent;color:#aaa;padding:8px 12px;border-radius:20px;font-weight:bold}.source button.on{background:#fff;color:#000}
        .center{position:fixed;bottom:78px;left:50%;transform:translateX(-50%);display:flex;align-items:center;gap:16px;z-index:10}
        .ready{background:#fff;color:#000;border:0;padding:14px 40px;border-radius:30px;font-size:18px;font-weight:bold}
        .tabs{position:fixed;bottom:0;width:100%;display:flex;justify-content:space-around;padding:14px 10px 22px;background:linear-gradient(transparent,rgba(0,0,0,.85));z-index:10}
        .tabs button{border:0;background:transparent;color:#888;font-size:14px;font-weight:bold}.tabs button.on{color:#fff}
        .overlay{display:none;position:fixed;inset:0;background:rgba(0,0,0,.93);z-index:50;padding:20px;overflow-y:auto}
        .overlay2{display:none;position:fixed;inset:0;background:#111;z-index:60;padding:20px;overflow-y:auto}
        .row{display:flex;justify-content:space-between;padding:12px 0;border-bottom:1px solid #222}
        #chatBox{position:fixed;right:10px;top:70px;width:250px;background:rgba(0,0,0,.8);border-radius:14px;z-index:20;padding:10px;display:none}
        #chatMsgs{max-height:200px;overflow-y:auto;font-size:13px}#chatMsgs div{margin:4px 0;background:#222;padding:6px 8px;border-radius:10px}
        #tapCam{position:fixed;top:45%;left:50%;transform:translate(-50%,-50%);z-index:5;background:gold;color:#000;border:0;padding:16px 30px;border-radius:30px;font-weight:bold;font-size:18px}
        #liveBadge{display:none;position:fixed;top:70px;left:14px;background:red;padding:6px 12px;border-radius:20px;font-weight:bold;z-index:20}
        #vtuberBox{display:none;position:fixed;bottom:180px;left:50%;transform:translateX(-50%);background:#222;border-radius:16px;padding:14px;text-align:center;z-index:25;width:260px}
        </style></head><body>
        <div id="p1" class="page show"><div class="logo">JSTV</div><h1 style="text-align:center">JSTV</h1><p style="text-align:center;color:#aaa">Jehovah Shammah TV<br>Broadcast Studio</p><p style="text-align:center;color:gold;margin-top:10px">V1-V8 COMPLETE</p><button class="btn" onclick="show('p2')">START</button></div>
        <div id="p2" class="page"><h2>Please grant permission<br>to use JSTV app.</h2><div class="card"><b>1. Camera</b><p style="color:#aaa">For live streaming</p><b>2. Microphone</b><p style="color:#aaa">For voice</p></div><button class="btn" onclick="askPerm()">OK - ALLOW</button><button class="btn btn-dark" onclick="show('p3')">Skip For Now</button></div>
        <div id="p3" class="page"><h1 style="font-size:38px">Sign in</h1><p>to continue to <b style="color:#4aa8ff">JSTV Studio</b></p><label>Your Name</label><input id="userName" placeholder="e.g. Kevin"><label>Email or phone</label><input placeholder="Email or phone"><button class="btn btn-blue" style="width:auto;float:right;border-radius:20px;padding:12px 28px" onclick="saveName();show('addPlatforms')">Next</button><br><br><button class="btn btn-dark" onclick="show('p4')">Continue as Guest</button></div>
        <div id="addPlatforms" class="page"><h2>Add platforms</h2><div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:10px"><div class="card" style="text-align:center">Facebook<br><small style="color:yellow">Connected</small></div><div class="card" style="text-align:center">YouTube</div><div class="card" style="text-align:center">Twitch</div><div class="card" style="text-align:center">KICK</div><div class="card" style="text-align:center">Instagram</div><div class="card" style="text-align:center">TikTok</div></div><button class="big" onclick="show('p4')">Done - Go To Studio</button></div>
        <div id="p4" class="page" style="padding:0"><video id="cam" autoplay muted playsinline onclick="startCam()"></video><button id="tapCam" onclick="startCam()">▶ TAP TO START CAMERA</button><div id="liveBadge">LIVE</div>
        <div class="top"><div style="display:flex;gap:10px"><div class="icon" onclick="openQuick()">...</div><div class="icon" onclick="flip()">FLIP</div></div><div style="display:flex;gap:10px"><div class="icon" onclick="toggleChat()">CHAT</div><div class="icon" style="background:#1a7a3a" onclick="openSettings()">A</div></div></div>
        <div id="chatBox"><b>Live Chat - V6 Kept</b><div id="chatMsgs"><div>Welcome to JSTV Live Chat!</div></div><div style="display:flex;gap:4px;margin-top:6px"><input id="chatInput" placeholder="Type message..." style="width:70%;padding:8px"><button onclick="sendChat()" style="width:28%;padding:8px;background:gold;border:0;border-radius:10px;font-weight:bold">SEND</button></div></div>
        <div id="vtuberBox"><h3>VTuber - V8</h3><p style="font-size:40px">🧑‍🎤</p><p id="avatarPreview" style="font-size:50px">🧑‍🎤</p><button class="btn" onclick="document.getElementById('vtuberBox').style.display='none'">Use This Avatar</button></div>
        <div class="source"><button id="sScreen" onclick="setSource('screen')">Screen</button><button id="sCamera" class="on" onclick="setSource('camera')">Camera</button><button id="sVtuber" onclick="setSource('vtuber')">VTuber</button></div>
        <div class="center"><div class="icon" onclick="openStudio()">STUDIO</div><button class="ready" id="mainBtn" onclick="mainAction()">Ready</button><div class="icon" onclick="openChannels()">TV</div></div>
        <div class="tabs"><button id="tConnect" onclick="setMode('connect')">CONNECT</button><button id="tLive" class="on" onclick="setMode('live')">LIVE</button><button id="tVideo" onclick="setMode('video')">VIDEO</button><button id="tPhoto" onclick="setMode('photo')">PHOTO</button></div></div>
        <div id="quickPanel" class="overlay"><h2>Quick Settings</h2><div class="row">Use live status <span style="color:yellow">ON</span></div><div class="row">Save video <span>OFF</span></div><button class="btn" onclick="document.getElementById('quickPanel').style.display='none'">Close</button></div>
        <div id="settingsPage" class="overlay2"><h2 style="text-align:center">Settings <span style="float:right" onclick="document.getElementById('settingsPage').style.display='none'">X</span></h2><div class="card" style="text-align:center"><b>JSTV FREE - All Features Unlocked</b><div style="background:gold;color:#000;padding:12px;border-radius:20px;margin-top:10px;font-weight:bold">JSTV FREE VERSION</div></div><div class="row">Stream destinations <span>></span></div><div class="row">Remove Watermark <span>ON</span></div><div class="row">App version <span>8.0.0</span></div><button class="btn" onclick="document.getElementById('settingsPage').style.display='none'">Close</button></div>
        <div id="studioPage" class="overlay"><h2>My Studio</h2><div style="display:flex;gap:12px"><div style="width:130px;height:130px;background:#222;border-radius:14px;display:flex;align-items:center;justify-content:center;text-align:center;font-size:11px">Jehovah Shammah TV</div><div style="width:130px;height:130px;background:#222;border-radius:14px;display:flex;align-items:center;justify-content:center">Text Here</div></div><button class="btn" onclick="document.getElementById('studioPage').style.display='none'">Close Studio</button></div>
        <div id="channelsPage" class="overlay2"><h2>My channels</h2><div class="card" style="display:flex;justify-content:space-between"><div><b>Mtume Kevin Liyayi</b><br><small>Facebook Page</small></div><button onclick="toggleCh(this)" style="width:52px;height:28px;border-radius:20px;border:0;background:#00ff88;font-weight:bold">ON</button></div><div class="card" style="display:flex;justify-content:space-between"><div><b>MTUME KEVIN LIYAYI</b><br><small>YouTube</small></div><button onclick="toggleCh(this)" style="width:52px;height:28px;border-radius:20px;border:0;background:#00ff88;font-weight:bold">ON</button></div><div style="background:#1a2a1a;border:1px solid #00ff88;border-radius:12px;padding:12px;text-align:center"><b style="color:#00ff88">JSTV Multistream FREE - Max 6</b></div><label>Facebook Key</label><input placeholder="Paste Facebook Stream Key"><label>YouTube Key</label><input placeholder="Paste YouTube Stream Key"><button class="big" onclick="goLiveAll()">GO LIVE TO ALL - FREE</button><button class="btn btn-dark" onclick="document.getElementById('channelsPage').style.display='none'">Close</button></div>
        <div id="connectPage" class="overlay"><h2>CONNECT - V8</h2><div class="card" style="text-align:center"><p style="font-size:60px">📷</p><b>Scan QR to Connect PC Studio</b><div style="background:#fff;color:#000;padding:20px;border-radius:12px;margin:12px 0;font-weight:bold">JSTV-CONNECT-2026</div></div><button class="btn" onclick="document.getElementById('connectPage').style.display='none'">Close</button></div>
        <script>
        function show(id){document.querySelectorAll('.page').forEach(p=>p.classList.remove('show'));document.getElementById(id).classList.add('show');}
        function saveName(){let n=document.getElementById('userName').value; if(n) localStorage.setItem('jstv_name',n);}
        async function askPerm(){await startCam(); show('p3');}
        let facing='user', stream=null;
        async function startCam(){try{if(stream)stream.getTracks().forEach(t=>t.stop()); stream=await navigator.mediaDevices.getUserMedia({video:{facingMode:facing},audio:true}); let v=document.getElementById('cam'); v.srcObject=stream; v.play(); document.getElementById('tapCam').style.display='none';}catch(e){alert('Camera blocked: '+e.message+' - Tap ALLOW and TAP TO START CAMERA');}}
        function flip(){facing=facing==='user'?'environment':'user'; startCam();}
        function setSource(s){document.querySelectorAll('.source button').forEach(b=>b.classList.remove('on')); if(s==='camera')document.getElementById('sCamera').classList.add('on'); if(s==='screen'){document.getElementById('sScreen').classList.add('on'); alert('Screen Share - V8 FREE');} if(s==='vtuber'){document.getElementById('sVtuber').classList.add('on'); document.getElementById('vtuberBox').style.display='block';}}
        let mode='live', isLive=false;
        function setMode(m){mode=m; document.querySelectorAll('.tabs button').forEach(b=>b.classList.remove('on')); let btn=document.getElementById('mainBtn'); if(m==='live'){document.getElementById('tLive').classList.add('on'); btn.innerText=isLive?'STOP LIVE':'Ready';} if(m==='video'){document.getElementById('tVideo').classList.add('on'); btn.innerHTML='REC';} if(m==='photo'){document.getElementById('tPhoto').classList.add('on'); btn.innerHTML='PHOTO';} if(m==='connect'){document.getElementById('tConnect').classList.add('on'); document.getElementById('connectPage').style.display='block';}}
        function mainAction(){if(mode==='live'){isLive=!isLive; document.getElementById('liveBadge').style.display=isLive?'block':'none'; document.getElementById('mainBtn').innerText=isLive?'STOP LIVE':'Ready';} if(mode==='video')alert('VIDEO Recording Started'); if(mode==='photo')alert('PHOTO Taken');}
        function goLiveAll(){isLive=true; document.getElementById('liveBadge').style.display='block'; document.getElementById('channelsPage').style.display='none'; alert('JSTV MULTISTREAM STARTED - FREE!');}
        function openQuick(){document.getElementById('quickPanel').style.display='block';}
        function openSettings(){document.getElementById('settingsPage').style.display='block';}
        function openStudio(){document.getElementById('studioPage').style.display='block';}
        function openChannels(){document.getElementById('channelsPage').style.display='block';}
        function toggleCh(btn){let on=btn.innerText==='ON'; btn.innerText=on?'OFF':'ON'; btn.style.background=on?'#555':'#00ff88';}
        function toggleChat(){let c=document.getElementById('chatBox'); c.style.display=c.style.display==='block'?'none':'block';}
        function sendChat(){let inp=document.getElementById('chatInput'); if(!inp.value.trim()) return; let name=localStorage.getItem('jstv_name')||'Guest'; let d=document.createElement('div'); d.innerHTML='<b>'+name+':</b> '+inp.value; document.getElementById('chatMsgs').appendChild(d); inp.value='';}
        </script></body></html>
        """.trimIndent()
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }
    @Deprecated("Deprecated in Java") override fun onBackPressed() { if (webView.canGoBack()) webView.goBack() else super.onBackPressed() }
}
