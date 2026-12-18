package com.jsomi.jstv

object YouTubeLiveHelper {
    fun getRtmpUrl(streamKey: String): String {
        return "rtmp://a.rtmp.youtube.com/live2/$streamKey"
    }
}
