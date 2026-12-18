package com.jsomi.jstv

import android.view.SurfaceView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun LiveScreen(
    facebookRtmp: String, // Comes from Facebook Login - auto, no key
    youtubeRtmp: String   // Comes from YouTube Login - auto, no key
) {
    var isLive by remember { mutableStateOf(false) }
    var streamer by remember { mutableStateOf<MultiStreamer?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        // Camera Preview
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).also { view ->
                    streamer = MultiStreamer(view)
                }
            },
            modifier = Modifier.fillMaxWidth().weight(1f)
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                if (!isLive) {
                    // START BOTH - Facebook + YouTube
                    streamer?.start(facebookRtmp, youtubeRtmp)
                    isLive = true
                } else {
                    streamer?.stop()
                    isLive = false
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isLive) "END LIVE - Facebook + YouTube" else "GO LIVE - Facebook + YouTube")
        }
    }
}
