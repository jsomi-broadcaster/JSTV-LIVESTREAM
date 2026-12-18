package com.jsomi.jstv

object YouTubeLiveHelper {
    // No key typed by user. We get URL from YouTube API using login token.
    fun createLiveBroadcast(accessToken: String, title: String): String? {
        // YouTube returns ingestionAddress + streamName automatically
        // We combine them to make RTMP URL - user never sees key
        // This is called after Google Login in your app
        // TODO: Call YouTube Data API liveStreams.insert here
        // Returns: "rtmp://a.rtmp.youtube.com/live2/xxxx-xxxx" - auto-generated
        return null // Will be filled by API call in MainActivity
    }
}
