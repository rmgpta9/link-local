package com.linklocal.app.signaling

import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import org.json.JSONObject

/**
 * Host side: a small TCP server that accepts ONE client into the room.
 *
 * Flow:
 *  1. A client connects and sends "join" with the room ID.
 *  2. Wrong room ID or host busy → "join_rejected" and the connection is closed.
 *  3. Otherwise the request is shown on screen (onJoinRequest) until the user taps
 *     Accept or Reject.
 *  4. If an accepted client drops and reconnects (same clientId), it is let back in
 *     automatically, without asking again.
 *
 * Methods are @Synchronized because they are called from both the JavaScript thread
 * (button taps) and the socket threads (incoming messages).
 */
class SignalingServer(private val hostName: String, private val listener: Listener) {

  interface Listener {
    fun onJoinRequest(peerId: String, deviceName: String)
    fun onPeerConnected(peerId: String, deviceName: String)
    fun onPeerDisconnected(reason: String)
    /** Any other message from the connected client (used by later stages). */
    fun onMessage(message: JSONObject)
  }

  /** A client and what it told us in its "join" message. */
  private class Peer(val connection: SignalingConnection, val clientId: String, val deviceName: String)

  private var serverSocket: ServerSocket? = null
  private var roomId = ""

  private var pending: Peer? = null // waiting for Accept/Reject
  private var connected: Peer? = null // accepted and in the room
  private var acceptedClientId: String? = null // remembered so a dropped client can rejoin

  val isRunning: Boolean
    @Synchronized get() = serverSocket != null

  /** Opens the port and starts accepting connections. Throws IOException if the port is busy. */
  @Synchronized
  fun start(port: Int, roomId: String) {
    stop()
    this.roomId = roomId
    val socket = ServerSocket()
    socket.reuseAddress = true // lets us reopen the same port right after stopping
    socket.bind(InetSocketAddress(port))
    serverSocket = socket
    thread(name = "signaling-accept") { acceptLoop(socket) }
  }

  /** Disconnects everyone and closes the port. */
  @Synchronized
  fun stop() {
    disconnectPeer()
    pending?.let {
      pending = null
      it.connection.sendAndClose(Messages.joinRejected("Host stopped"), "Host stopped")
    }
    serverSocket?.close()
    serverSocket = null
  }

  @Synchronized
  fun accept(peerId: String) {
    val peer = pending?.takeIf { it.clientId == peerId } ?: return
    pending = null
    connected = peer
    acceptedClientId = peer.clientId
    peer.connection.send(Messages.joinAccepted(hostName))
    listener.onPeerConnected(peer.clientId, peer.deviceName)
  }

  @Synchronized
  fun reject(peerId: String) {
    val peer = pending?.takeIf { it.clientId == peerId } ?: return
    pending = null // cleared first, so onClosed below ignores this connection
    peer.connection.sendAndClose(Messages.joinRejected("The host rejected your request"), "Rejected")
    listener.onPeerDisconnected("Request rejected")
  }

  /** Removes the connected client on purpose (it will not be let back in automatically). */
  @Synchronized
  fun disconnectPeer() {
    acceptedClientId = null
    val peer = connected ?: return
    connected = null
    peer.connection.sendAndClose(Messages.leave(), "Disconnected")
    listener.onPeerDisconnected("Disconnected")
  }

  /** Sends a message to the connected client (used by later stages). */
  @Synchronized
  fun send(message: JSONObject) {
    connected?.connection?.send(message)
  }

  private fun acceptLoop(server: ServerSocket) {
    while (!server.isClosed) {
      val socket =
          try {
            server.accept() // waits here until a client connects
          } catch (e: IOException) {
            break // the server socket was closed by stop()
          }
      // Until it sends "join", the connection is not linked to any peer.
      SignalingConnection(socket, connectionListener).start()
    }
  }

  private val connectionListener =
      object : SignalingConnection.Listener {
        override fun onMessage(connection: SignalingConnection, message: JSONObject) {
          synchronized(this@SignalingServer) { handleMessage(connection, message) }
        }

        override fun onClosed(connection: SignalingConnection, reason: String) {
          synchronized(this@SignalingServer) { handleClosed(connection, reason) }
        }
      }

  private fun handleMessage(connection: SignalingConnection, message: JSONObject) {
    if (connected?.connection === connection) {
      if (message.optString("type") == Messages.LEAVE) {
        connected = null
        acceptedClientId = null
        connection.close("Client left")
        listener.onPeerDisconnected("The client disconnected")
      } else {
        listener.onMessage(message)
      }
      return
    }

    if (message.optString("type") != Messages.JOIN) return
    val clientId = message.optString("clientId")
    val deviceName = message.optString("deviceName", "Unknown device")

    when {
      message.optString("roomId") != roomId ->
          connection.sendAndClose(Messages.joinRejected("Wrong room ID"), "Wrong room ID")

      // A client we already accepted is reconnecting after a network drop.
      clientId == acceptedClientId -> {
        connected?.connection?.close("Replaced by reconnect")
        connected = Peer(connection, clientId, deviceName)
        connection.send(Messages.joinAccepted(hostName))
        listener.onPeerConnected(clientId, deviceName)
      }

      connected != null || pending != null ->
          connection.sendAndClose(Messages.joinRejected("The host is busy with another device"), "Busy")

      else -> {
        pending = Peer(connection, clientId, deviceName)
        listener.onJoinRequest(clientId, deviceName)
      }
    }
  }

  private fun handleClosed(connection: SignalingConnection, reason: String) {
    when (connection) {
      pending?.connection -> {
        pending = null
        listener.onPeerDisconnected("The client cancelled the request")
      }
      connected?.connection -> {
        // Unexpected drop: keep acceptedClientId so the client can rejoin automatically.
        connected = null
        listener.onPeerDisconnected(reason)
      }
      // Otherwise it's a connection we already dealt with; nothing to do.
    }
  }
}
