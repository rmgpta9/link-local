# Connection handling and lifecycle

## 1. Finding the host

| Way | How it works |
|---|---|
| **Automatic (NSD)** | The host registers an mDNS service `LinkLocal-<roomId>._linklocal._tcp` on port 8888, with `roomId` and the device name as attributes. Client Mode starts discovery when it opens; each service is resolved to its IP / port and listed. A `MulticastLock` is held only while searching, because many phones drop multicast packets to save battery. Hosts that stop advertising disappear from the list (`onServiceLost`). |
| **Manual** | The user types the host's IP, port and room ID (shown on the host's screen). Inputs are validated before connecting. This is the fallback for networks that block multicast. |

## 2. Joining the room (signaling)

- Transport: plain TCP on port 8888, one JSON object per line (TCP is a byte stream, so the newline marks where each message ends).
- The client sends `join {roomId, clientId, deviceName}`.
  - Wrong room ID → `join_rejected "Wrong room ID"`, connection closed.
  - The host already has a client or a pending request → `join_rejected "The host is busy with another device"` (one client per room).
  - Otherwise the host user sees **Accept / Reject**.
- `clientId` is a random UUID per app run. It lets the host recognise a client that drops and comes back, and let it in again **without asking**.

## 3. Detecting a dead connection

TCP alone may not notice for minutes that the other phone has vanished (Wi-Fi off, out of range).
So:

- both sides send `ping` every **3 s**;
- if **nothing** arrives for **10 s** (socket read timeout), the connection is treated as lost.

## 4. Network drop and reconnect

| Situation | What happens |
|---|---|
| Client loses the host **after being accepted** | Client shows "Reconnecting (attempt n of 5)…", retries every 2 s, up to 5 times. The host recognises the `clientId` and lets it back in automatically. |
| Client never got accepted | No retries: status "Connection failed" with the reason. |
| All 5 retries fail | "Lost connection to the host", status failed. |
| Host stops hosting | Sends `leave`; the client shows "The host ended the connection" and does not retry. |
| Client taps Disconnect | Sends `leave`; the host returns to waiting and forgets that client (it must ask again). |

## 5. During a call

| Situation | What happens |
|---|---|
| Short Wi-Fi blip (WebRTC reports `DISCONNECTED`) | Call moves to **reconnecting** ("Reconnecting… 01:23", timer keeps running). WebRTC retries by itself. Back to **active** if it recovers within **15 s**, otherwise the call ends with "Lost connection to the other phone". |
| WebRTC reports `FAILED` | Call ends on both sides ("Could not connect the video…"). |
| Signaling connection lost (TCP timed out, > ~10 s) | The call ends on both phones. The client then reconnects to the room on its own, so a new call can be started. |
| Either side taps **End Call** | `end_call` is sent; both sides release everything. |
| No answer | The caller gives up after **30 s** ("No answer") and tells the other phone. |
| Callee is already in a call | Replies `call_rejected "The other phone is busy"`. |

**Local network only.** The `PeerConnection` is created with an **empty ICE server list**
(no STUN, no TURN). WebRTC then only gathers *host* candidates – the phone's own Wi-Fi /
hotspot addresses – so media never leaves the local network. This was verified by
logging every candidate: all are `typ host`.

## 6. App lifecycle

| Event | Handling |
|---|---|
| **App goes to the background during a call** | `LifecycleEventListener.onHostPause` → the camera capture is stopped and the video track disabled (the other side sees black, not a frozen frame). Android does not allow background camera use anyway. |
| **App returns to the foreground** | `onHostResume` → the camera restarts, but only if it was paused by us (a user's own "Camera Off" is kept). |
| **Audio interruption** (incoming phone call, alarm, another app) | The app holds **audio focus** (`USAGE_VOICE_COMMUNICATION`) during a call. On focus loss the microphone is muted; when focus returns it is unmuted again – only if the app muted it itself. Verified with a simulated GSM call on the emulator. |
| **Audio routing** | During a call: `MODE_IN_COMMUNICATION` (enables echo cancellation) and the loudspeaker. Restored to normal when the call ends. |
| **Permission denied** | Asked only when starting or accepting a call. First refusal → "tap again to allow". Permanently refused → a dialog with **Open Settings**. Kotlin also re-checks before opening the camera. |
| **App closed / JS reloaded** | `LinkLocalModule.invalidate()` ends the call, releases the camera and mic, stops NSD, closes sockets, stops all executor threads and removes the lifecycle listener. |

## 7. Resource release and listeners

- **One cleanup path per resource.** Every way a call can end (button, remote hang-up, timeout, failure, disconnect, app close) goes through `CallManager.finish()`, which disposes the peer connection, removes the remote video sink, stops the camera and mic, restores audio and abandons audio focus. Each release is safe to call twice.
- **Video views** unplug from the stream and release their GL renderer when React removes them.
- **No duplicate listeners.** Kotlin events are subscribed once for the app's lifetime in the single service instance. Every React subscription (service events, navigation `beforeRemove`, the hardware back button, timers) returns its own unsubscribe function, used in the effect's cleanup.
- **Threads.** Socket reader, writer and ping threads end when their connection closes; the client's reconnect scheduler and the call executor are shut down in `invalidate()`.
