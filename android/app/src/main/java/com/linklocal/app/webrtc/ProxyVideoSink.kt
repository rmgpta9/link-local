package com.linklocal.app.webrtc

import org.webrtc.VideoFrame
import org.webrtc.VideoSink

/**
 * A fixed "socket" that video frames are sent to, which forwards them to whichever
 * on-screen view is plugged in right now (or drops them if none is).
 *
 * The video track always sends to this proxy, so screens can appear and disappear
 * without touching the track itself.
 */
class ProxyVideoSink : VideoSink {
  @Volatile var target: VideoSink? = null

  override fun onFrame(frame: VideoFrame) {
    target?.onFrame(frame)
  }
}
