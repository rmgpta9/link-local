import { NativeModules } from 'react-native';

/**
 * Typed access to the Kotlin module (android/.../bridge/LinkLocalModule.kt).
 * Each function here must match a @ReactMethod there.
 */
export interface NativeDeviceInfo {
  deviceName: string;
  /** null when the phone is not on Wi-Fi and not running a hotspot. */
  ipAddress: string | null;
}

interface LinkLocalNativeModule {
  getDeviceInfo(): Promise<NativeDeviceInfo>;
}

/** undefined when the native module isn't available (e.g. in Jest tests). */
export const LinkLocalNative: LinkLocalNativeModule | undefined =
  NativeModules.LinkLocal;
