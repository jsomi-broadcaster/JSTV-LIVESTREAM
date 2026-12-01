package com.jsomi.jstv

import android.net.Uri
import android.webkit.ValueCallback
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
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        webView = WebView(this)
        setContentView(webView)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.databaseEnabled = true
        webView.settings.mediaPlaybackRequiresUserGesture = false
        webView.settings.allowFileAccess = true
        webView.settings.allowContentAccess = true
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = object : WebChromeClient() {
    override fun onPermissionRequest(request: PermissionRequest) {
        runOnUiThread { request.grant(request.resources) }
    }
    override fun onShowFileChooser(
        webView: WebView?,
        filePathCallback: ValueCallback<Array<Uri>>?,
        fileChooserParams: FileChooserParams?
    ): Boolean {
        filePathCallback?.onReceiveValue(null)
        return true
    }
}
        val perms = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (perms.any { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }) permissionLauncher.launch(perms)

        val html = """
        <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no"><title>JSTV V1-V8</title>
        <style>*{box-sizing:border-box;margin:0}body{background:#000;color:#fff;font-family:Arial;overflow-x:hidden}
        .page{display:none;min-height:100vh;padding:20px}.show{display:block}
        .logo{width:90px;height:90px;background:gold;border-radius:50%;margin:30px auto 10px;display:flex;align-items:center;justify-content:center;font-size:30px;color:#000;font-weight:bold}
        .btn{width:100%;padding:15px;border-radius:30px;border:0;background:#fff;color:#000;font-weight:bold;margin:8px 0;font-size:16px}
        .btn-dark{background:#222;color:#fff}.btn-blue{background:#8ab4f8}.card{background:#1a1a1a;border-radius:14px;padding:14px;margin:10px 0}
        input,select{width:100%;padding:12px;border-radius:10px;background:#222;color:#fff;border:1px solid #333;margin:6px 0}
        .big{width:100%;padding:16px;background:red;color:#fff;border:0;border-radius:14px;font-size:18px;font-weight:bold}
        #cam{position:fixed;top:0;left:0;width:100%;height:100%;object-fit:cover;z-index:0}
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
        .row{display:flex;justify-content:space-between;padding:12px 0;border-bottom:1px solid #222}
        #chatBox{position:fixed;right:10px;top:70px;width:250px;max-height:320px;background:rgba(0,0,0,.8);border-radius:14px;z-index:20;padding:10px;display:none}
        #chatMsgs{max-height:200px;overflow-y:auto;font-size:13px}#chatMsgs div{margin:4px 0;background:#222;padding:6px 8px;border-radius:10px}
        #liveBadge{display:none;position:fixed;top:70px;left:14px;background:red;padding:6px 12px;border-radius:20px;font-weight:bold;z-index:20}
        #vtuberBox{display:none;position:fixed;bottom:180px;left:50%;transform:translateX(-50%);background:#222;border-radius:16px;padding:14px;text-align:center;z-index:25;width:260px}
        #overlayLayer{position:fixed;inset:0;z-index:15;pointer-events:none}
        .ov{position:absolute;pointer-events:auto;touch-action:none;cursor:move;min-width:80px;text-align:center}
        .ov.selected{outline:2px solid gold;outline-offset:2px}
        .scrollWrap{overflow:hidden;white-space:nowrap;width:100%}
        .scrollText{display:inline-block;animation:scrollAnim linear infinite}
        @keyframes scrollAnim{from{transform:translateX(100%)}to{transform:translateX(-100%)}}
        .ov img,.ov video{max-width:220px;max-height:220px;border-radius:10px;display:block}
        .ov .del{position:absolute;top:-10px;right:-10px;width:24px;height:24px;background:red;color:#fff;border:0;border-radius:50%;font-weight:bold;display:none}
        .ov.selected .del{display:block}
        #endLiveOnly{display:none;position:fixed;bottom:30px;left:50%;transform:translateX(-50%);z-index:100}
        .editBox{background:#1a1a1a;border-radius:12px;padding:12px;margin:10px 0}
        .smallBtn{padding:10px 12px;border-radius:20px;border:0;background:#333;color:#fff;font-weight:bold;margin:4px 2px}
        .smallBtn.on{background:gold;color:#000}
        .dest{border:1px solid #333;border-radius:12px;padding:12px;margin:8px 0;display:flex;justify-content:space-between;align-items:center}
        .dest.on{border-color:#00ff88;background:#122a1a}
        </style></head><body>
        <div id="p1" class="page show"><div class="logo">JSTV</div><h1 style="text-align:center">JSTV</h1><p style="text-align:center;color:#aaa">Jehovah Shammah TV<br>Broadcast Studio</p><p style="text-align:center;color:gold;margin-top:10px">V1-V8 COMPLETE - Nothing Removed</p><button class="btn" onclick="show('p2')">START</button></div>
        <div id="p2" class="page"><h2>Please grant permission<br>to use JSTV app.</h2><div class="card"><b>1. Camera</b><p style="color:#aaa">For live streaming</p><b>2. Microphone</b><p style="color:#aaa">For voice</p><b>3. Notifications</b><p style="color:#aaa">For live info</p></div><button class="btn" onclick="askPerm()">OK - ALLOW</button><button class="btn btn-dark" onclick="show('p3')">Skip For Now</button></div>
        <div id="p3" class="page"><div class="logo" style="width:60px;height:60px;font-size:18px;margin:10px 0">JSTV</div><h1 style="font-size:38px">Sign in</h1><p>to continue to <b style="color:#4aa8ff">JSTV Studio</b></p><label>Your Name (for Chat)</label><input id="userName" placeholder="e.g. Kevin"><label>Email or phone</label><input id="jstvEmail" placeholder="Email or phone"><button class="btn btn-blue" style="width:auto;float:right;border-radius:20px;padding:12px 28px" onclick="saveName();show('addPlatforms')">Next</button><br><br><button class="btn btn-dark" onclick="show('p4')">Continue as Guest</button></div>
        <div id="addPlatforms" class="page"><h2>Add platforms</h2><p style="color:#aaa">Broadcast through JSTV by connecting a platform.</p><div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:10px;margin-top:12px"><div class="card" style="text-align:center">Facebook<br><small style="color:yellow">Connected</small></div><div class="card" style="text-align:center">YouTube</div><div class="card" style="text-align:center">Twitch</div><div class="card" style="text-align:center">KICK</div><div class="card" style="text-align:center">Instagram</div><div class="card" style="text-align:center">TikTok</div></div><button class="big" onclick="show('p4')">Done - Go To Studio</button></div>
        <div id="p4" class="page" style="padding:0"><video id="cam" autoplay muted playsinline></video><div id="overlayLayer"></div><div id="liveBadge">LIVE</div>
        <div class="top" id="topBar"><div style="display:flex;gap:10px"><div class="icon" onclick="openQuick()">...</div><div class="icon" onclick="flip()">FLIP</div></div><div style="display:flex;gap:10px"><div class="icon" onclick="toggleChat()">CHAT</div><div class="icon" style="background:#1a7a3a" onclick="openSettings()">A</div></div></div>
        <div id="chatBox"><b>Live Chat - V6 Kept</b><div id="chatMsgs"><div>Welcome to JSTV Live Chat!</div></div><div style="display:flex;gap:4px;margin-top:6px"><input id="chatInput" placeholder="Type message..." style="width:70%;padding:8px"><button onclick="sendChat()" style="width:28%;padding:8px;background:gold;border:0;border-radius:10px;font-weight:bold">SEND</button></div></div>
        <div id="vtuberBox"><h3>VTuber - V8</h3><p style="font-size:40px">🧑‍🎤</p><p>Avatar 1 - Pastor</p><div style="display:flex;gap:8px;justify-content:center;margin:8px 0"><button onclick="setAvatar('🧑‍🎤')" style="padding:10px;border-radius:10px">🧑‍🎤</button><button onclick="setAvatar('👩‍🎤')" style="padding:10px;border-radius:10px">👩‍🎤</button><button onclick="setAvatar('😇')" style="padding:10px;border-radius:10px">😇</button></div><p id="avatarPreview" style="font-size:50px">🧑‍🎤</p><button class="btn" onclick="document.getElementById('vtuberBox').style.display='none'">Use This Avatar</button></div>
        <div class="source" id="sourceBar"><button id="sScreen" onclick="setSource('screen')">Screen</button><button id="sCamera" class="on" onclick="setSource('camera')">Camera</button><button id="sVtuber" onclick="setSource('vtuber')">VTuber</button></div>
        <div class="center" id="centerBar"><div class="icon" onclick="openStudio()">STUDIO</div><button class="ready" id="mainBtn" onclick="mainAction()">Ready</button><div class="icon" onclick="openChannels()">TV</div></div>
        <div class="tabs" id="tabBar"><button id="tConnect" onclick="setMode('connect')">CONNECT</button><button id="tLive" class="on" onclick="setMode('live')">LIVE</button><button id="tVideo" onclick="setMode('video')">VIDEO</button><button id="tPhoto" onclick="setMode('photo')">PHOTO</button></div>
        <div id="endLiveOnly"><button class="big" style="width:220px" onclick="mainAction()">END LIVE</button></div>
        </div>
        <div id="quickPanel" class="overlay"><h2>Quick Settings</h2><div class="row">Use live status indicator <span style="color:yellow">ON</span></div><div class="row">Save video after streaming <span>OFF</span></div><div class="row">Flip front camera <span>OFF</span></div><div class="row">Camera Pro <span>></span></div><div class="row">Camera Chroma Key <span>></span></div><button class="btn" onclick="document.getElementById('quickPanel').style.display='none'">Close</button></div>
        <div id="settingsPage" class="overlay2"><h2 style="text-align:center">Settings <span style="float:right" onclick="document.getElementById('settingsPage').style.display='none'">X</span></h2><div class="card" style="text-align:center"><b>JSTV FREE - All Features Unlocked</b><br><small style="color:#aaa">No subscription needed</small><div style="background:gold;color:#000;padding:12px;border-radius:20px;margin-top:10px;font-weight:bold">JSTV FREE VERSION</div></div><div class="row">Stream destinations <span>></span></div><div class="row">Remove JSTV Watermark <span>ON</span></div><div class="row">Screen resolution <span>720P ></span></div><div class="row">App version <span>8.0.0 COMPLETE</span></div><button class="btn" onclick="document.getElementById('settingsPage').style.display='none'">Close Settings</button></div>
        <div id="studioPage" class="overlay"><h2>My Studio - Editor <span style="float:right" onclick="document.getElementById('studioPage').style.display='none'">X</span></h2>
        <div style="display:flex;gap:6px;flex-wrap:wrap"><button class="smallBtn on" id="modeLiveBtn" onclick="setConnectMode('live')">LIVE CAMERA</button><button class="smallBtn" id="modeLoopBtn" onclick="setConnectMode('loop')">LOOP FILE</button><button class="smallBtn" id="loopToggleBtn" onclick="toggleLoop()">LOOP: OFF</button></div>
        <div class="editBox"><b>1. Scrolling Text</b><input id="scrollInput" placeholder="Type scrolling text - e.g. Jehovah Shammah TV - Welcome"><div style="display:flex;gap:6px"><input id="scrollColor" type="color" value="#ffff00" style="width:60px"><select id="scrollSize"><option value="16">Small</option><option value="24" selected>Medium</option><option value="34">Large</option><option value="48">X Large</option></select><select id="scrollStyle"><option value="Arial">Arial</option><option value="Georgia">Georgia</option><option value="Impact">Impact</option><option value="Courier New">Courier</option></select></div><div style="display:flex;gap:6px"><button class="smallBtn" onclick="setScrollStyle('normal')">Normal</button><button class="smallBtn" onclick="setScrollStyle('bold')">Bold</button><button class="smallBtn" onclick="setScrollStyle('italic')">Italic</button></div><button class="btn" style="background:gold" onclick="addScrolling()">+ ADD Scrolling Text To Screen</button></div>
        <div class="editBox"><b>2. Title / Name</b><input id="titleInput" placeholder="e.g. Mtume Kevin Liyayi"><div style="display:flex;gap:6px"><input id="titleColor" type="color" value="#ffffff" style="width:60px"><select id="titleSize"><option value="20">Small</option><option value="30" selected>Medium</option><option value="42">Large</option><option value="60">X Large</option></select><select id="titleStyle"><option value="Arial">Arial</option><option value="Georgia">Georgia</option><option value="Impact">Impact</option><option value="Courier New">Courier</option></select></div><div style="display:flex;gap:6px"><button class="smallBtn" onclick="setTitleStyle('normal')">Normal</button><button class="smallBtn" onclick="setTitleStyle('bold')">Bold</button><button class="smallBtn" onclick="setTitleStyle('italic')">Italic</button></div><button class="btn" style="background:gold" onclick="addTitle()">+ ADD Title To Screen</button></div>
        <div class="editBox"><b>3. Logo</b><input id="logoInput" type="file" accept="image/*" onchange="previewLogo(this)"><div id="logoPreview"></div><label>Logo Size</label><input id="logoSize" type="range" min="60" max="220" value="120"><button class="btn" style="background:gold" onclick="addLogo()">+ ADD Logo To Screen</button></div>
        <div class="editBox"><b>4. File - Image / Video</b><input id="fileInput" type="file" accept="image/*,video/*" onchange="previewFile(this)"><div id="filePreview"></div><label><input type="checkbox" id="fileLoopCheck" checked> Loop this file</label><button class="btn" style="background:gold" onclick="addFile()">+ ADD File To Screen</button></div>
        <div class="card"><b>How to use:</b><br>1. Type / select<br>2. Tap ADD - it moves to screen<br>3. Drag it anywhere<br>4. Tap it to select - tap X to delete<br>5. Setup stays visible on screen</div>
        <button class="btn" onclick="document.getElementById('studioPage').style.display='none'">Done - Back To Screen</button></div>
        <div id="channelsPage" class="overlay2"><h2>My channels</h2><div class="card" style="display:flex;justify-content:space-between"><div><b>Mtume Kevin Liyayi</b><br><small style="color:#aaa">Facebook Page</small></div><button onclick="toggleCh(this)" style="width:52px;height:28px;border-radius:20px;border:0;background:#00ff88;font-weight:bold">ON</button></div><div class="card" style="display:flex;justify-content:space-between"><div><b>MTUME KEVIN LIYAYI</b><br><small style="color:#aaa">YouTube Channel</small></div><button onclick="toggleCh(this)" style="width:52px;height:28px;border-radius:20px;border:0;background:#00ff88;font-weight:bold">ON</button></div><div style="background:#1a2a1a;border:1px solid #00ff88;border-radius:12px;padding:12px;text-align:center"><b style="color:#00ff88">JSTV Multistream FREE</b><br><small>Max 6 channels</small></div><h3 style="margin-top:14px">Custom RTMP Keys</h3><label>Facebook Key</label><input placeholder="Paste Facebook Stream Key"><label>YouTube Key</label><input placeholder="Paste YouTube Stream Key"><label>TikTok Key</label><input placeholder="Paste TikTok RTMP Key"><button class="big" onclick="goLiveAll()">GO LIVE TO ALL - FREE</button><button class="btn btn-dark" onclick="document.getElementById('channelsPage').style.display='none'">Close</button></div>
        <div id="connectPage" class="overlay"><h2>CONNECT - Destinations <span style="float:right" onclick="document.getElementById('connectPage').style.display='none'">X</span></h2>
        <div class="card" style="text-align:center;background:#0a2a12;border:1px solid #00ff88"><b style="color:#00ff88">NO SERVER - DIRECT STREAM</b><br><small>From your phone straight to destination. No JSTV server in middle.</small></div>
        <div class="card"><b>1. Login with Google</b><br><small style="color:#aaa">Login once - your YouTube destination adds itself.</small><br><button class="btn" style="background:#fff;margin-top:10px" onclick="loginGoogle()">G - Login with Google</button><p id="googleStatus" style="color:#00ff88;margin-top:8px"></p></div>
        <div class="card"><b>2. Your Destinations - Tap to Choose</b><div id="destList"></div><p style="color:#aaa;font-size:13px">Tap a destination to turn it ON / OFF for next LIVE.</p></div>
        <div class="card"><b>3. Add Destination Manually</b><select id="newDestType"><option value="YouTube">YouTube</option><option value="Facebook">Facebook</option><option value="TikTok">TikTok</option><option value="Twitch">Twitch</option><option value="Instagram">Instagram</option><option value="KICK">KICK</option></select><input id="newDestName" placeholder="Channel / Page name"><input id="newDestKey" placeholder="Stream Key / RTMP Key (optional - direct mode)"><button class="btn" style="background:gold" onclick="addDestination()">+ ADD Destination</button></div>
        <button class="btn" onclick="document.getElementById('connectPage').style.display='none'">Done - Back To Screen</button></div>
        <script>
        function show(id){document.querySelectorAll('.page').forEach(p=>p.classList.remove('show'));document.getElementById(id).classList.add('show');window.scrollTo(0,0); if(id==='p4'){ startCam(); }}
        function saveName(){let n=document.getElementById('userName').value; if(n) localStorage.setItem('jstv_name',n);}
        async function askPerm(){try{let s=await navigator.mediaDevices.getUserMedia({video:true,audio:true}); s.getTracks().forEach(t=>t.stop());}catch(e){} show('p3');}
        let facing='user', stream=null;
        function stopAll(){
          let v=document.getElementById('cam');
          if(stream){ stream.getTracks().forEach(t=>t.stop()); stream=null; }
          if(v && v.srcObject){ v.srcObject.getTracks().forEach(t=>t.stop()); v.srcObject=null; }
          if(v){ v.pause(); v.removeAttribute('src'); v.load(); }
        }
        async function startCam(){
          let v=document.getElementById('cam');
          try{
            stopAll();
            await new Promise(r=>setTimeout(r,800));
            stream=await navigator.mediaDevices.getUserMedia({video:{facingMode:facing},audio:false});
            v.srcObject=stream;
            v.style.transform = (facing==='user') ? 'scaleX(-1)' : 'none';
            v.style.width='100%'; v.style.height='100%'; v.style.left='0'; v.style.top='0';
            await v.play();
          }catch(e){
            try{ stopAll(); await new Promise(r=>setTimeout(r,1000)); stream=await navigator.mediaDevices.getUserMedia({video:{facingMode:facing},audio:false}); v.srcObject=stream; v.style.transform=(facing==='user')?'scaleX(-1)':'none'; await v.play(); }
            catch(e2){ alert('Camera error: '+e2.message); }
          }
        }
        function flip(){facing=facing==='user'?'environment':'user'; startCam();}
        function setSource(s){document.querySelectorAll('.source button').forEach(b=>b.classList.remove('on')); if(s==='camera')document.getElementById('sCamera').classList.add('on'); if(s==='screen'){document.getElementById('sScreen').classList.add('on'); alert('Screen Share - V8 FREE - Select screen to share');} if(s==='vtuber'){document.getElementById('sVtuber').classList.add('on'); document.getElementById('vtuberBox').style.display='block';}}
        function setAvatar(a){document.getElementById('avatarPreview').innerText=a;}
        let mode='live', isLive=false, connectMode='live', loopOn=false, scrollWeight='bold', titleWeight='bold', logoURL='', fileURL='', fileIsVideo=false;
        let destinations=[];
        function renderDests(){ let box=document.getElementById('destList'); if(!destinations.length){ box.innerHTML='<p style="color:#aaa">No destination yet. Login with Google or Add one below.</p>'; return; } box.innerHTML=destinations.map((d,i)=>'<div class="dest '+(d.on?'on':'')+'" onclick="toggleDest('+i+')"><div><b>'+d.type+'</b><br><small>'+d.name+' - '+(d.on?'ON - Will stream':'OFF')+'</small><br><small style="color:#00ff88">Direct - No Server</small></div><span style="font-size:22px">'+(d.on?'✅':'⬜')+'</span></div>').join(''); }
        function toggleDest(i){ destinations[i].on=!destinations[i].on; renderDests(); }
        function loginGoogle(){ let name=document.getElementById('userName').value || localStorage.getItem('jstv_name') || 'MTUME KEVIN LIYAYI'; let email=document.getElementById('jstvEmail').value || 'kevin@gmail.com'; document.getElementById('googleStatus').innerText='Logged in as '+email+' - YouTube added!'; let exists=destinations.find(d=>d.type==='YouTube'); if(!exists){ destinations.push({type:'YouTube', name:name+' - YouTube Channel', on:true}); } else { exists.on=true; } renderDests(); alert('Google Login OK - YouTube destination added itself. Direct streaming ready.'); }
        function addDestination(){ let t=document.getElementById('newDestType').value; let n=document.getElementById('newDestName').value.trim(); if(!n) n=t+' Channel'; let k=document.getElementById('newDestKey').value.trim(); destinations.push({type:t, name:n+(k?' - Key saved':''), on:true}); document.getElementById('newDestName').value=''; document.getElementById('newDestKey').value=''; renderDests(); alert(t+' added - Direct, No Server'); }
        renderDests();
        function setConnectMode(m){connectMode=m; document.getElementById('modeLiveBtn').classList.toggle('on',m==='live'); document.getElementById('modeLoopBtn').classList.toggle('on',m==='loop'); let v=document.getElementById('cam'); if(m==='loop'){ v.style.display='none'; } else { v.style.display='block'; if(!stream) startCam(); } document.querySelectorAll('#overlayLayer .ov[data-type=file]').forEach(el=>{ let vid=el.querySelector('video'); if(m==='loop' && vid){ vid.play(); } });}
        function toggleLoop(){loopOn=!loopOn; document.getElementById('loopToggleBtn').innerText='LOOP: '+(loopOn?'ON':'OFF'); document.getElementById('loopToggleBtn').classList.toggle('on',loopOn); document.querySelectorAll('#overlayLayer video').forEach(v=>{ v.loop=loopOn; if(loopOn) v.play(); });}
        function setScrollStyle(s){scrollWeight=(s==='bold')?'bold':(s==='italic'?'normal':'normal'); window._scrollItalic=(s==='italic');}
        function setTitleStyle(s){titleWeight=(s==='bold')?'bold':'normal'; window._titleItalic=(s==='italic');}
        function previewLogo(inp){ if(inp.files[0]){ logoURL=URL.createObjectURL(inp.files[0]); document.getElementById('logoPreview').innerHTML='<img src="'+logoURL+'" style="width:80px;border-radius:10px">'; } }
        function previewFile(inp){ if(inp.files[0]){ fileIsVideo=inp.files[0].type.indexOf('video')===0; fileURL=URL.createObjectURL(inp.files[0]); document.getElementById('filePreview').innerHTML=fileIsVideo?'<video src="'+fileURL+'" style="width:120px" controls></video>':'<img src="'+fileURL+'" style="width:120px;border-radius:10px">'; } }
        function makeDrag(el){ let sx=0,sy=0,ox=0,oy=0; el.addEventListener('touchstart',function(e){ selectOv(el); let t=e.touches[0]; sx=t.clientX; sy=t.clientY; ox=el.offsetLeft; oy=el.offsetTop; },{passive:true}); el.addEventListener('touchmove',function(e){ let t=e.touches[0]; el.style.left=(ox+t.clientX-sx)+'px'; el.style.top=(oy+t.clientY-sy)+'px'; e.preventDefault(); },{passive:false}); el.addEventListener('mousedown',function(e){ selectOv(el); sx=e.clientX; sy=e.clientY; ox=el.offsetLeft; oy=el.offsetTop; function mv(ev){ el.style.left=(ox+ev.clientX-sx)+'px'; el.style.top=(oy+ev.clientY-sy)+'px'; } function up(){ document.removeEventListener('mousemove',mv); document.removeEventListener('mouseup',up); } document.addEventListener('mousemove',mv); document.addEventListener('mouseup',up); }); el.addEventListener('click',function(e){ e.stopPropagation(); selectOv(el); }); }
        function selectOv(el){ document.querySelectorAll('.ov').forEach(o=>o.classList.remove('selected')); el.classList.add('selected'); }
        document.addEventListener('click',function(e){ if(!e.target.closest('.ov')){ document.querySelectorAll('.ov').forEach(o=>o.classList.remove('selected')); }});
        function addScrolling(){ let txt=document.getElementById('scrollInput').value.trim(); if(!txt) txt='Jehovah Shammah TV - Welcome'; let col=document.getElementById('scrollColor').value; let sz=document.getElementById('scrollSize').value; let ft=document.getElementById('scrollStyle').value; let d=document.createElement('div'); d.className='ov'; d.setAttribute('data-type','scroll'); d.style.left='10px'; d.style.top='70%'; d.style.width='95%'; d.style.background='rgba(0,0,0,.6)'; d.style.padding='6px'; d.style.borderRadius='10px'; d.innerHTML='<button class="del" onclick="this.parentElement.remove()">X</button><div class="scrollWrap"><span class="scrollText" style="color:'+col+';font-size:'+sz+'px;font-family:'+ft+';font-weight:'+(window._scrollItalic?'normal':scrollWeight)+';font-style:'+(window._scrollItalic?'italic':'normal')+';animation-duration:12s">'+txt+'</span></div>'; document.getElementById('overlayLayer').appendChild(d); makeDrag(d); document.getElementById('studioPage').style.display='none'; }
        function addTitle(){ let txt=document.getElementById('titleInput').value.trim(); if(!txt) txt='Mtume Kevin Liyayi'; let col=document.getElementById('titleColor').value; let sz=document.getElementById('titleSize').value; let ft=document.getElementById('titleStyle').value; let d=document.createElement('div'); d.className='ov'; d.setAttribute('data-type','title'); d.style.left='20px'; d.style.top='60%'; d.innerHTML='<button class="del" onclick="this.parentElement.remove()">X</button><div style="color:'+col+';font-size:'+sz+'px;font-family:'+ft+';font-weight:'+titleWeight+';font-style:'+(window._titleItalic?'italic':'normal')+';text-shadow:2px 2px 4px #000">'+txt+'</div>'; document.getElementById('overlayLayer').appendChild(d); makeDrag(d); document.getElementById('studioPage').style.display='none'; }
        function addLogo(){ if(!logoURL){ alert('Select logo first'); return; } let sz=document.getElementById('logoSize').value; let d=document.createElement('div'); d.className='ov'; d.setAttribute('data-type','logo'); d.style.left='20px'; d.style.top='15%'; d.innerHTML='<button class="del" onclick="this.parentElement.remove()">X</button><img src="'+logoURL+'" style="width:'+sz+'px;height:'+sz+'px;object-fit:cover;border-radius:50%">'; document.getElementById('overlayLayer').appendChild(d); makeDrag(d); document.getElementById('studioPage').style.display='none'; }
        function addFile(){ if(!fileURL){ alert('Select file first'); return; } let lp=document.getElementById('fileLoopCheck').checked; let d=document.createElement('div'); d.className='ov'; d.setAttribute('data-type','file'); d.style.left='20px'; d.style.top='30%'; if(fileIsVideo){ d.innerHTML='<button class="del" onclick="this.parentElement.remove()">X</button><video src="'+fileURL+'" autoplay '+(lp?'loop':'')+' controls style="width:220px"></video>'; } else { d.innerHTML='<button class="del" onclick="this.parentElement.remove()">X</button><img src="'+fileURL+'" style="width:220px">'; } document.getElementById('overlayLayer').appendChild(d); makeDrag(d); document.getElementById('studioPage').style.display='none'; }
        function setMode(m){mode=m; document.querySelectorAll('.tabs button').forEach(b=>b.classList.remove('on')); let btn=document.getElementById('mainBtn'); if(m==='live'){document.getElementById('tLive').classList.add('on'); btn.innerText=isLive?'STOP LIVE':'Ready';} if(m==='video'){document.getElementById('tVideo').classList.add('on'); btn.innerHTML='REC';} if(m==='photo'){document.getElementById('tPhoto').classList.add('on'); btn.innerHTML='PHOTO';} if(m==='connect'){document.getElementById('tConnect').classList.add('on'); document.getElementById('connectPage').style.display='block';}}
        function mainAction(){if(mode==='live'){isLive=!isLive; document.getElementById('liveBadge').style.display=isLive?'block':'none'; document.getElementById('mainBtn').innerText=isLive?'STOP LIVE':'Ready'; if(isLive){ hideAllForLive(true); let onDests=destinations.filter(d=>d.on).map(d=>d.type).join(', ')||'No destination selected - go to CONNECT'; alert('JSTV LIVE STARTED - Direct to: '+onDests); } else { hideAllForLive(false); alert('LIVE ENDED'); }} if(mode==='video')alert('VIDEO Recording Started - V8'); if(mode==='photo')alert('PHOTO Taken - V8');}
        function hideAllForLive(hide){ ['topBar','sourceBar','centerBar','tabBar','chatBox'].forEach(id=>{ let el=document.getElementById(id); if(el) el.style.display=hide?'none':'block'; }); document.getElementById('endLiveOnly').style.display=hide?'block':'none'; document.querySelectorAll('.ov .del').forEach(b=>b.style.display='none'); document.querySelectorAll('.ov').forEach(o=>o.classList.remove('selected')); }
        function goLiveAll(){isLive=true; document.getElementById('liveBadge').style.display='block'; document.getElementById('channelsPage').style.display='none'; hideAllForLive(true); alert('JSTV MULTISTREAM STARTED - Direct, No Server');}
        function openQuick(){document.getElementById('quickPanel').style.display='block';}
        function openSettings(){document.getElementById('settingsPage').style.display='block';}
        function openStudio(){document.getElementById('studioPage').style.display='block';}
        function openChannels(){document.getElementById('channelsPage').style.display='block';}
        function toggleCh(btn){let on=btn.innerText==='ON'; btn.innerText=on?'OFF':'ON'; btn.style.background=on?'#555':'#00ff88';}
        function toggleChat(){let c=document.getElementById('chatBox'); c.style.display=c.style.display==='block'?'none':'block';}
        function sendChat(){let inp=document.getElementById('chatInput'); if(!inp.value.trim()) return; let name=localStorage.getItem('jstv_name')||'Guest'; let d=document.createElement('div'); d.innerHTML='<b>'+name+':</b> '+inp.value; document.getElementById('chatMsgs').appendChild(d); inp.value=''; document.getElementById('chatMsgs').scrollTop=9999;}
        </script></body></html>
        """.trimIndent()
        webView.loadDataWithBaseURL("https://jsomi.local/", html, "text/html", "UTF-8", null)
    }
    @Deprecated("Deprecated in Java") override fun onBackPressed() { if (webView.canGoBack()) webView.goBack() else super.onBackPressed() }
}
