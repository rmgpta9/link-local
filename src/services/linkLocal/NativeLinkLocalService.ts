import { DeviceEventEmitter } from 'react-native';
import type { HostInfo, ManualHostInput } from '../../types/session';
import { MockLinkLocalService } from './MockLinkLocalService';
import { LinkLocalNativeModule, NATIVE_EVENTS } from './nativeModule';
import type { LinkLocalEvents } from './types';

/**
 * Uses the Kotlin module for what is built so far, and the simulation for the rest.
 *
 *   Real (Kotlin):  hosting, host discovery (NSD), join requests, accept/reject,
 *                   connect, disconnect, reconnect, camera + microphone
 *   Simulated:      the call itself between the two phones (Stage 5)
 *
 * As each stage lands, more methods move here from the mock.
 */
export class NativeLinkLocalService extends MockLinkLocalService {
  readonly usesRealCamera = true;

  constructor(private readonly native: LinkLocalNativeModule) {
    super();
    // Forward Kotlin events to the app. Subscribed once, for the app's lifetime
    // (this service is a single shared instance), so listeners are never duplicated.
    NATIVE_EVENTS.forEach(name => {
      DeviceEventEmitter.addListener(name, payload =>
        this.emitter.emit(name, payload as LinkLocalEvents[typeof name]),
      );
    });

    // Whenever a call is over (ended, rejected, or the connection dropped),
    // release the camera and microphone. One rule, so no path can leak them.
    this.emitter.on('callStatusChanged', ({ status }) => {
      if (status === 'idle' || status === 'ended') {
        this.releaseMedia();
      }
    });
    this.emitter.on('connectionStatusChanged', ({ status }) => {
      if (status === 'disconnected' || status === 'failed') {
        this.releaseMedia();
      }
    });
  }

  private releaseMedia(): void {
    this.native.stopLocalMedia().catch(() => undefined);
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
    this.emitter.emit('callStatusChanged', { status: 'idle' });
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

  async disconnect(): Promise<void> {
    this.emitter.emit('callStatusChanged', { status: 'idle' });
    await this.native.disconnect();
  }

  // ---------- Calling ----------
  // The camera and mic are real (Stage 4). Ringing and the connection to the
  // other phone are still simulated by the parent class until Stage 5.

  async startVideoCall(): Promise<void> {
    await this.native.startLocalMedia();
    await super.startVideoCall();
  }

  async acceptCall(): Promise<void> {
    await this.native.startLocalMedia();
    await super.acceptCall();
  }

  async toggleCamera(): Promise<void> {
    await this.native.toggleCamera(); // Kotlin emits mediaStateChanged
  }

  async toggleMicrophone(): Promise<void> {
    await this.native.toggleMicrophone();
  }

  async switchCamera(): Promise<void> {
    await this.native.switchCamera();
  }
}
