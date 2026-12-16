import { NativeModules } from 'react-native';
import type { HostInfo, MediaState } from '../../types/session';

/**
 * Typed access to the Kotlin module (android/.../bridge/LinkLocalModule.kt).
 * Each function here must match a @ReactMethod there.
 */
export interface NativeDeviceInfo {
  deviceName: string;
  /** null when the phone is not on Wi-Fi and not running a hotspot. */
  ipAddress: string | null;
}

export interface LinkLocalNativeModule {
  getDeviceInfo(): Promise<NativeDeviceInfo>;

  // Host
  startLocalServer(): Promise<HostInfo>;
  stopLocalServer(): Promise<void>;
  acceptConnection(peerId: string): Promise<void>;
  rejectConnection(peerId: string): Promise<void>;

  // Client
  startDiscovery(): Promise<void>;
  stopDiscovery(): Promise<void>;
  connectToHost(ipAddress: string, port: number, roomId: string): Promise<void>;

  // Calls
  startVideoCall(): Promise<void>;
  acceptCall(): Promise<void>;
  rejectCall(): Promise<void>;
  endCall(): Promise<void>;

  // Camera and microphone (during a call)
  toggleCamera(): Promise<MediaState>;
  toggleMicrophone(): Promise<MediaState>;
  switchCamera(): Promise<MediaState>;

  // Both
  disconnect(): Promise<void>;
}

/** Events the Kotlin module sends (see LinkLocalModule.kt). */
export const NATIVE_EVENTS = [
  'connectionRequest',
  'connectionStatusChanged',
  'hostFound',
  'hostLost',
  'discoveryStatusChanged',
  'error',
  'mediaStateChanged',
  'callStatusChanged',
] as const;

/** undefined when the native module isn't available (e.g. in Jest tests). */
export const LinkLocalNative: LinkLocalNativeModule | undefined =
  NativeModules.LinkLocal;
