package com.linklocal.app.signaling

import org.json.JSONObject

/**
 * Every message type sent between the two phones, in one place.
 *
 *  Client → Host   join            {roomId, clientId, deviceName}
 *  Host → Client   join_accepted   {hostName}
 *  Host → Client   join_rejected   {reason}
 *  Both ways       leave           the sender is disconnecting on purpose
 *  Both ways       ping            keep-alive, every 3 s (handled inside SignalingConnection)
 *
 * Later stages add call messages (call_request, offer, answer, ice, end_call).
 */
object Messages {
  const val JOIN = "join"
  const val JOIN_ACCEPTED = "join_accepted"
  const val JOIN_REJECTED = "join_rejected"
  const val LEAVE = "leave"

  fun join(roomId: String, clientId: String, deviceName: String): JSONObject =
      JSONObject()
          .put("type", JOIN)
          .put("roomId", roomId)
          .put("clientId", clientId)
          .put("deviceName", deviceName)

  fun joinAccepted(hostName: String): JSONObject =
      JSONObject().put("type", JOIN_ACCEPTED).put("hostName", hostName)

  fun joinRejected(reason: String): JSONObject =
      JSONObject().put("type", JOIN_REJECTED).put("reason", reason)

  fun leave(): JSONObject = JSONObject().put("type", LEAVE)
}
