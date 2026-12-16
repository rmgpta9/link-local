import { DeviceEventEmitter } from 'react-native';
import type { HostInfo, ManualHostInput } from '../../types/session';
import { TypedEmitter } from '../../utils/TypedEmitter';
import { LinkLocalNativeModule, NATIVE_EVENTS } from './nativeModule';
import type {
  LinkLocalEventName,
  LinkLocalEvents,
  LinkLocalService,
} from './types';

/**
 * The real service: every method calls the Kotlin module, and every Kotlin event
 * is passed on to the app. Nothing is simulated.
 */
export class NativeLinkLocalService implements LinkLocalService {
  readonly isMock = false;
  readonly usesRealCamera = true;

  private emitter = new TypedEmitter<LinkLocalEvents>();

  constructor(private readonly native: LinkLocalNativeModule) {
    // Forward Kotlin events to the app. Subscribed once, for the app's lifetime
    // (this service is a single shared instance), so listeners are never duplicated.
    NATIVE_EVENTS.forEach(name => {
      DeviceEventEmitter.addListener(name, payload =>
        this.emitter.emit(name, payload as LinkLocalEvents[typeof name]),
      );
    });
  }

  addListener<K extends LinkLocalEventName>(
    event: K,
    handler: (payload: LinkLocalEvents[K]) => void,
  ): () => void {
    return this.emitter.on(event, handler);
  }

  // ---------- Host ----------

  async startLocalServer(): Promise<HostInfo> {
    this.emitter.emit('hostStatusChanged', { status: 'starting' });
    try {
      const info = await this.native.startLocalServer();
      this.emitter.emit('hostStatusChanged', { status: 'advertising', info });
      return info;
    } catch (e) {
      const error = e instanceof Error ? e.message : String(e);
      this.emitter.emit('hostStatusChanged', { status: 'error', error });
      throw e;
    }
  }

  async stopLocalServer(): Promise<void> {
    this.emitter.emit('hostStatusChanged', { status: 'stopping' });
    await this.native.stopLocalServer();
    this.emitter.emit('hostStatusChanged', { status: 'idle' });
  }

  acceptConnection(peerId: string): Promise<void> {
    return this.native.acceptConnection(peerId);
  }

  rejectConnection(peerId: string): Promise<void> {
    return this.native.rejectConnection(peerId);
  }

  // ---------- Client ----------

  async startDiscovery(): Promise<void> {
    await this.native.startDiscovery();
    this.emitter.emit('discoveryStatusChanged', { status: 'searching' });
  }

  async stopDiscovery(): Promise<void> {
    await this.native.stopDiscovery();
    this.emitter.emit('discoveryStatusChanged', { status: 'idle' });
  }

  connectToHost(target: ManualHostInput): Promise<void> {
    return this.native.connectToHost(
      target.ipAddress,
      target.port,
      target.roomId,
    );
  }

  // ---------- Both ----------

  disconnect(): Promise<void> {
    return this.native.disconnect(); // Kotlin also ends any call
  }

  // ---------- Calling ----------
  // Kotlin sends callStatusChanged and mediaStateChanged as the call progresses.

  startVideoCall(): Promise<void> {
    return this.native.startVideoCall();
  }

  acceptCall(): Promise<void> {
    return this.native.acceptCall();
  }

  rejectCall(): Promise<void> {
    return this.native.rejectCall();
  }

  endCall(): Promise<void> {
    return this.native.endCall();
  }

  async toggleCamera(): Promise<void> {
    await this.native.toggleCamera();
  }

  async toggleMicrophone(): Promise<void> {
    await this.native.toggleMicrophone();
  }

  async switchCamera(): Promise<void> {
    await this.native.switchCamera();
  }
}
