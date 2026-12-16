package com.linklocal.app.signaling

import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.json.JSONObject

/**
 * Client side: connects to the Host's TCP server and joins its room.
 *
 * Reconnection: if the connection drops AFTER the host accepted us, we retry
 * up to 5 times, 2 seconds apart. The host recognises our clientId and lets us
 * back in without asking again.
 */
class SignalingClient(private val deviceName: String, private val listener: Listener) {

  interface Listener {
    /** status: connecting | awaitingApproval | connected | reconnecting | disconnected | failed */
    fun onStatus(status: String, hostName: String?, reason: String?)
    /** Any other message from the host (used by later stages). */
    fun onMessage(message: JSONObject)
  }

  private class Target(val ip: String, val port: Int, val roomId: String)

  /** Identifies this phone to the host, so a reconnect is recognised. */
  private val clientId = UUID.randomUUID().toString()
  private val scheduler = Executors.newSingleThreadScheduledExecutor()

  private var target: Target? = null // null when we don't want to be connected
  private var connection: SignalingConnection? = null
  private var accepted = false // accepted at least once, so reconnecting is allowed
  private var hostName: String? = null
  private var attempts = 0

  @Synchronized
  fun connect(ip: String, port: Int, roomId: String) {
    disconnect(notify = false)
    val newTarget = Target(ip, port, roomId)
    target = newTarget
    accepted = false
    hostName = null
    attempts = 0
    listener.onStatus("connecting", null, null)
    openSocket(newTarget)
  }

  /** Leaves on purpose: tells the host, closes, and stops any reconnect attempts. */
  @Synchronized
  fun disconnect(notify: Boolean = true) {
    val hadTarget = target != null
    target = null
    connection?.let {
      connection = null
      it.sendAndClose(Messages.leave(), "Disconnected")
    }
    if (notify && hadTarget) listener.onStatus("disconnected", null, null)
  }

  /** The app is closing: disconnect and stop the reconnect timer thread for good. */
  fun release() {
    disconnect(notify = false)
    scheduler.shutdownNow()
  }

  /** Sends a message to the host (call messages). */
  @Synchronized
  fun send(message: JSONObject) {
    connection?.send(message)
  }

  /** Opens the socket on a background thread (connecting can take a few seconds). */
  private fun openSocket(forTarget: Target) {
    thread(name = "signaling-connect") {
      try {
        val socket = Socket()
        socket.connect(InetSocketAddress(forTarget.ip, forTarget.port), CONNECT_TIMEOUT_MS)
        synchronized(this) {
          if (target !== forTarget) { // the user cancelled while we were connecting
            socket.close()
            return@thread
          }
          val newConnection = SignalingConnection(socket, connectionListener)
          connection = newConnection
          newConnection.start()
          newConnection.send(Messages.join(forTarget.roomId, clientId, deviceName))
          if (!accepted) listener.onStatus("awaitingApproval", null, null)
        }
      } catch (e: Exception) {
        synchronized(this) {
          if (target === forTarget) {
            connectionLost("Could not reach the host at ${forTarget.ip}:${forTarget.port}")
          }
        }
      }
    }
  }

  private val connectionListener =
      object : SignalingConnection.Listener {
        override fun onMessage(connection: SignalingConnection, message: JSONObject) {
          synchronized(this@SignalingClient) {
            if (connection === this@SignalingClient.connection) handleMessage(connection, message)
          }
        }

        override fun onClosed(connection: SignalingConnection, reason: String) {
          synchronized(this@SignalingClient) {
            if (connection !== this@SignalingClient.connection) return // an old connection
            this@SignalingClient.connection = null
            if (target != null) connectionLost(reason)
          }
        }
      }

  private fun handleMessage(connection: SignalingConnection, message: JSONObject) {
    when (message.optString("type")) {
      Messages.JOIN_ACCEPTED -> {
        accepted = true
        attempts = 0
        hostName = message.optString("hostName")
        listener.onStatus("connected", hostName, null)
      }
      Messages.JOIN_REJECTED -> {
        target = null
        this.connection = null
        connection.close("Rejected")
        listener.onStatus("disconnected", null, message.optString("reason", "Request rejected"))
      }
      Messages.LEAVE -> {
        target = null
        this.connection = null
        connection.close("Host left")
        listener.onStatus("disconnected", null, "The host ended the connection")
      }
      else -> listener.onMessage(message)
    }
  }

  /** Decides whether to retry or give up after a failed or dropped connection. */
  private fun connectionLost(reason: String) {
    val currentTarget = target ?: return
    if (!accepted) {
      // Never got in: no point retrying automatically.
      target = null
      listener.onStatus("failed", null, reason)
      return
    }
    if (attempts >= MAX_RECONNECT_ATTEMPTS) {
      target = null
      listener.onStatus("failed", null, "Lost connection to the host")
      return
    }
    attempts++
    listener.onStatus("reconnecting", hostName, "Reconnecting (attempt $attempts of $MAX_RECONNECT_ATTEMPTS)...")
    scheduler.schedule(
        {
          synchronized(this) { if (target === currentTarget) openSocket(currentTarget) }
        },
        RECONNECT_DELAY_MS,
        TimeUnit.MILLISECONDS)
  }

  companion object {
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val RECONNECT_DELAY_MS = 2_000L
    private const val MAX_RECONNECT_ATTEMPTS = 5
  }
}
