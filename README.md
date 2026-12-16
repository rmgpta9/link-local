# LinkLocal

Peer-to-peer video calling between two Android phones on the **same Wi-Fi or hotspot**, with
**no internet, no cloud and no external server**. One phone hosts a room, the other finds it
and joins, then they make a two-way audio/video call directly to each other.

Built with **React Native (TypeScript)** and a **native Android layer in Kotlin**
(signaling server, discovery, WebRTC, camera and audio).

## Features

| | |
|---|---|
| **Host mode** | Starts a local TCP signaling server (port 8888), generates a 6-character room ID, shows the IP / port / room ID, advertises itself over NSD, and accepts or rejects join requests |
| **Client mode** | Finds hosts automatically (NSD) or connects by typing the IP, port and room ID; reconnects by itself after a network drop |
| **Calling** | Call request → accept / reject → WebRTC audio + video, direct phone-to-phone using **local host ICE candidates only** (no STUN / TURN) |
| **Call controls** | Mute / unmute, camera on / off, front / rear switch, end call from either side |
| **Lifecycle** | 15 s grace for brief call drops, signaling reconnect, camera paused in the background, mic muted during audio interruptions (e.g. a phone call), permission denial with a path to Settings, full resource release |

## Tech stack

- React Native 0.81.5 (New Architecture), React 19, TypeScript
- React Navigation 7 (native stack)
- Kotlin native module + native video view component
- WebRTC: `io.getstream:stream-webrtc-android` 1.3.10
- Android NSD (mDNS) for discovery, plain TCP sockets for signaling

Full list with reasons: [docs/DEPENDENCIES.md](docs/DEPENDENCIES.md)

## Documentation

| Document | Contents |
|---|---|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Architecture diagram, signaling sequence diagram, call state diagram, threading |
| [docs/CONNECTION_AND_LIFECYCLE.md](docs/CONNECTION_AND_LIFECYCLE.md) | Discovery, joining, dead-connection detection, reconnect, call drops, background / foreground, audio focus, permissions, resource release |
| [docs/LIMITATIONS.md](docs/LIMITATIONS.md) | Known limitations and workarounds |
| [docs/DEPENDENCIES.md](docs/DEPENDENCIES.md) | Dependencies, platform APIs and permissions |

### At a glance

```mermaid
sequenceDiagram
  participant C as Client
  participant H as Host
  C->>H: join {roomId}
  H-->>C: join_accepted
  C->>H: call_request
  H-->>C: call_accepted
  C->>H: offer (SDP)
  H-->>C: answer (SDP)
  C-)H: ice candidates (both ways)
  Note over C,H: audio + video flow directly phone ↔ phone
  C->>H: end_call (either side)
```

## Install the APK

Download `LinkLocal.apk` from the submission and install it on both phones
(allow "Install unknown apps" when asked). It runs on **Android 7.0 (API 24) or newer**
and includes builds for ARM phones and x86_64 emulators.

## How to use

1. Connect both phones to the **same Wi-Fi**, or turn on a hotspot on one phone and connect the other to it.
2. **Phone A** → *Start as Host* → *Start Hosting*. It shows its IP address and room ID.
3. **Phone B** → *Join as Client*. Phone A appears under *Available Hosts* within a few seconds → select it → *Connect*.
   If it doesn't appear, use *Manual Connect* with Phone A's IP, port `8888` and room ID.
4. **Phone A** → *Accept*.
5. **Phone B** → *Join Video Call*, allow camera and microphone. **Phone A** → *Accept*, allow camera and microphone.
6. Use *Mute*, *Camera Off*, *Switch* and *End Call* on either phone.

## Build from source

### Prerequisites

- Node.js 20 or newer
- JDK 17
- Android Studio with Android SDK Platform 36, Build-Tools and NDK 27.1 (installed by the Gradle build if missing)
- An Android phone with USB debugging, or an Android emulator

Follow the official [React Native environment setup](https://reactnative.dev/docs/set-up-your-environment) (Android, "React Native CLI").

### Run in development

```bash
npm install
npm start            # Metro bundler (keep it running)
npm run android      # builds and installs the debug app on the connected device(s)
```

`npm run android` builds only for the connected device's CPU type (`--active-arch-only`), which keeps local builds fast.

### Build the release APK

```bash
cd android
./gradlew assembleRelease "-PreactNativeArchitectures=arm64-v8a,armeabi-v7a,x86_64"
```

Output: `android/app/build/outputs/apk/release/app-release.apk`.
(On Windows PowerShell use `.\gradlew.bat` and keep the quotes around the `-P` argument.)

### Checks

```bash
npx tsc --noEmit   # type check
npm run lint       # ESLint
npm test           # Jest unit tests (reducer, validation, app render)
```

## Testing setups

| Setup | Works? |
|---|---|
| Two Android phones on the same Wi-Fi / hotspot | ✅ Everything, including NSD discovery and two-way video |
| Phone as **host** + emulator as **client** (manual IP) | ✅ Signaling and call flow; two-way video depends on the emulator's network (it sits behind its own NAT) |
| Emulator as host for a real phone | ❌ The phone cannot reach the emulator's private address |

## Project structure

```
src/
  screens/         Home, host/, client/, call/ (Incoming, Outgoing, Call)
  navigation/      Stack navigator; call screens follow the call status
  context/         SessionContext (actions) + sessionReducer (state)
  services/linkLocal/  Service contract, Kotlin-backed service, mock for tests
  components/      Buttons, fields, banners, VideoView
  utils/           Validation, permissions, labels, typed event emitter
android/app/src/main/java/com/linklocal/app/
  bridge/          LinkLocalModule (JS ↔ Kotlin), LinkLocalPackage
  signaling/       TCP server, client, connection, message types, room ID
  discovery/       NSD advertise / discover
  webrtc/          WebRtcManager (camera, mic), CallManager (call + negotiation)
  video/           Native video view (SurfaceViewRenderer)
  network/         Local IP lookup
docs/              Architecture, connection & lifecycle, limitations, dependencies
```

## Troubleshooting

| Problem | Fix |
|---|---|
| Host not listed in *Available Hosts* | The network may block multicast. Use *Manual Connect*, or a phone hotspot. |
| Call stays on "Connecting…" then ends | The network blocks device-to-device traffic (client isolation). Use a home router or a hotspot. |
| No camera / microphone | Allow both in Settings → Apps → LinkLocal → Permissions (the app offers a shortcut). |
| Windows: native build fails with undefined `std::__ndk1` symbols | The Android SDK path contains a space (e.g. `C:\Users\First Last\...`). Create a link without spaces – `mklink /J C:\Android\Sdk "%LOCALAPPDATA%\Android\Sdk"` – set `sdk.dir=C\:\\Android\\Sdk` in `android/local.properties`, delete `android/app/.cxx` and `android/app/build`, and rebuild. |

## Known limitations

One client per host, same local network required, no foreground service (background audio
stops after a while), no ICE restart on IP change, unencrypted (local-only) signaling while
media is always encrypted. Details: [docs/LIMITATIONS.md](docs/LIMITATIONS.md).
