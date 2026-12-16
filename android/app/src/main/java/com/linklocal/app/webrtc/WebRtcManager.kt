package com.linklocal.app.webrtc

import android.content.Context
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

/**
 * Owns everything WebRTC: the camera, the microphone, and creating the peer connection.
 *
 * Key WebRTC words:
 *  - Capturer: reads frames from the camera.
 *  - Source:   receives frames (video) or mic sound (audio).
 *  - Track:    what gets sent to the other phone and shown on screen. Disabling a
 *              track sends black video / silence without closing anything.
 *  - Sink:     anything that receives frames, e.g. an on-screen view.
 *  - EglBase:  the OpenGL context used to draw and encode video on the GPU; shared by
 *              the camera, the encoder and every on-screen view.
 *
 * One instance for the whole app (see [getInstance]), shared by the module and the video views.
 */
class WebRtcManager private constructor(private val context: Context) {

  data class MediaState(
      val microphoneEnabled: Boolean,
      val cameraEnabled: Boolean,
      val usingFrontCamera: Boolean
  )

  val eglBase: EglBase = EglBase.create()

  /** Plug-in points for the on-screen views. */
  val localSink = ProxyVideoSink()
  val remoteSink = ProxyVideoSink()

  /** Created on first use, then kept for the app's lifetime (it is expensive to create). */
  private val factory: PeerConnectionFactory by lazy { createFactory() }

  private var capturer: CameraVideoCapturer? = null
  private var surfaceTextureHelper: SurfaceTextureHelper? = null
  private var videoSource: VideoSource? = null
  private var videoTrack: VideoTrack? = null
  private var audioSource: AudioSource? = null
  private var audioTrack: AudioTrack? = null

  private var cameraEnabled = true
  private var microphoneEnabled = true
  private var usingFrontCamera = true
  private var pausedInBackground = false

  val mediaState: MediaState
    @Synchronized get() = MediaState(microphoneEnabled, cameraEnabled, usingFrontCamera)

  val isMediaStarted: Boolean
    @Synchronized get() = videoTrack != null

  /** Opens the front camera and the microphone. Safe to call twice. */
  @Synchronized
  fun startLocalMedia() {
    if (videoTrack != null) return

    // Camera2 is the modern camera API; Camera1 is the fallback for old devices.
    val enumerator: CameraEnumerator =
        if (Camera2Enumerator.isSupported(context)) Camera2Enumerator(context)
        else Camera1Enumerator(true)
    val cameraName =
        enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: enumerator.deviceNames.firstOrNull()
            ?: throw IllegalStateException("No camera found on this device")

    val newCapturer =
        enumerator.createCapturer(cameraName, null)
            ?: throw IllegalStateException("Could not open the camera")
    val helper = SurfaceTextureHelper.create("CameraThread", eglBase.eglBaseContext)
    val source = factory.createVideoSource(newCapturer.isScreencast)
    newCapturer.initialize(helper, context, source.capturerObserver)
    newCapturer.startCapture(VIDEO_WIDTH, VIDEO_HEIGHT, VIDEO_FPS)

    val track = factory.createVideoTrack("camera", source)
    track.addSink(localSink) // frames → proxy → local preview view

    val micSource = factory.createAudioSource(MediaConstraints())
    val micTrack = factory.createAudioTrack("microphone", micSource)

    capturer = newCapturer
    surfaceTextureHelper = helper
    videoSource = source
    videoTrack = track
    audioSource = micSource
    audioTrack = micTrack
    cameraEnabled = true
    microphoneEnabled = true
    usingFrontCamera = enumerator.isFrontFacing(cameraName)
  }

  /** Releases the camera and microphone so other apps can use them. Safe to call twice. */
  @Synchronized
  fun stopLocalMedia() {
    localSink.target = null
    capturer?.let {
      runCatching { it.stopCapture() } // waits until the camera has stopped
      it.dispose()
    }
    videoTrack?.dispose()
    videoSource?.dispose()
    surfaceTextureHelper?.dispose()
    audioTrack?.dispose()
    audioSource?.dispose()

    capturer = null
    videoTrack = null
    videoSource = null
    surfaceTextureHelper = null
    audioTrack = null
    audioSource = null
    cameraEnabled = true
    microphoneEnabled = true
    usingFrontCamera = true
    pausedInBackground = false
  }

  /** Camera off: stops the camera itself (privacy light goes off) and sends no video. */
  @Synchronized
  fun setCameraEnabled(enabled: Boolean) {
    val currentCapturer = capturer ?: return
    if (enabled == cameraEnabled) return
    // A disabled track turns frames black, so the other phone sees black, not a frozen picture.
    videoTrack?.setEnabled(enabled)
    if (enabled) currentCapturer.startCapture(VIDEO_WIDTH, VIDEO_HEIGHT, VIDEO_FPS)
    else currentCapturer.stopCapture()
    cameraEnabled = enabled
  }

  /**
   * App went to the background: Android doesn't let background apps use the camera,
   * so stop it ourselves (the other phone sees black). Doesn't change the user's
   * Camera On/Off choice.
   */
  @Synchronized
  fun pauseCameraForBackground() {
    val currentCapturer = capturer ?: return
    if (!cameraEnabled || pausedInBackground) return
    videoTrack?.setEnabled(false)
    currentCapturer.stopCapture()
    pausedInBackground = true
  }

  /** App is back on screen: restart the camera if we paused it. */
  @Synchronized
  fun resumeCameraFromBackground() {
    val currentCapturer = capturer ?: return
    if (!pausedInBackground) return
    pausedInBackground = false
    currentCapturer.startCapture(VIDEO_WIDTH, VIDEO_HEIGHT, VIDEO_FPS)
    videoTrack?.setEnabled(true)
  }

  /** Mute: the microphone track sends silence. */
  @Synchronized
  fun setMicrophoneEnabled(enabled: Boolean) {
    audioTrack?.setEnabled(enabled)
    microphoneEnabled = enabled
  }

  /** Front ↔ rear. [onDone] runs when the switch has finished (it takes a moment). */
  fun switchCamera(onDone: (MediaState) -> Unit) {
    val currentCapturer = synchronized(this) { capturer } ?: return
    currentCapturer.switchCamera(
        object : CameraVideoCapturer.CameraSwitchHandler {
          override fun onCameraSwitchDone(isFrontCamera: Boolean) {
            synchronized(this@WebRtcManager) { usingFrontCamera = isFrontCamera }
            onDone(mediaState)
          }

          override fun onCameraSwitchError(errorDescription: String) {
            onDone(mediaState)
          }
        })
  }

  /**
   * Creates the connection to the other phone and adds our camera and mic tracks to it.
   *
   * No ICE servers (no STUN, no TURN): WebRTC then only offers "host" candidates,
   * the phone's own local IP addresses, so media goes directly over the Wi-Fi / hotspot
   * and never through the internet.
   */
  @Synchronized
  fun createPeerConnection(observer: PeerConnection.Observer): PeerConnection {
    val config =
        PeerConnection.RTCConfiguration(emptyList()).apply {
          sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN // the modern standard
        }
    val peerConnection =
        factory.createPeerConnection(config, observer)
            ?: throw IllegalStateException("Could not create the peer connection")
    audioTrack?.let { peerConnection.addTrack(it, listOf(STREAM_ID)) }
    videoTrack?.let { peerConnection.addTrack(it, listOf(STREAM_ID)) }
    return peerConnection
  }

  private fun createFactory(): PeerConnectionFactory {
    PeerConnectionFactory.initialize(
        PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions())

    // Uses the phone's built-in echo cancellation and noise suppression when available.
    val audioDeviceModule =
        JavaAudioDeviceModule.builder(context)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()

    val newFactory =
        PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)
            // Hardware (GPU/chip) video encoding where available, software otherwise.
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()
    audioDeviceModule.release() // the factory keeps its own reference
    return newFactory
  }

  companion object {
    // 640x480 at 30 fps: clear enough for a call, light on battery and Wi-Fi.
    private const val VIDEO_WIDTH = 640
    private const val VIDEO_HEIGHT = 480
    private const val VIDEO_FPS = 30
    private const val STREAM_ID = "local"

    @Volatile private var instance: WebRtcManager? = null

    fun getInstance(context: Context): WebRtcManager =
        instance
            ?: synchronized(this) {
              instance ?: WebRtcManager(context.applicationContext).also { instance = it }
            }
  }
}
