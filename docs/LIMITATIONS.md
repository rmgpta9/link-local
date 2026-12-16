# Known limitations

| Limitation | Why / workaround |
|---|---|
| **One client per host** | The assignment describes a one-to-one call, so the host accepts a single client at a time. Others get "The host is busy". |
| **Both phones must be on the same local network** | By design: no STUN/TURN, so only local (host) addresses are used. A phone hotspot works well. |
| **Some networks block device-to-device traffic** | Office, hotel and guest Wi-Fi often use "client isolation" and block multicast. NSD discovery then finds nothing and the call may not connect. Use a home router or a phone hotspot; manual IP entry covers the discovery part. |
| **No foreground service** | When the app is in the background, Android stops camera access (handled) and, after a while, microphone access. A foreground service with a notification would keep the audio going; it was listed as optional and is not implemented. |
| **IP change during a call** | If a phone's IP address changes mid-call (e.g. switches networks), WebRTC would need an ICE restart, which is not implemented. The call ends after the 15 s grace period and a new call can be made. |
| **Long network loss ends the call** | Drops shorter than ~10 s are survived. Longer drops end the call; the client automatically rejoins the room, so calling again is one tap. |
| **Remote "camera off" shows black** | The other side sees black video rather than a "camera off" label (there is no extra message for media state). |
| **Emulator testing** | An Android emulator sits behind its own NAT (`10.0.2.x`), so it cannot be discovered over NSD or be a host for a real phone. Phone (host) + emulator (client, manual IP) works for signaling; two-way video between them depends on the emulator's network. Two real phones are the reliable setup. |
| **Android only** | As specified. The iOS folder from the template is not used. |
| **Unencrypted signaling** | The TCP signaling is plain JSON on the local network. Media is always encrypted by WebRTC (DTLS-SRTP). The room ID plus manual approval on the host control who joins. |
| **Release APK signing** | The provided APK is signed with the React Native template's debug keystore so it can be installed directly. A Play Store release would use a private release key. |
