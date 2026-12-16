# Dependencies

Only what the app needs. No cloud SDKs, no Firebase / Supabase, no signaling server.

## JavaScript (package.json)

| Package | Version | Why |
|---|---|---|
| `react` | 19.1.0 | UI library (React Native template) |
| `react-native` | 0.81.5 | The framework; New Architecture enabled |
| `@react-navigation/native` | 7.5.3 | Screen navigation |
| `@react-navigation/native-stack` | 7.21.2 | Stack navigator using real Android screens |
| `react-native-screens` | 4.16.0 | Native screen containers required by the native stack |
| `react-native-safe-area-context` | 5.11.1 | Keeps content clear of the status bar / gesture area |

Dev dependencies are the React Native template defaults: TypeScript, ESLint, Prettier,
Jest, Babel and the React Native CLI.

## Android / Kotlin (android/app/build.gradle)

| Library | Version | Why |
|---|---|---|
| `io.getstream:stream-webrtc-android` | 1.3.10 | Prebuilt Google WebRTC for Android: camera capture (Camera2), audio with echo cancellation, video encoding / decoding, `PeerConnection` (offer / answer / ICE, DTLS-SRTP). Google no longer publishes official Android builds; Stream maintains this one. |
| `com.facebook.react:react-android` | (from RN 0.81.5) | React Native runtime |
| `com.facebook.react:hermes-android` | (from RN 0.81.5) | Hermes JavaScript engine |

## Android platform APIs used (no extra libraries)

| API | Used for |
|---|---|
| `java.net.ServerSocket` / `Socket` | TCP signaling server and client |
| `android.net.nsd.NsdManager` | Host discovery (mDNS / DNS-SD) |
| `WifiManager.MulticastLock` | Receiving discovery packets reliably |
| `java.net.NetworkInterface` | Finding the Wi-Fi / hotspot IP address |
| `AudioManager` | Call audio mode, loudspeaker, audio focus |
| `org.json` | Building and parsing signaling messages |

## Permissions (AndroidManifest.xml)

| Permission | Why | Asked at runtime? |
|---|---|---|
| `INTERNET` | Opening sockets (local network only) | No |
| `CHANGE_WIFI_MULTICAST_STATE` | Multicast lock for NSD discovery | No |
| `CAMERA` | Video in calls | Yes, when starting / accepting a call |
| `RECORD_AUDIO` | Audio in calls | Yes, when starting / accepting a call |
| `MODIFY_AUDIO_SETTINGS` | Call audio mode and speaker | No |
