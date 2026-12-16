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
 *
 *  Calls (either phone can be the caller):
 *  Caller → Callee call_request    "I want to video call you"
 *  Callee → Caller call_accepted   or call_rejected {reason}
 *  Caller → Callee offer {sdp}     WebRTC: my media and codecs
 *  Callee → Caller answer {sdp}    WebRTC: my reply to your offer
 *  Both ways       ice {candidate, sdpMid, sdpMLineIndex}  a network address to try
 *  Both ways       end_call        hang up
 */
object Messages {
  const val JOIN = "join"
  const val JOIN_ACCEPTED = "join_accepted"
  const val JOIN_REJECTED = "join_rejected"
  const val LEAVE = "leave"

  const val CALL_REQUEST = "call_request"
  const val CALL_ACCEPTED = "call_accepted"
  const val CALL_REJECTED = "call_rejected"
  const val OFFER = "offer"
  const val ANSWER = "answer"
  const val ICE = "ice"
  const val END_CALL = "end_call"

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

  /** A message with only a type, e.g. simple("end_call"). */
  fun simple(type: String): JSONObject = JSONObject().put("type", type)

  fun callRejected(reason: String): JSONObject =
      JSONObject().put("type", CALL_REJECTED).put("reason", reason)

  /** type is OFFER or ANSWER. */
  fun sdp(type: String, sdp: String): JSONObject = JSONObject().put("type", type).put("sdp", sdp)

  fun ice(candidate: String, sdpMid: String?, sdpMLineIndex: Int): JSONObject =
      JSONObject()
          .put("type", ICE)
          .put("candidate", candidate)
          .put("sdpMid", sdpMid)
          .put("sdpMLineIndex", sdpMLineIndex)
}
