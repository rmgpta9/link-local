package com.linklocal.app.signaling

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.json.JSONObject

/**
 * One open TCP connection to the other phone.
 *
 * Messages are JSON objects, one per line ("newline-delimited JSON"):
 *   {"type":"join","roomId":"K7P2QX"}\n
 *
 * Detecting a dead connection: if the other phone loses Wi-Fi, TCP does not tell us
 * quickly. So both sides send {"type":"ping"} every 3 seconds, and if nothing at all
 * arrives for 10 seconds, the read times out and we treat the connection as lost.
 */
class SignalingConnection(private val socket: Socket, private val listener: Listener) {

  interface Listener {
    /** A message arrived (pings are handled here and never passed on). */
    fun onMessage(connection: SignalingConnection, message: JSONObject)

    /** The connection ended, for any reason. Called exactly once. */
    fun onClosed(connection: SignalingConnection, reason: String)
  }

  private val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))

  // One background thread for writing keeps messages in order and off the caller's thread.
  private val sendExecutor = Executors.newSingleThreadExecutor()
  private val pingTimer = Executors.newSingleThreadScheduledExecutor()

  @Volatile private var closed = false

  /** Address of the other phone, e.g. "192.168.1.37". */
  val remoteAddress: String = socket.inetAddress.hostAddress ?: "unknown"

  fun start() {
    socket.soTimeout = READ_TIMEOUT_MS // readLine() throws if nothing arrives for this long
    socket.tcpNoDelay = true // send small messages immediately
    thread(name = "signaling-reader") { readLoop() }
    pingTimer.scheduleWithFixedDelay(
        { send(JSONObject().put("type", "ping")) }, PING_INTERVAL_MS, PING_INTERVAL_MS, TimeUnit.MILLISECONDS)
  }

  /** Queues a message to send. Safe to call from any thread. */
  fun send(message: JSONObject) {
    if (closed) return
    try {
      sendExecutor.execute {
        try {
          writer.write(message.toString())
          writer.newLine()
          writer.flush()
        } catch (e: Exception) {
          close("Connection lost")
        }
      }
    } catch (e: RejectedExecutionException) {
      // Already closing; drop the message.
    }
  }

  /** Sends one last message, then closes (used for "rejected", "leave"). */
  fun sendAndClose(message: JSONObject, reason: String) {
    send(message)
    close(reason)
  }

  /** Closes the connection. Messages queued before this call are still sent first. */
  fun close(reason: String) {
    synchronized(this) {
      if (closed) return
      closed = true
    }
    pingTimer.shutdownNow()
    try {
      // Runs after any messages already queued, so a final "leave" still goes out.
      sendExecutor.execute { closeSocket() }
    } catch (e: RejectedExecutionException) {
      closeSocket()
    }
    sendExecutor.shutdown()
    listener.onClosed(this, reason)
  }

  private fun readLoop() {
    var reason = "Connection closed"
    try {
      val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
      while (!closed) {
        val line = reader.readLine() ?: break // null: the other phone closed the connection
        if (line.isBlank()) continue
        val message = JSONObject(line)
        if (message.optString("type") == "ping") continue // only keeps the connection alive
        listener.onMessage(this, message)
      }
    } catch (e: SocketTimeoutException) {
      reason = "No response from the other device"
    } catch (e: Exception) {
      reason = "Connection lost"
    }
    close(reason)
  }

  private fun closeSocket() {
    try {
      socket.close()
    } catch (e: Exception) {
      // Nothing useful to do; the socket is gone either way.
    }
  }

  companion object {
    private const val PING_INTERVAL_MS = 3_000L
    private const val READ_TIMEOUT_MS = 10_000
  }
}
