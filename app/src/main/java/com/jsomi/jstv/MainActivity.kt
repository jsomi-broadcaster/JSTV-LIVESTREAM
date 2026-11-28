package com.jsomi.jstv

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale

data class Streamer(val name: String, val country: String, val city: String, val lang: String, val viewers: String, val live: Boolean, val channel: String, val videoId: String)
data class ChatMsg(val user: String, val text: String, val isPrayer: Boolean = false)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { JSTVApp() }
    }
}

@Composable
fun VideoPlayer(videoId: String) {
    val context = LocalContext.current
    val html = """<html><body style="margin:0;padding:0;background:black;"><iframe width="100%" height="100%" src="https://www.youtube.com/embed/$videoId?autoplay=1&rel=0&playsinline=1" frameborder="0" allow="autoplay; encrypted-media; fullscreen" allowfullscreen></iframe></body></html>""".trimIndent()
    Column {
        AndroidView(modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black),
            factory = { ctx -> WebView(ctx).apply { settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.mediaPlaybackRequiresUserGesture = false; webViewClient = WebViewClient(); loadData(html, "text/html", "utf-8") } },
            update = { it.loadData(html, "text/html", "utf-8") })
        Spacer(modifier = Modifier.height(6.dp))
        Button(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$videoId"))) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFCC0000))) {
            Text("▶ If video is black, Tap Here to Watch on YouTube", color = Color.White, fontSize = 12.sp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JSTVApp() {
    var role by remember { mutableStateOf("Viewer") }
    var search by remember { mutableStateOf("") }
    var filterCountry by remember { mutableStateOf("All Countries 🌍") }
    var showFilterPicker by remember { mutableStateOf(false) }
    var chatText by remember { mutableStateOf("") }
    var amenCount by remember { mutableStateOf(128) }
    var chatList by remember { mutableStateOf(listOf(
        ChatMsg("Mary - Kenya", "Amen! Powerful word 🙏"),
        ChatMsg("John - Nigeria", "Greetings from Lagos! God bless JSTV"),
        ChatMsg("Esther - USA", "Pray for my family please", true),
        ChatMsg("David - UK", "Hallelujah! 🔥")
    )) }

    val allCountries = remember { listOf("All Countries 🌍") + Locale.getISOCountries().map { Locale("", it).displayCountry }.filter { it.isNotEmpty() }.sorted() }

    var streamers by remember { mutableStateOf(listOf(
        Streamer("Apostle Kevin Liyayi", "Kenya", "Mombasa", "English / Swahili", "2.4k", true, "Main Sanctuary", "M7lc1UVf-VE"),
        Streamer("Pastor Grace Okafor", "Nigeria", "Lagos", "English / Igbo", "3.1k", true, "Lagos Fire", "M7lc1UVf-VE")
    )) }
    var selected by remember { mutableStateOf(streamers[0]) }
    var myName by remember { mutableStateOf("") }
    var myCity by remember { mutableStateOf("") }
    var myCountry by remember { mutableStateOf("Kenya") }
    var myChannel by remember { mutableStateOf("My Channel") }
    var myVideoId by remember { mutableStateOf("") }
    var myLang by remember { mutableStateOf("English") }
    var showCountryPicker by remember { mutableStateOf(false) }

    val filtered = streamers.filter { s ->
        (filterCountry == "All Countries 🌍" || s.country == filterCountry) &&
        (search.isEmpty() || s.name.contains(search, true) || s.country.contains(search, true) || s.city.contains(search, true))
    }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF0B0B12)).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painter = painterResource(id = R.drawable.jstv_logo), contentDescription = "JSTV Logo", modifier = Modifier.size(62.dp).clip(CircleShape))
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text("JSTV 🌍", color = Color(0xFFFFD700), fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text("JEHOVAH SHALOM OUTREACH", color = Color.White, fontSize = 11.sp)
                Text("MINISTRY INTERNATIONAL", color = Color.White, fontSize = 11.sp)
            }
        }
        Text("ALL NATIONS • ALL COUNTRIES • ONE CHURCH • Rev 7:9", color = Color(0xFFFFD700), fontSize = 11.sp)
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Viewer", "Streamer", "Developer").forEach { r ->
                Button(onClick = { role = r }, colors = ButtonDefaults.buttonColors(containerColor = if (role == r) Color(0xFFFFD700) else Color(0xFF222222)), modifier = Modifier.weight(1f)) {
                    Text(r, color = if (role == r) Color.Black else Color.White, fontSize = 13.sp)
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        if (role == "Viewer") {
            VideoPlayer(videoId = selected.videoId)
            Spacer(modifier = Modifier.height(8.dp))
            Text("▶ NOW PLAYING: ${selected.name}", color = Color(0xFFFFD700), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text("${selected.channel} • ${selected.country} • ${selected.viewers} watching", color = Color.White, fontSize = 13.sp)
            Spacer(modifier = Modifier.height(8.dp))

            // AMEN + PRAYER ROW
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { amenCount++ }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700))) {
                    Text("🙏 AMEN $amenCount", color = Color.Black, fontSize = 13.sp)
                }
                Button(onClick = { chatList = chatList + ChatMsg("You", "🙏 PRAY FOR ME - Please pray for my family", true) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6A1B9A))) {
                    Text("🙏 PRAY FOR ME", color = Color.White, fontSize = 13.sp)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            // LIVE CHAT BOX
            Text("💬 LIVE CHAT • ${chatList.size} messages", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            LazyColumn(modifier = Modifier.height(130.dp).background(Color(0xFF1A1A2E), RoundedCornerShape(8.dp)).padding(8.dp)) {
                items(chatList) { m ->
                    Column(modifier = Modifier.padding(vertical = 3.dp)) {
                        Text(m.user + if (m.isPrayer) " 🙏 PRAYER" else "", color = if (m.isPrayer) Color(0xFFFFD700) else Color(0xFF90CAF9), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(m.text, color = Color.White, fontSize = 13.sp)
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row {
                OutlinedTextField(value = chatText, onValueChange = { chatText = it }, label = { Text("Type Amen, prayer...", color = Color.Gray) }, modifier = Modifier.weight(1f), colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = { if (chatText.isNotBlank()) { chatList = chatList + ChatMsg("You - $myCountry", chatText); chatText = "" } }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700))) { Text("SEND", color = Color.Black) }
            }
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text("Search any country, pastor, city...", color = Color.Gray) }, modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White))
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = { showFilterPicker = true }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF222222))) { Text("Filter: $filterCountry ▼", color = Color.White) }
            if (showFilterPicker) {
                LazyColumn(modifier = Modifier.height(120.dp).background(Color(0xFF1A1A2E))) {
                    items(allCountries) { c -> Text(c, color = Color.White, modifier = Modifier.fillMaxWidth().clickable { filterCountry = c; showFilterPicker = false }.padding(12.dp)) }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Live From Around The World • ${filtered.size} channels", color = Color.White, fontSize = 18.sp)
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(filtered) { s ->
                    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { selected = s }, colors = CardDefaults.cardColors(containerColor = if (selected.name == s.name) Color(0xFF3A3A1A) else Color(0xFF1A1A2E))) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text(s.name, color = Color.White, fontSize = 16.sp)
                                Text(if (s.live) "• LIVE" else "○ OFFLINE", color = if (s.live) Color.Red else Color.Gray)
                            }
                            Text("${s.country} • ${s.city} • ${s.lang}", color = Color.Gray)
                            Text("${s.viewers} watching • ${s.channel}", color = Color.White, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        if (role == "Streamer") {
            Text("Go Live - Any Country", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = myName, onValueChange = { myName = it }, label = { Text("Your Name", color = Color.Gray) }, modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White))
            OutlinedTextField(value = myCity, onValueChange = { myCity = it }, label = { Text("Your City", color = Color.Gray) }, modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White))
            OutlinedTextField(value = myChannel, onValueChange = { myChannel = it }, label = { Text("Channel Name", color = Color.Gray) }, modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White))
            OutlinedTextField(value = myVideoId, onValueChange = { myVideoId = it }, label = { Text("YouTube Video ID", color = Color.Gray) }, modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White))
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = { showCountryPicker = true }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF222222))) { Text("Country: $myCountry ▼", color = Color.White) }
            if (showCountryPicker) {
                LazyColumn(modifier = Modifier.height(180.dp).background(Color(0xFF1A1A2E))) {
                    items(allCountries.filter { it != "All Countries 🌍" }) { c -> Text(c, color = Color.White, modifier = Modifier.fillMaxWidth().clickable { myCountry = c; showCountryPicker = false }.padding(12.dp)) }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = {
                if (myName.isNotBlank() && myCity.isNotBlank()) {
                    val vid = if (myVideoId.isBlank()) "M7lc1UVf-VE" else myVideoId
                    val n = Streamer(myName, myCountry, myCity, myLang, "0", true, myChannel, vid)
                    streamers = streamers + n; selected = n; role = "Viewer"
                }
            }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700))) { Text("GO LIVE 🔴", color = Color.Black) }
        }

        if (role == "Developer") {
            Text("Developer", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Text("Total streamers: ${streamers.size}", color = Color.White)
            Text("Total countries: ${allCountries.size}", color = Color.White)
            Text("Chat messages: ${chatList.size}", color = Color.White)
            Text("Amen count: $amenCount", color = Color.White)
            Text("JSTV v5.0 - Chat + Prayer + Amen", color = Color.Gray)
        }
    }
}
