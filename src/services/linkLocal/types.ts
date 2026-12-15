import type {
  CallStatus,
  ConnectionStatus,
  DiscoveredHost,
  DiscoveryStatus,
  HostInfo,
  HostStatus,
  ManualHostInput,
  MediaState,
  PeerInfo,
} from '../../types/session';

/**
 * Events the service pushes to the UI. The native Kotlin module will emit the
 * same event names and payloads, so the UI does not change when it replaces the mock.
 */
// A type alias (not an interface) so it satisfies TypedEmitter's Record constraint
// without an index signature that would widen every payload to `unknown`.
export type LinkLocalEvents = {
  hostStatusChanged: { status: HostStatus; info?: HostInfo; error?: string };
  discoveryStatusChanged: { status: DiscoveryStatus; error?: string };
  hostFound: { host: DiscoveredHost };
  hostLost: { id: string };
  /** Host only: a client asked to join the room. */
  connectionRequest: { peer: PeerInfo };
  connectionStatusChanged: {
    status: ConnectionStatus;
    /** Host: the connected client. Client: the host it is connected to. */
    peer?: PeerInfo;
    reason?: string;
  };
  callStatusChanged: { status: CallStatus; reason?: string };
  mediaStateChanged: MediaState;
  error: { code: string; message: string };
};

export type LinkLocalEventName = keyof LinkLocalEvents;

/** Contract between the UI and the device layer (mock today, Kotlin module next). */
export interface LinkLocalService {
  /** True for the in-JS simulation; the UI shows a "Demo mode" banner. */
  readonly isMock: boolean;
  /** True when calls use the phone's real camera and microphone. */
  readonly usesRealCamera: boolean;

  // Host mode
  startLocalServer(): Promise<HostInfo>;
  stopLocalServer(): Promise<void>;
  acceptConnection(peerId: string): Promise<void>;
  rejectConnection(peerId: string): Promise<void>;

  // Client mode
  startDiscovery(): Promise<void>;
  stopDiscovery(): Promise<void>;
  connectToHost(target: ManualHostInput): Promise<void>;

  // Both
  disconnect(): Promise<void>;

  // Calling
  startVideoCall(): Promise<void>;
  acceptCall(): Promise<void>;
  rejectCall(): Promise<void>;
  endCall(): Promise<void>;
  toggleMicrophone(): Promise<void>;
  toggleCamera(): Promise<void>;
  switchCamera(): Promise<void>;

  addListener<K extends LinkLocalEventName>(
    event: K,
    handler: (payload: LinkLocalEvents[K]) => void,
  ): () => void;
}
