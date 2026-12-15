package com.linklocal.app.video

import android.content.Context
import android.widget.FrameLayout
import com.linklocal.app.webrtc.ProxyVideoSink
import com.linklocal.app.webrtc.WebRtcManager
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

/**
 * An Android view that draws a WebRTC video stream, used from React Native as
 * <VideoView stream="local" /> or <VideoView stream="remote" />.
 *
 * Inside it is WebRTC's [SurfaceViewRenderer], which draws frames with the GPU.
 * When this view appears it plugs its renderer into the matching ProxyVideoSink;
 * when it disappears it unplugs and frees the renderer.
 */
class RTCVideoView(context: Context, private val webRtc: WebRtcManager) : FrameLayout(context) {

  private val renderer = SurfaceViewRenderer(context)
  private var stream = "local"
  private var rendererReady = false

  init {
    addView(renderer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
  }

  fun setStream(value: String) {
    unplug()
    stream = value
    plug()
  }

  /** Mirror the front camera so it looks like a mirror to the user. */
  fun setMirror(mirror: Boolean) = renderer.setMirror(mirror)

  /** Draw on top of other video (the small local preview over the full-screen remote video). */
  fun setOverlay(overlay: Boolean) = renderer.setZOrderMediaOverlay(overlay)

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    if (!rendererReady) {
      renderer.init(webRtc.eglBase.eglBaseContext, null)
      renderer.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL) // fill, crop edges
      renderer.setEnableHardwareScaler(true)
      rendererReady = true
    }
    plug()
  }

  override fun onDetachedFromWindow() {
    release()
    super.onDetachedFromWindow()
  }

  /** Unplugs from the stream and frees the renderer (also called when React drops the view). */
  fun release() {
    unplug()
    if (rendererReady) {
      renderer.release()
      rendererReady = false
    }
  }

  private fun sink(): ProxyVideoSink =
      if (stream == "remote") webRtc.remoteSink else webRtc.localSink

  private fun plug() {
    if (rendererReady) sink().target = renderer
  }

  private fun unplug() {
    val current = sink()
    if (current.target === renderer) current.target = null
  }

  /**
   * React Native sizes views itself and ignores Android's requestLayout(), but the
   * renderer asks for a new layout when the video size changes. So we run the
   * measure + layout pass ourselves.
   */
  override fun requestLayout() {
    super.requestLayout()
    post {
      measure(
          MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
          MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
      layout(left, top, right, bottom)
    }
  }
}
