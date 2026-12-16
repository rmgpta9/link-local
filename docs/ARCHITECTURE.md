# Architecture

LinkLocal is a React Native (TypeScript) app with a native Android layer written in Kotlin.
The UI lives in JavaScript; everything that touches the network, the camera or the
microphone lives in Kotlin.

## Layers

```mermaid
flowchart TB
  subgraph JS["React Native (TypeScript)"]
    Screens["Screens<br/>Home · Host · Client · Incoming / Outgoing / Call"]
    Context["SessionContext + sessionReducer<br/>(single source of app state)"]
    Service["NativeLinkLocalService<br/>(implements the LinkLocalService contract)"]
    VideoView["&lt;VideoView /&gt;<br/>(native UI component)"]
    Screens --> Context --> Service
    Screens --> VideoView
  end

  subgraph Kotlin["Android native (Kotlin)"]
    Module["LinkLocalModule<br/>(@ReactMethod + events)"]
    Server["SignalingServer<br/>(host, TCP port 8888)"]
    Client["SignalingClient<br/>(client, auto-reconnect)"]
    Conn["SignalingConnection<br/>(one socket: JSON lines + ping)"]
    Nsd["NsdHelper<br/>(advertise / discover)"]
    Call["CallManager<br/>(call state machine, WebRTC negotiation)"]
    Rtc["WebRtcManager<br/>(camera, mic, PeerConnectionFactory)"]
    Renderer["RTCVideoView<br/>(SurfaceViewRenderer)"]
    Module --> Server & Client & Nsd & Call
    Server --> Conn
    Client --> Conn
    Call --> Rtc
    Renderer --> Rtc
  end

  Service -- "NativeModules.LinkLocal (methods)" --> Module
  Module -- "DeviceEventEmitter (events)" --> Service
  VideoView -- "LinkLocalVideoView" --> Renderer
```

### JavaScript side (`src/`)

| Folder | What it holds |
|---|---|
| `screens/` | Home, Host, Client, and the three call screens |
| `navigation/` | Native stack navigator; `useCallNavigation` moves between call screens based on `callStatus` |
| `context/` | `SessionContext` (actions + state) and `sessionReducer` (pure, unit-tested) |
| `services/linkLocal/` | `LinkLocalService` contract, `NativeLinkLocalService` (Kotlin-backed), `MockLinkLocalService` (used in Jest tests) |
| `components/` | Small shared UI pieces, including `VideoView` |
| `utils/` | Validation, permissions, status labels, a typed event emitter |

The screens never call Kotlin directly. They call **actions** from `SessionContext`, which
call the **service**; the service's **events** go through the reducer into state, and
screens re-render from state. This keeps one direction of data flow and makes the reducer
testable without a device.

### Kotlin side (`android/app/src/main/java/com/linklocal/app/`)

| File | Responsibility |
|---|---|
| `bridge/LinkLocalModule.kt` | The bridge. `@ReactMethod` functions for JS, events back to JS, app lifecycle (background / foreground), cleanup in `invalidate()` |
| `bridge/LinkLocalPackage.kt` | Registers the module and the video view with React Native |
| `signaling/SignalingConnection.kt` | One TCP socket: newline-delimited JSON, a reader thread, a single writer thread, ping every 3 s, 10 s read timeout |
| `signaling/SignalingServer.kt` | Host: accepts one client, checks the room ID, accept / reject, lets an accepted client rejoin |
| `signaling/SignalingClient.kt` | Client: connects, joins, reconnects up to 5 times after a drop |
| `signaling/Messages.kt` | Every message type in one place |
| `discovery/NsdHelper.kt` | Android NSD (mDNS): host registers `_linklocal._tcp`, client discovers and resolves |
| `webrtc/WebRtcManager.kt` | Camera (Camera2), microphone, `PeerConnectionFactory`, camera switch / toggle, background pause |
| `webrtc/CallManager.kt` | Call state machine, offer / answer / ICE exchange, 15 s reconnect grace, audio routing and audio focus |
| `video/RTCVideoView.kt`, `VideoViewManager.kt` | Native view that draws local or remote video with the GPU |
| `network/NetworkUtils.kt` | Finds the device's Wi-Fi / hotspot IPv4 address |

**Architecture note.** The app runs on React Native 0.81 with the New Architecture enabled.
The custom module is a classic `ReactContextBaseJavaModule`, which the New Architecture runs
through its interop layer. That keeps the Kotlin simple (no codegen specs) while staying
compatible.

## Signaling and call sequence

All signaling travels over **one TCP connection** between the two phones (port 8888),
as one JSON object per line. Media (audio / video) does **not** use this connection: it
flows directly between the phones over WebRTC.

```mermaid
sequenceDiagram
  autonumber
  participant C as Client phone
  participant H as Host phone

  Note over H: Start Hosting → TCP server on :8888,<br/>room ID e.g. K7P2QX, NSD advertises _linklocal._tcp
  C->>H: (NSD) discover + resolve → IP, port, room ID
  C->>H: TCP connect
  C->>H: join {roomId, clientId, deviceName}
  alt wrong room / host busy
    H-->>C: join_rejected {reason}
  else valid
    Note over H: "Pixel 7 wants to connect" → Accept / Reject
    H-->>C: join_accepted {hostName}
  end

  loop every 3 s (both ways)
    C-->>H: ping
    H-->>C: ping
  end

  C->>H: call_request
  Note over H: Incoming call screen
  H-->>C: call_accepted   (or call_rejected {reason})
  C->>H: offer {sdp}
  H-->>C: answer {sdp}
  par trickle ICE (host candidates only)
    C->>H: ice {candidate, sdpMid, sdpMLineIndex}
    H-->>C: ice {candidate, sdpMid, sdpMLineIndex}
  end
  Note over C,H: WebRTC connects directly phone-to-phone → "active"<br/>audio + video over UDP on the local network

  C->>H: end_call   (either side may send it)
  Note over C,H: both release camera, mic, peer connection
```

## Call states

```mermaid
stateDiagram-v2
  [*] --> idle
  idle --> outgoing: startVideoCall()
  idle --> incoming: call_request received
  outgoing --> connecting: call_accepted
  outgoing --> idle: call_rejected / 30 s no answer / cancel
  incoming --> connecting: acceptCall()
  incoming --> idle: rejectCall() / caller hung up
  connecting --> active: WebRTC CONNECTED
  active --> reconnecting: WebRTC DISCONNECTED
  reconnecting --> active: back within 15 s
  reconnecting --> ended: not back within 15 s
  connecting --> ended: WebRTC FAILED
  active --> ended: end_call / endCall()
  ended --> idle
```

## Threading (Kotlin)

| Thread | Used for |
|---|---|
| React Native module thread | `@ReactMethod` calls from JS |
| `signaling-accept` | Host: waits for incoming TCP connections |
| `signaling-reader` (per connection) | Blocking socket reads |
| Single send executor (per connection) | Writes, in order, never on the UI thread |
| Ping scheduler (per connection) | Keep-alive every 3 s |
| `CallManager` executor (single thread) | **Every** call step: button taps, signaling messages and WebRTC callbacks are all posted here, so they run one at a time with no locks |
| WebRTC internal threads | Encoding, decoding, networking (managed by the library) |

`SignalingServer` and `SignalingClient` methods are `@Synchronized` because they are called
from both the module thread and socket threads.
