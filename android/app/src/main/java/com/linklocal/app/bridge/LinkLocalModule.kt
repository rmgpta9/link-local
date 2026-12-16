package com.linklocal.app.bridge

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.LifecycleEventListener
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.WritableMap
import com.linklocal.app.discovery.NsdHelper
import com.linklocal.app.network.NetworkUtils
import com.linklocal.app.signaling.RoomId
import com.linklocal.app.signaling.SignalingClient
import com.linklocal.app.signaling.SignalingServer
import com.linklocal.app.webrtc.CallManager
import com.linklocal.app.webrtc.WebRtcManager
import org.json.JSONObject

/**
 * The bridge between JavaScript and Kotlin.
 *
 * JS → Kotlin: functions marked @ReactMethod. Each takes a [Promise] as its last
 *   parameter; resolve() = success, reject() = an error thrown in JS.
 * Kotlin → JS: events sent with [emit]. JS listens with DeviceEventEmitter.addListener(name).
 *
 * Events sent (names and payloads match src/services/linkLocal/types.ts):
 *   connectionRequest        { peer: { peerId, deviceName } }              host only
 *   connectionStatusChanged  { status, peer?: { peerId, deviceName }, reason? }
 *   hostFound                { host: { id, deviceName, ipAddress, port, roomId } }  client only
 *   hostLost                 { id }                                                 client only
 *   discoveryStatusChanged   { status: "error", error }                             client only
 *   error                    { code, message }
 *   mediaStateChanged        { microphoneEnabled, cameraEnabled, usingFrontCamera }
 *   callStatusChanged        { status, reason? }   idle|outgoing|incoming|connecting|active|ended
 */
class LinkLocalModule(reactContext: ReactApplicationContext) :
    ReactContextBaseJavaModule(reactContext), LifecycleEventListener {

  private val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}"

  private val server = SignalingServer(deviceName, ServerEvents())
  private val client = SignalingClient(deviceName, ClientEvents())
  private val nsd = NsdHelper(reactContext, DiscoveryEvents())
  private val webRtc = WebRtcManager.getInstance(reactContext)

  // Call messages go over whichever connection this phone has: the server (host)
  // or the client connection (client).
  private val calls =
      CallManager(
          reactContext,
          webRtc,
          sendMessage = { message ->
            if (server.isRunning) server.send(message) else client.send(message)
          },
          listener = CallEvents())

  init {
    // Tells us when the app goes to the background or comes back (onHostPause / onHostResume).
    reactContext.addLifecycleEventListener(this)
  }

  override fun getName(): String = NAME

  // ---------------------------------------------------------------- App lifecycle

  override fun onHostPause() = calls.onAppBackground()

  override fun onHostResume() = calls.onAppForeground()

  override fun onHostDestroy() {}

  // ---------------------------------------------------------------- Info

  /** JS: `await LinkLocal.getDeviceInfo()` → { deviceName, ipAddress } */
  @ReactMethod
  fun getDeviceInfo(promise: Promise) {
    val info = Arguments.createMap()
    info.putString("deviceName", deviceName)
    info.putString("ipAddress", NetworkUtils.getLocalIpAddress())
    promise.resolve(info)
  }

  // ---------------------------------------------------------------- Host

  /** Opens the TCP server. Resolves with { deviceName, ipAddress, port, roomId }. */
  @ReactMethod
  fun startLocalServer(promise: Promise) {
    val ip = NetworkUtils.getLocalIpAddress()
    if (ip == null) {
      promise.reject("E_NO_NETWORK", "Connect to Wi-Fi or turn on a hotspot, then try again.")
      return
    }
    val roomId = RoomId.generate()
    try {
      server.start(PORT, roomId)
    } catch (e: Exception) {
      promise.reject("E_SERVER_START", "Could not start the server on port $PORT: ${e.message}", e)
      return
    }
    nsd.register(PORT, roomId, deviceName) // let nearby clients find this host
    val info = Arguments.createMap()
    info.putString("deviceName", deviceName)
    info.putString("ipAddress", ip)
    info.putInt("port", PORT)
    info.putString("roomId", roomId)
    promise.resolve(info)
  }

  @ReactMethod
  fun stopLocalServer(promise: Promise) {
    nsd.unregister()
    server.stop()
    promise.resolve(null)
  }

  @ReactMethod
  fun acceptConnection(peerId: String, promise: Promise) {
    server.accept(peerId)
    promise.resolve(null)
  }

  @ReactMethod
  fun rejectConnection(peerId: String, promise: Promise) {
    server.reject(peerId)
    promise.resolve(null)
  }

  // ---------------------------------------------------------------- Client

  /** Starts searching; each host found arrives as a hostFound event. */
  @ReactMethod
  fun startDiscovery(promise: Promise) {
    nsd.startDiscovery()
    promise.resolve(null)
  }

  @ReactMethod
  fun stopDiscovery(promise: Promise) {
    nsd.stopDiscovery()
    promise.resolve(null)
  }

  /** Starts connecting; progress arrives as connectionStatusChanged events. */
  @ReactMethod
  fun connectToHost(ipAddress: String, port: Int, roomId: String, promise: Promise) {
    client.connect(ipAddress, port, roomId)
    promise.resolve(null)
  }

  // ---------------------------------------------------------------- Calls

  /** Rings the other phone. Progress arrives as callStatusChanged events. */
  @ReactMethod
  fun startVideoCall(promise: Promise) {
    if (!checkCallPermissions(promise)) return
    calls.startCall()
    promise.resolve(null)
  }

  @ReactMethod
  fun acceptCall(promise: Promise) {
    if (!checkCallPermissions(promise)) return
    calls.acceptCall()
    promise.resolve(null)
  }

  @ReactMethod
  fun rejectCall(promise: Promise) {
    calls.rejectCall()
    promise.resolve(null)
  }

  @ReactMethod
  fun endCall(promise: Promise) {
    calls.endCall()
    promise.resolve(null)
  }

  /** JS asks first (the popup); this is a final check so the camera never opens without it. */
  private fun checkCallPermissions(promise: Promise): Boolean {
    val granted =
        hasPermission(Manifest.permission.CAMERA) && hasPermission(Manifest.permission.RECORD_AUDIO)
    if (!granted) {
      promise.reject("E_PERMISSION", "Camera and microphone permission are needed for video calls.")
    }
    return granted
  }

  // ---------------------------------------------------------------- Camera and microphone

  @ReactMethod
  fun toggleCamera(promise: Promise) {
    webRtc.setCameraEnabled(!webRtc.mediaState.cameraEnabled)
    emitMediaState()
    promise.resolve(mediaStateMap())
  }

  @ReactMethod
  fun toggleMicrophone(promise: Promise) {
    webRtc.setMicrophoneEnabled(!webRtc.mediaState.microphoneEnabled)
    emitMediaState()
    promise.resolve(mediaStateMap())
  }

  @ReactMethod
  fun switchCamera(promise: Promise) {
    if (!webRtc.isMediaStarted) {
      promise.resolve(mediaStateMap())
      return
    }
    webRtc.switchCamera {
      emitMediaState()
      promise.resolve(mediaStateMap())
    }
  }

  private fun hasPermission(permission: String): Boolean =
      ContextCompat.checkSelfPermission(reactApplicationContext, permission) ==
          PackageManager.PERMISSION_GRANTED

  private fun mediaStateMap(): WritableMap {
    val state = webRtc.mediaState
    return Arguments.createMap().apply {
      putBoolean("microphoneEnabled", state.microphoneEnabled)
      putBoolean("cameraEnabled", state.cameraEnabled)
      putBoolean("usingFrontCamera", state.usingFrontCamera)
    }
  }

  private fun emitMediaState() = emit("mediaStateChanged", mediaStateMap())

  // ---------------------------------------------------------------- Both

  /** Host: removes the connected client. Client: leaves the host's room. */
  @ReactMethod
  fun disconnect(promise: Promise) {
    client.disconnect()
    server.disconnectPeer()
    promise.resolve(null)
  }

  /** Called when the app is closing or reloading: release the port and sockets. */
  override fun invalidate() {
    reactApplicationContext.removeLifecycleEventListener(this)
    calls.release()
    nsd.release()
    client.release()
    server.stop()
    super.invalidate()
  }

  // ---------------------------------------------------------------- Events to JS

  private fun emit(eventName: String, payload: WritableMap) {
    reactApplicationContext.emitDeviceEvent(eventName, payload)
  }

  private fun peerMap(peerId: String, name: String): WritableMap =
      Arguments.createMap().apply {
        putString("peerId", peerId)
        putString("deviceName", name)
      }

  private fun emitStatus(status: String, peer: WritableMap? = null, reason: String? = null) {
    val payload = Arguments.createMap()
    payload.putString("status", status)
    if (peer != null) payload.putMap("peer", peer)
    if (reason != null) payload.putString("reason", reason)
    emit("connectionStatusChanged", payload)
  }

  /** What the host's server reports, turned into events for JS. */
  private inner class ServerEvents : SignalingServer.Listener {
    override fun onJoinRequest(peerId: String, deviceName: String) {
      emit("connectionRequest", Arguments.createMap().apply { putMap("peer", peerMap(peerId, deviceName)) })
    }

    override fun onPeerConnected(peerId: String, deviceName: String) {
      emitStatus("connected", peerMap(peerId, deviceName))
    }

    override fun onPeerDisconnected(reason: String) {
      calls.onSignalingLost()
      emitStatus("disconnected", reason = reason)
    }

    override fun onMessage(message: JSONObject) = calls.onMessage(message)
  }

  /** What the client reports, turned into events for JS. */
  private inner class ClientEvents : SignalingClient.Listener {
    override fun onStatus(status: String, hostName: String?, reason: String?) {
      // Losing the host ends the call, same as on the host's side. (Short Wi-Fi blips
      // don't get here: TCP waits 10 s, and the call has its own 15 s grace.)
      // The client then reconnects to the room by itself, so a new call can be made.
      if (status == "reconnecting" || status == "disconnected" || status == "failed") {
        calls.onSignalingLost()
      }
      val peer = hostName?.let { peerMap(it, it) }
      emitStatus(status, peer, reason)
    }

    override fun onMessage(message: JSONObject) = calls.onMessage(message)
  }

  /** What the call manager reports, turned into events for JS. */
  private inner class CallEvents : CallManager.Listener {
    override fun onCallStatus(status: String, reason: String?) {
      emit(
          "callStatusChanged",
          Arguments.createMap().apply {
            putString("status", status)
            if (reason != null) putString("reason", reason)
          })
    }

    override fun onMediaStateChanged() = emitMediaState()
  }

  /** What NSD discovery reports, turned into events for JS. */
  private inner class DiscoveryEvents : NsdHelper.Listener {
    override fun onHostFound(
        id: String,
        deviceName: String,
        ipAddress: String,
        port: Int,
        roomId: String
    ) {
      val host =
          Arguments.createMap().apply {
            putString("id", id)
            putString("deviceName", deviceName)
            putString("ipAddress", ipAddress)
            putInt("port", port)
            putString("roomId", roomId)
          }
      emit("hostFound", Arguments.createMap().apply { putMap("host", host) })
    }

    override fun onHostLost(id: String) {
      emit("hostLost", Arguments.createMap().apply { putString("id", id) })
    }

    override fun onDiscoveryError(message: String) {
      emit(
          "discoveryStatusChanged",
          Arguments.createMap().apply {
            putString("status", "error")
            putString("error", message)
          })
    }

    override fun onRegistrationError(message: String) {
      emit(
          "error",
          Arguments.createMap().apply {
            putString("code", "E_NSD_REGISTER")
            putString("message", message)
          })
    }
  }

  companion object {
    const val NAME = "LinkLocal"
    const val PORT = 8888
  }
}
