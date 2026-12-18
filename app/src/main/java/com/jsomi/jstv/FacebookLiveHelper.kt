package com.jsomi.jstv

object FacebookLiveHelper {
    // This will be filled from Facebook Login - user never types key
    fun getRtmpUrl(streamKey: String): String {
        return "rtmp://live-api-s.facebook.com:80/rtmp/$streamKey"
    }
}
