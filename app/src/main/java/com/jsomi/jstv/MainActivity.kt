package com.jsomi.jstv
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.pedro.rtmp.utils.ConnectCheckerRtmp
import com.pedro.rtplibrary.rtmp.RtmpCamera2
import com.pedro.rtplibrary.view.OpenGlView

class MainActivity : ComponentActivity(), ConnectCheckerRtmp {

    private var rtmpCamera2: RtmpCamera2? = null
    private var openGlView: OpenGlView? = null
    private var isStreaming = mutableStateOf(false)
    private var statusText = mutableStateOf("Ready")
    private var rtmpUrl = mutableStateOf("rtmp://live.twitch.tv/app/STREAM_KEY")
    private var selectedPlatform = mutableStateOf("P1")
    private var chatMessages = mutableStateListOf("Welcome to JSTV Live!")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JSTVScreen()
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun JSTVScreen() {
        var showAddPlatform by remember { mutableStateOf(false) }
        var showStudio by remember { mutableStateOf(false) }
        var showChat by remember { mutableStateOf(true) }
        var showVTuber by remember { mutableStateOf(false) }
        var showChannels by remember { mutableStateOf(false) }

        MaterialTheme {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0B0B0F))
                    .padding(12.dp)
            ) {
                // Top bar
                Text("JSTV - LIVESTREAM", color = Color.White, style = MaterialTheme.typography.titleLarge)
                Text(statusText.value, color = if (isStreaming.value) Color.Green else Color.Yellow)
                Spacer(modifier = Modifier.height(8.dp))

                // Camera preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .background(Color.Black, RoundedCornerShape(12.dp))
                ) {
                    AndroidView(
                        factory = { ctx ->
                            OpenGlView(ctx).also { view ->
                                openGlView = view
                                rtmpCamera2 = RtmpCamera2(view, this@MainActivity)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                // P1 P2 P3
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("P1", "P2", "P3").forEach { p ->
                        Button(
                            onClick = { selectedPlatform.value = p },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selectedPlatform.value == p) Color.Red else Color.DarkGray
                            )
                        ) { Text(p) }
                    }
                    Button(onClick = { showAddPlatform = true }) { Text("Add Platforms") }
                }
                Spacer(modifier = Modifier.height(8.dp))

                // RTMP URL
                OutlinedTextField(
                    value = rtmpUrl.value,
                    onValueChange = { rtmpUrl.value = it },
                    label = { Text("RTMP URL + Key", color = Color.White) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))

                // CONNECT / STOP
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { startStream() },
                        enabled = !isStreaming.value,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                    ) { Text("CONNECT") }
                    Button(
                        onClick = { stopStream() },
                        enabled = isStreaming.value,
                        modifier = Modifier.weight(1f)
                    ) { Text("STOP") }
                }
                Spacer(modifier = Modifier.height(10.dp))

                // Studio / Chat / VTuber / Channels
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showStudio = !showStudio }) { Text("Studio") }
                    Button(onClick = { showChat = !showChat }) { Text("Chat") }
                    Button(onClick = { showVTuber = !showVTuber }) { Text("VTuber") }
                    Button(onClick = { showChannels = !showChannels }) { Text("Channels") }
                }

                if (showAddPlatform) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Card { Column(Modifier.padding(12.dp)) { Text("Add Platforms"); Text("Twitch / YouTube / Facebook / TikTok / Kick"); } }
                }
                if (showStudio) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Card { Column(Modifier.padding(12.dp)) { Text("Studio"); Text("Scenes, Overlays, Sources"); } }
                }
                if (showVTuber) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Card { Column(Modifier.padding(12.dp)) { Text("VTuber"); Text("Avatar ON / OFF"); } }
                }
                if (showChannels) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Card { Column(Modifier.padding(12.dp)) { Text("Channels"); Text("Channel 1 • Channel 2 • Channel 3"); } }
                }
                if (showChat) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Live Chat", color = Color.White)
                    LazyColumn(modifier = Modifier.height(120.dp)) {
                        items(chatMessages) { msg -> Text(msg, color = Color.LightGray) }
                    }
                }
            }
        }
    }

    private fun startStream() {
        try {
            val camera = rtmpCamera2 ?: return
            if (!camera.isStreaming) {
                if (camera.prepareVideo(1280, 720, 30, 2500 * 1024, 0, 0) &&
                    camera.prepareAudio(128, 44100, true, false, false)
                ) {
                    camera.startStream(rtmpUrl.value)
                    isStreaming.value = true
                    statusText.value = "LIVE - ${selectedPlatform.value}"
                } else {
                    statusText.value = "Prepare failed"
                }
            }
        } catch (e: Exception) {
            statusText.value = "Error: ${e.message}"
        }
    }

    private fun stopStream() {
        try {
            rtmpCamera2?.let {
                if (it.isStreaming) it.stopStream()
            }
            isStreaming.value = false
            statusText.value = "Stopped"
        } catch (e: Exception) {
            statusText.value = "Error: ${e.message}"
        }
    }

    override fun onDestroy() {
        try { rtmpCamera2?.stopStream() } catch (e: Exception) {}
        super.onDestroy()
    }

    // --- ConnectCheckerRtmp - DO NOT CHANGE ---
    override fun onConnectionStartedRtmp(url: String) {
        statusText.value = "Connecting..."
    }
    override fun onConnectionSuccessRtmp() {
        isStreaming.value = true
        statusText.value = "LIVE - ${selectedPlatform.value}"
    }
    override fun onConnectionFailedRtmp(reason: String) {
        isStreaming.value = false
        statusText.value = "Failed: $reason"
    }
    override fun onNewBitrateRtmp(bitrate: Long) {}
    override fun onDisconnectRtmp() {
        isStreaming.value = false
        statusText.value = "Disconnected"
    }
    override fun onAuthErrorRtmp() {
        statusText.value = "Auth Error - Check Stream Key"
    }
    override fun onAuthSuccessRtmp() {}
}
