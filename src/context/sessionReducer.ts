import type { LinkLocalEvents } from '../services/linkLocal';
import type {
  AppMode,
  CallStatus,
  ConnectionStatus,
  DiscoveredHost,
  DiscoveryStatus,
  HostInfo,
  HostStatus,
  MediaState,
  PeerInfo,
} from '../types/session';

export interface SessionState {
  mode: AppMode | null;
  hostStatus: HostStatus;
  hostInfo: HostInfo | null;
  discoveryStatus: DiscoveryStatus;
  discoveredHosts: DiscoveredHost[];
  /** Host: a client waiting for Accept/Reject. */
  pendingRequest: PeerInfo | null;
  connectionStatus: ConnectionStatus;
  peer: PeerInfo | null;
  callStatus: CallStatus;
  media: MediaState;
  /** Last user-facing message (errors, "request rejected", ...). */
  notice: string | null;
}

export const initialSessionState: SessionState = {
  mode: null,
  hostStatus: 'idle',
  hostInfo: null,
  discoveryStatus: 'idle',
  discoveredHosts: [],
  pendingRequest: null,
  connectionStatus: 'disconnected',
  peer: null,
  callStatus: 'idle',
  media: {
    microphoneEnabled: true,
    cameraEnabled: true,
    usingFrontCamera: true,
  },
  notice: null,
};

type EventAction = {
  [K in keyof LinkLocalEvents]: { type: K; payload: LinkLocalEvents[K] };
}[keyof LinkLocalEvents];

export type SessionAction =
  | EventAction
  | { type: 'setMode'; mode: AppMode | null }
  | { type: 'setNotice'; notice: string | null }
  | { type: 'clearDiscoveredHosts' };

export function sessionReducer(
  state: SessionState,
  action: SessionAction,
): SessionState {
  switch (action.type) {
    case 'setMode':
      return action.mode === null
        ? { ...initialSessionState }
        : { ...state, mode: action.mode };

    case 'setNotice':
      return { ...state, notice: action.notice };

    case 'clearDiscoveredHosts':
      return { ...state, discoveredHosts: [] };

    case 'hostStatusChanged': {
      const { status, info, error } = action.payload;
      return {
        ...state,
        hostStatus: status,
        hostInfo: status === 'idle' ? null : info ?? state.hostInfo,
        notice: error ?? state.notice,
      };
    }

    case 'discoveryStatusChanged':
      return {
        ...state,
        discoveryStatus: action.payload.status,
        notice: action.payload.error ?? state.notice,
      };

    case 'hostFound': {
      const { host } = action.payload;
      const others = state.discoveredHosts.filter(h => h.id !== host.id);
      return { ...state, discoveredHosts: [...others, host] };
    }

    case 'hostLost':
      return {
        ...state,
        discoveredHosts: state.discoveredHosts.filter(
          h => h.id !== action.payload.id,
        ),
      };

    case 'connectionRequest':
      // A new request makes any older message ("Request rejected") irrelevant.
      return { ...state, pendingRequest: action.payload.peer, notice: null };

    case 'connectionStatusChanged': {
      const { status, peer, reason } = action.payload;
      const disconnected = status === 'disconnected' || status === 'failed';
      return {
        ...state,
        connectionStatus: status,
        peer: disconnected ? null : peer ?? state.peer,
        pendingRequest:
          status === 'connected' || disconnected ? null : state.pendingRequest,
        callStatus: disconnected ? 'idle' : state.callStatus,
        // Once connected, clear old messages such as "Reconnecting...".
        notice:
          status === 'connected' ? reason ?? null : reason ?? state.notice,
      };
    }

    case 'callStatusChanged':
      return {
        ...state,
        callStatus: action.payload.status,
        notice: action.payload.reason ?? state.notice,
      };

    case 'mediaStateChanged':
      return { ...state, media: action.payload };

    case 'error':
      return { ...state, notice: action.payload.message };

    default:
      return state;
  }
}
