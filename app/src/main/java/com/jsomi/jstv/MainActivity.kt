package com.jsomi.jstv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class Streamer(val name: String, val country: String, val city: String, val lang: String, val viewers: String, val live: Boolean, val channel: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { JSTVApp() }
    }
}

@Composable
fun JSTVApp() {
    var role by remember { mutableStateOf("Viewer") }
    var selected by remember { mutableStateOf<Streamer?>(null) }
    var isLive by remember { mutableStateOf(false) }

    val streamers = listOf(
        Streamer("Apostle Kevin Liyayi","🇰🇪 Kenya","Mombasa","English / Swahili","2.4k",true,"Main Sanctuary"),
        Streamer("Pastor Grace Okafor","🇳🇬 Nigeria","Lagos","English / Igbo","3.1k",true,"Lagos Fire"),
        Streamer("Pastor John Smith","🇺🇸 USA","Texas","English","1.8k",true,"Texas Revival"),
        Streamer("Pastor Mary Jones","🇬🇧 UK","London","English","950",true,"London Prayer"),
        Streamer("Pastor David M.","🇿🇦 South Africa","Johannesburg","English / Zulu","1.2k",false,"Jozi Worship"),
        Streamer("Pastor Priya K.","🇮🇳 India","Mumbai","English / Hindi","780",false,"Mumbai Outreach"),
        Streamer("Pastor Carlos R.","🇧🇷 Brazil","Sao Paulo","Portuguese","640",true,"Brazil Fire"),
        Streamer("Pastor Maria S.","🇵🇭 Philippines","Manila","English / Tagalog","1.5k",true,"Manila Worship")
    )
    if (selected == null) selected = streamers[0]

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF0B0B12)).padding(16.dp)) {
        Text("JSTV 🌍", color = Color(0xFFFFD700), fontSize = 42.sp)
        Text("JEHOVAH SHALOM OUTREACH MINISTRY INTERNATIONAL", color = Color.White, fontSize = 11.sp)
        Text("GLOBAL LIVESTREAMING • ALL NATIONS • ONE CHURCH", color = Color(0xFFFFD700), fontSize = 11.sp)
        Spacer(modifier = Modifier.height(14.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Viewer","Streamer","Developer").forEach { r ->
                Button(onClick = { role = r },
                    colors = ButtonDefaults.buttonColors(containerColor = if (role==r) Color(0xFFFFD700) else Color(0xFF222222)),
                    modifier = Modifier.weight(1f)) {
                    Text(r, color = if (role==r) Color.Black else Color.White)
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))

        if (role == "Viewer") {
            Text("Live From Around The World", color = Color.White, fontSize = 20.sp)
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(streamers) { s ->
                    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { selected = s },
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A2E))) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text(s.name, color = Color.White, fontSize = 16.sp)
                                Text(if (s.live) "● LIVE" else "○ OFFLINE", color = if (s.live) Color.Red else Color.Gray)
                            }
                            Text("${s.country} • ${s.city} • ${s.lang}", color = Color(0xFFFFD700))
                            Text("${s.channel} • 👁 ${s.viewers} watching", color = Color.Gray)
                        }
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A2E))) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("NOW WATCHING: ${selected?.country}", color = Color.Red)
                    Text("${selected?.name} - ${selected?.channel}", color = Color.White, fontSize = 18.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(onClick = {}, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700)), modifier = Modifier.fillMaxWidth()) {
                        Text("▶ WATCH NOW", color = Color.Black)
                    }
                }
            }
        }

        if (role == "Streamer") {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A2E))) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Go Live From Anywhere", color = Color.White, fontSize = 20.sp)
                    Text("Country: 🇰🇪 Kenya - Mombasa\nLanguage: English / Swahili\nChannel: Main Sanctuary", color = Color.Gray)
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = { isLive = !isLive },
                        colors = ButtonDefaults.buttonColors(containerColor = if (isLive) Color.Red else Color(0xFFFFD700)),
                        modifier = Modifier.fillMaxWidth()) {
                        Text(if (isLive) "■ STOP LIVE" else "📡 GO LIVE TO THE WORLD", color = Color.Black)
                    }
                    if (isLive) Text("● YOU ARE LIVE GLOBALLY", color = Color.Red)
                }
            }
        }

        if (role == "Developer") {
            Text("Developer - Global Control", color = Color.White, fontSize = 20.sp)
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(streamers) { s ->
                    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A2E))) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("${s.country} - ${s.name}", color = Color.White)
                            Text("${s.channel} • ${s.city} • 👁 ${s.viewers}", color = Color.Gray)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {}) { Text("View") }
                                Button(onClick = {}) { Text("Approve") }
                                Button(onClick = {}, colors = ButtonDefaults.buttonColors(containerColor = Color.Red)) { Text("End") }
                            }
                        }
                    }
                }
            }
        }
    }
}
