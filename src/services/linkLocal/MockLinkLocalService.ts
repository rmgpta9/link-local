import type {
  HostInfo,
  ManualHostInput,
  MediaState,
  PeerInfo,
} from '../../types/session';
import { TypedEmitter } from '../../utils/TypedEmitter';
import { generateRoomId } from '../../utils/roomId';
import { LinkLocalNative } from './nativeModule';
import type {
  LinkLocalEventName,
  LinkLocalEvents,
  LinkLocalService,
} from './types';

/**
 * In-JS simulation of the device layer so the whole UI flow can be clicked
 * through on one device before the Kotlin module exists. It plays the role of
 * the *other* phone: a client that asks to join, or a host that answers.
 *
 * Nothing here touches the network, camera or microphone.
 */
const DEMO_PEER: PeerInfo = {
  peerId: 'demo-peer',
  deviceName: 'Pixel 7 (demo)',
};
const DEFAULT_PORT = 8888;

export class MockLinkLocalService implements LinkLocalService {
  readonly isMock = true;

  private emitter = new TypedEmitter<LinkLocalEvents>();
  private timers = new Set<ReturnType<typeof setTimeout>>();
  private media: MediaState = {
    microphoneEnabled: true,
    cameraEnabled: true,
    usingFrontCamera: true,
  };

  addListener<K extends LinkLocalEventName>(
    event: K,
    handler: (payload: LinkLocalEvents[K]) => void,
  ): () => void {
    return this.emitter.on(event, handler);
  }

  // ---------- Host ----------

  async startLocalServer(): Promise<HostInfo> {
    this.emitter.emit('hostStatusChanged', { status: 'starting' });
    await this.wait(600);

    // Real device name and IP from Kotlin (Stage 1); the rest is still simulated.
    const device = await LinkLocalNative?.getDeviceInfo();
    if (device && !device.ipAddress) {
      const error = 'Connect to Wi-Fi or turn on a hotspot, then try again.';
      this.emitter.emit('hostStatusChanged', { status: 'error', error });
      throw new Error(error);
    }

    const info: HostInfo = {
      deviceName: device?.deviceName ?? 'This device',
      ipAddress: device?.ipAddress ?? '192.168.1.24',
      port: DEFAULT_PORT,
      roomId: generateRoomId(),
    };
    this.emitter.emit('hostStatusChanged', { status: 'advertising', info });
    // Simulate a client finding us and asking to join.
    this.later(5000, () =>
      this.emitter.emit('connectionRequest', { peer: DEMO_PEER }),
    );
    return info;
  }

  async stopLocalServer(): Promise<void> {
    this.clearTimers();
    this.emitter.emit('hostStatusChanged', { status: 'stopping' });
    await this.wait(300);
    this.resetSession('Host stopped');
    this.emitter.emit('hostStatusChanged', { status: 'idle' });
  }

  async acceptConnection(_peerId: string): Promise<void> {
    this.emitter.emit('connectionStatusChanged', {
      status: 'connected',
      peer: DEMO_PEER,
    });
    // Simulate the client starting a video call a few seconds later.
    this.later(4000, () =>
      this.emitter.emit('callStatusChanged', { status: 'incoming' }),
    );
  }

  async rejectConnection(_peerId: string): Promise<void> {
    this.emitter.emit('connectionStatusChanged', {
      status: 'disconnected',
      reason: 'Request rejected',
    });
  }

  // ---------- Client ----------

  async startDiscovery(): Promise<void> {
    this.emitter.emit('discoveryStatusChanged', { status: 'searching' });
    this.later(1200, () =>
      this.emitter.emit('hostFound', {
        host: {
          id: 'demo-host-1',
          deviceName: 'Galaxy S23 (demo)',
          ipAddress: '192.168.1.24',
          port: DEFAULT_PORT,
          roomId: 'K7P2QX',
        },
      }),
    );
    this.later(2600, () =>
      this.emitter.emit('hostFound', {
        host: {
          id: 'demo-host-2',
          deviceName: 'Redmi Note 12 (demo)',
          ipAddress: '192.168.1.37',
          port: DEFAULT_PORT,
          roomId: 'M4RT9B',
        },
      }),
    );
  }

  async stopDiscovery(): Promise<void> {
    this.clearTimers();
    this.emitter.emit('discoveryStatusChanged', { status: 'idle' });
  }

  async connectToHost(target: ManualHostInput): Promise<void> {
    this.clearTimers();
    const host: PeerInfo = {
      peerId: target.ipAddress,
      deviceName: `Host ${target.ipAddress}`,
    };
    this.emitter.emit('connectionStatusChanged', { status: 'connecting' });
    await this.wait(700);
    this.emitter.emit('connectionStatusChanged', {
      status: 'awaitingApproval',
      peer: host,
    });
    this.later(2000, () =>
      this.emitter.emit('connectionStatusChanged', {
        status: 'connected',
        peer: host,
      }),
    );
  }

  // ---------- Both ----------

  async disconnect(): Promise<void> {
    this.clearTimers();
    this.resetSession('Disconnected');
  }

  // ---------- Calling ----------

  async startVideoCall(): Promise<void> {
    this.emitter.emit('callStatusChanged', { status: 'outgoing' });
    this.later(2500, () => {
      this.emitter.emit('callStatusChanged', { status: 'connecting' });
      this.later(1000, () =>
        this.emitter.emit('callStatusChanged', { status: 'active' }),
      );
    });
  }

  async acceptCall(): Promise<void> {
    this.emitter.emit('callStatusChanged', { status: 'connecting' });
    this.later(1000, () =>
      this.emitter.emit('callStatusChanged', { status: 'active' }),
    );
  }

  async rejectCall(): Promise<void> {
    this.clearTimers();
    this.emitter.emit('callStatusChanged', {
      status: 'idle',
      reason: 'Call rejected',
    });
  }

  async endCall(): Promise<void> {
    this.clearTimers();
    this.emitter.emit('callStatusChanged', {
      status: 'ended',
      reason: 'Call ended',
    });
    this.emitter.emit('callStatusChanged', { status: 'idle' });
    this.resetMedia();
  }

  async toggleMicrophone(): Promise<void> {
    this.updateMedia({ microphoneEnabled: !this.media.microphoneEnabled });
  }

  async toggleCamera(): Promise<void> {
    this.updateMedia({ cameraEnabled: !this.media.cameraEnabled });
  }

  async switchCamera(): Promise<void> {
    this.updateMedia({ usingFrontCamera: !this.media.usingFrontCamera });
  }

  // ---------- helpers ----------

  private resetSession(reason: string): void {
    this.emitter.emit('callStatusChanged', { status: 'idle' });
    this.emitter.emit('connectionStatusChanged', {
      status: 'disconnected',
      reason,
    });
    this.resetMedia();
  }

  private resetMedia(): void {
    this.updateMedia({
      microphoneEnabled: true,
      cameraEnabled: true,
      usingFrontCamera: true,
    });
  }

  private updateMedia(patch: Partial<MediaState>): void {
    this.media = { ...this.media, ...patch };
    this.emitter.emit('mediaStateChanged', this.media);
  }

  private later(ms: number, fn: () => void): void {
    const id = setTimeout(() => {
      this.timers.delete(id);
      fn();
    }, ms);
    this.timers.add(id);
  }

  private wait(ms: number): Promise<void> {
    return new Promise(resolve => this.later(ms, resolve));
  }

  private clearTimers(): void {
    this.timers.forEach(clearTimeout);
    this.timers.clear();
  }
}
