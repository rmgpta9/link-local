package com.linklocal.app.video

import com.facebook.react.uimanager.SimpleViewManager
import com.facebook.react.uimanager.ThemedReactContext
import com.facebook.react.uimanager.annotations.ReactProp
import com.linklocal.app.webrtc.WebRtcManager

/**
 * Makes [RTCVideoView] usable from React Native as the native component "LinkLocalVideoView".
 * Each @ReactProp is a prop you can pass from JSX: <LinkLocalVideoView stream="local" mirror />
 */
class VideoViewManager : SimpleViewManager<RTCVideoView>() {

  override fun getName(): String = NAME

  override fun createViewInstance(context: ThemedReactContext): RTCVideoView =
      RTCVideoView(context, WebRtcManager.getInstance(context))

  @ReactProp(name = "stream")
  fun setStream(view: RTCVideoView, stream: String?) = view.setStream(stream ?: "local")

  @ReactProp(name = "mirror", defaultBoolean = false)
  fun setMirror(view: RTCVideoView, mirror: Boolean) = view.setMirror(mirror)

  @ReactProp(name = "overlay", defaultBoolean = false)
  fun setOverlay(view: RTCVideoView, overlay: Boolean) = view.setOverlay(overlay)

  /** React removed the view: free the renderer straight away. */
  override fun onDropViewInstance(view: RTCVideoView) {
    view.release()
    super.onDropViewInstance(view)
  }

  companion object {
    const val NAME = "LinkLocalVideoView"
  }
}
