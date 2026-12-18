package com.jsomi.jstv

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object FacebookLiveHelper {
    // No key typed by user. We get URL from Facebook API using login token.
    fun createLiveVideo(pageId: String, pageAccessToken: String, title: String): String? {
        // Facebook returns stream_url automatically - key is hidden inside it
        return try {
            val url = URL("https://graph.facebook.com/v19.0/$pageId/live_videos")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            val body = "access_token=$pageAccessToken&title=${title}&status=LIVE_NOW"
            conn.outputStream.write(body.toByteArray())
            val response = conn.inputStream.bufferedReader().readText()
            // response contains "stream_url" - that's the full RTMP, no key to copy
            JSONObject(response).optString("stream_url")
        } catch(e: Exception) { null }
    }
}
