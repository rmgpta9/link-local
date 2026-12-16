package com.linklocal.app.webrtc

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import com.linklocal.app.signaling.Messages
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.VideoTrack

/**
 * Runs one video call between the two phones. Either phone can be the caller.
 *
 *   Caller                                  Callee
 *   startCall()      ── call_request ──▶    "incoming" (ringing screen)
 *                    ◀── call_accepted ──   acceptCall()
 *   createOffer      ── offer ─────────▶    setRemoteDescription, createAnswer
 *   setRemote...     ◀── answer ────────
 *                    ◀── ice ──▶            both sides send their local addresses
 *   WebRTC connects directly (phone to phone) → "active"
 *   endCall()        ── end_call ──────▶    (either side can hang up)
 *
 * Statuses sent to JS (same names as CallStatus in src/types/session.ts):
 *   idle → outgoing | incoming → connecting → active → ended → idle
 *   active ⇄ reconnecting  (brief network drop; ended if not back within 15 s)
 *
 * THREADING: socket messages, WebRTC callbacks and button taps all arrive on different
 * threads. Every one of them is handed to [executor], a single thread, so call steps run
 * one at a time in order and can never overlap. No locks needed.
 */
class CallManager(
    context: Context,
    private val webRtc: WebRtcManager,
    /** Sends a message to the other phone over the TCP signaling connection. */
    private val sendMessage: (JSONObject) -> Unit,
    private val listener: Listener
) {

  interface Listener {
    fun onCallStatus(status: String, reason: String?)
    /** Camera / mic state changed (call started or ended). */
    fun onMediaStateChanged()
  }

  private val executor = Executors.newSingleThreadScheduledExecutor()
  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

  private var status = "idle"
  private var peerConnection: PeerConnection? = null
  private var remoteVideoTrack: VideoTrack? = null
  private var ringTimeout: ScheduledFuture<*>? = null
  private var dropTimeout: ScheduledFuture<*>? = null

  // ICE candidates can arrive before the offer/answer; WebRTC only accepts them
  // after the remote description is set, so early ones wait here.
  private val pendingIce = mutableListOf<IceCandidate>()
  private var remoteDescriptionSet = false

  // ---------------------------------------------------------------- Buttons (from JS)

  fun startCall() = executor.execute {
    if (status != "idle") return@execute
    if (!startMedia()) return@execute
    setStatus("outgoing")
    sendMessage(Messages.simple(Messages.CALL_REQUEST))
    // Stop ringing if the other phone doesn't answer.
    ringTimeout =
        executor.schedule(
            {
              if (status == "outgoing") {
                sendMessage(Messages.simple(Messages.END_CALL))
                finish("No answer")
              }
            },
            RING_TIMEOUT_SECONDS,
            TimeUnit.SECONDS)
  }

  fun acceptCall() = executor.execute {
    if (status != "incoming") return@execute
    if (!startMedia()) {
      sendMessage(Messages.callRejected("The other phone could not start its camera"))
      return@execute
    }
    if (!createPeerConnection()) return@execute
    setStatus("connecting")
    sendMessage(Messages.simple(Messages.CALL_ACCEPTED))
    // Now we wait for the caller's offer.
  }

  fun rejectCall() = executor.execute {
    if (status != "incoming") return@execute
    sendMessage(Messages.callRejected("The call was declined"))
    finish(null)
  }

  fun endCall() = executor.execute {
    if (status == "idle") return@execute
    sendMessage(Messages.simple(Messages.END_CALL))
    finish("Call ended")
  }

  /** The TCP connection to the other phone is gone for good: the call can't continue. */
  fun onSignalingLost() = executor.execute {
    if (status != "idle") finish("Lost connection to the other phone")
  }

  /** App went to the background / came back (from the bridge module's lifecycle events). */
  fun onAppBackground() = executor.execute { webRtc.pauseCameraForBackground() }

  fun onAppForeground() = executor.execute { webRtc.resumeCameraFromBackground() }

  /** The app is closing: end any call and stop the thread. */
  fun release() {
    executor.execute { if (status != "idle") finish(null) }
    executor.shutdown()
  }

  // ---------------------------------------------------------------- Messages (from the other phone)

  fun onMessage(message: JSONObject) = executor.execute {
    when (message.optString("type")) {
      Messages.CALL_REQUEST -> {
        if (status == "idle") setStatus("incoming")
        else sendMessage(Messages.callRejected("The other phone is busy"))
      }
      Messages.CALL_ACCEPTED -> if (status == "outgoing") onCallAccepted()
      Messages.CALL_REJECTED ->
          if (status == "outgoing") finish(message.optString("reason", "Call declined"))
      Messages.OFFER -> onOffer(message.getString("sdp"))
      Messages.ANSWER -> onAnswer(message.getString("sdp"))
      Messages.ICE ->
          onRemoteIce(
              IceCandidate(
                  message.optString("sdpMid"),
                  message.optInt("sdpMLineIndex"),
                  message.getString("candidate")))
      Messages.END_CALL ->
          if (status != "idle") finish("The other person ended the call")
    }
  }

  // ---------------------------------------------------------------- WebRTC negotiation

  /** Caller: the callee said yes, so describe our media in an "offer". */
  private fun onCallAccepted() {
    ringTimeout?.cancel(false)
    if (!createPeerConnection()) return
    setStatus("connecting")
    val pc = peerConnection ?: return
    pc.createOffer(
        onSuccess { offer ->
          pc.setLocalDescription(
              onDone { sendMessage(Messages.sdp(Messages.OFFER, offer.description)) },
              offer)
        },
        MediaConstraints())
  }

  /** Callee: apply the caller's offer, then reply with an "answer". */
  private fun onOffer(sdp: String) {
    val pc = peerConnection ?: return
    pc.setRemoteDescription(
        onDone {
          remoteDescriptionSet = true
          drainPendingIce()
          pc.createAnswer(
              onSuccess { answer ->
                pc.setLocalDescription(
                    onDone { sendMessage(Messages.sdp(Messages.ANSWER, answer.description)) },
                    answer)
              },
              MediaConstraints())
        },
        SessionDescription(SessionDescription.Type.OFFER, sdp))
  }

  /** Caller: apply the callee's answer. Now both sides know each other's media. */
  private fun onAnswer(sdp: String) {
    val pc = peerConnection ?: return
    pc.setRemoteDescription(
        onDone {
          remoteDescriptionSet = true
          drainPendingIce()
        },
        SessionDescription(SessionDescription.Type.ANSWER, sdp))
  }

  private fun onRemoteIce(candidate: IceCandidate) {
    val pc = peerConnection ?: return
    if (remoteDescriptionSet) pc.addIceCandidate(candidate) else pendingIce.add(candidate)
  }

  private fun drainPendingIce() {
    pendingIce.forEach { peerConnection?.addIceCandidate(it) }
    pendingIce.clear()
  }

  private fun createPeerConnection(): Boolean =
      try {
        peerConnection = webRtc.createPeerConnection(peerObserver)
        true
      } catch (e: Exception) {
        sendMessage(Messages.simple(Messages.END_CALL))
        finish("Could not start the call: ${e.message}")
        false
      }

  /** What WebRTC tells us about the connection. Called on WebRTC's thread → hop to ours. */
  private val peerObserver =
      object : PeerConnection.Observer {
        override fun onIceCandidate(candidate: IceCandidate) {
          // One of our local addresses: send it so the other phone can try it.
          executor.execute {
            sendMessage(Messages.ice(candidate.sdp, candidate.sdpMid, candidate.sdpMLineIndex))
          }
        }

        override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
          executor.execute {
            when (newState) {
              PeerConnection.PeerConnectionState.CONNECTED -> {
                dropTimeout?.cancel(false) // back after a drop
                dropTimeout = null
                if (status == "connecting" || status == "reconnecting") setStatus("active")
              }
              // A brief drop (Wi-Fi hiccup, walking out of range). WebRTC keeps
              // retrying by itself; we give it 15 s before ending the call.
              PeerConnection.PeerConnectionState.DISCONNECTED -> {
                if (status == "active") {
                  setStatus("reconnecting")
                  dropTimeout =
                      executor.schedule(
                          {
                            if (status == "reconnecting") {
                              sendMessage(Messages.simple(Messages.END_CALL))
                              finish("Lost connection to the other phone")
                            }
                          },
                          DROP_GRACE_SECONDS,
                          TimeUnit.SECONDS)
                }
              }
              PeerConnection.PeerConnectionState.FAILED -> {
                if (status != "idle") {
                  sendMessage(Messages.simple(Messages.END_CALL))
                  finish("Could not connect the video to the other phone")
                }
              }
              else -> {}
            }
          }
        }

        override fun onTrack(transceiver: RtpTransceiver) {
          // The other phone's video arrived: show it in the remote video view.
          val track = transceiver.receiver.track()
          if (track is VideoTrack) {
            executor.execute {
              remoteVideoTrack = track
              track.addSink(webRtc.remoteSink)
            }
          }
          // Remote audio plays through the speaker by itself.
        }

        // Required by the interface; not needed for a simple call.
        override fun onSignalingChange(state: PeerConnection.SignalingState) {}
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {}
        override fun onIceConnectionReceivingChange(receiving: Boolean) {}
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {}
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) {}
        override fun onAddStream(stream: MediaStream) {}
        override fun onRemoveStream(stream: MediaStream) {}
        override fun onDataChannel(channel: DataChannel) {}
        override fun onRenegotiationNeeded() {}
        override fun onAddTrack(receiver: RtpReceiver, streams: Array<out MediaStream>) {}
      }

  // ---------------------------------------------------------------- Start / finish

  private fun startMedia(): Boolean =
      try {
        webRtc.startLocalMedia()
        startCallAudio()
        listener.onMediaStateChanged()
        true
      } catch (e: Exception) {
        finish("Could not start the camera: ${e.message}")
        false
      }

  /** Ends the call on this phone and releases everything. Safe to call more than once. */
  private fun finish(reason: String?) {
    ringTimeout?.cancel(false)
    ringTimeout = null
    dropTimeout?.cancel(false)
    dropTimeout = null
    remoteVideoTrack?.removeSink(webRtc.remoteSink)
    remoteVideoTrack = null
    peerConnection?.dispose() // closes the connection and frees its memory
    peerConnection = null
    pendingIce.clear()
    remoteDescriptionSet = false
    webRtc.stopLocalMedia()
    stopCallAudio()
    listener.onMediaStateChanged()

    if (status != "idle") {
      if (reason != null) setStatus("ended", reason)
      setStatus("idle")
    }
  }

  private fun setStatus(newStatus: String, reason: String? = null) {
    status = newStatus
    listener.onCallStatus(newStatus, reason)
  }

  // ---------------------------------------------------------------- Audio routing

  // Audio focus: only one app "owns" audio at a time. We ask for it during a call.
  // If another app or a phone call takes it, we mute our mic until it's given back.
  private var focusRequest: AudioFocusRequest? = null
  private var mutedByInterruption = false

  private val focusListener =
      AudioManager.OnAudioFocusChangeListener { change ->
        executor.execute { onAudioFocusChange(change) }
      }

  private fun onAudioFocusChange(change: Int) {
    if (status == "idle") return
    when (change) {
      AudioManager.AUDIOFOCUS_LOSS,
      AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
        if (webRtc.mediaState.microphoneEnabled) {
          webRtc.setMicrophoneEnabled(false)
          mutedByInterruption = true
          listener.onMediaStateChanged()
        }
      }
      AudioManager.AUDIOFOCUS_GAIN -> {
        if (mutedByInterruption) {
          webRtc.setMicrophoneEnabled(true)
          mutedByInterruption = false
          listener.onMediaStateChanged()
        }
      }
    }
  }

  @Suppress("DEPRECATION")
  private fun requestAudioFocus() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val request =
          AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
              .setAudioAttributes(
                  AudioAttributes.Builder()
                      .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                      .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                      .build())
              .setOnAudioFocusChangeListener(focusListener)
              .build()
      focusRequest = request
      audioManager.requestAudioFocus(request)
    } else {
      audioManager.requestAudioFocus(
          focusListener, AudioManager.STREAM_VOICE_CALL, AudioManager.AUDIOFOCUS_GAIN)
    }
  }

  @Suppress("DEPRECATION")
  private fun abandonAudioFocus() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
      focusRequest = null
    } else {
      audioManager.abandonAudioFocus(focusListener)
    }
    mutedByInterruption = false
  }

  /** Call mode (echo cancellation) and loudspeaker, like a video call app. */
  @Suppress("DEPRECATION")
  private fun startCallAudio() {
    requestAudioFocus()
    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      audioManager.availableCommunicationDevices
          .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
          ?.let { audioManager.setCommunicationDevice(it) }
    } else {
      audioManager.isSpeakerphoneOn = true
    }
  }

  @Suppress("DEPRECATION")
  private fun stopCallAudio() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      audioManager.clearCommunicationDevice()
    } else {
      audioManager.isSpeakerphoneOn = false
    }
    audioManager.mode = AudioManager.MODE_NORMAL
    abandonAudioFocus()
  }

  // ---------------------------------------------------------------- Helpers

  /**
   * WebRTC reports the result of createOffer / setLocalDescription etc. through an
   * SdpObserver with four methods. This builds one that runs [action] on our thread
   * when it succeeds, and ends the call if it fails.
   */
  private fun onSuccess(action: (SessionDescription) -> Unit): SdpObserver =
      object : SdpObserver {
        override fun onCreateSuccess(description: SessionDescription) =
            executor.execute { action(description) }

        override fun onSetSuccess() = executor.execute { action(EMPTY) }

        override fun onCreateFailure(error: String?) = fail(error)

        override fun onSetFailure(error: String?) = fail(error)

        private fun fail(error: String?) = executor.execute {
          if (status != "idle") {
            sendMessage(Messages.simple(Messages.END_CALL))
            finish("Call setup failed: $error")
          }
        }
      }

  /** For the "set" steps, which have no result of their own. */
  private fun onDone(action: () -> Unit): SdpObserver = onSuccess { _ -> action() }

  companion object {
    private const val RING_TIMEOUT_SECONDS = 30L
    private const val DROP_GRACE_SECONDS = 15L
    /** Placeholder passed to "set" callbacks, which have no description of their own. */
    private val EMPTY = SessionDescription(SessionDescription.Type.OFFER, "")
  }
}
