import type {
  ConnectionStatus,
  DiscoveryStatus,
  HostStatus,
} from '../types/session';

export const HOST_STATUS: Record<HostStatus, string> = {
  idle: 'Not hosting',
  starting: 'Starting...',
  advertising: 'Hosting',
  stopping: 'Stopping...',
  error: 'Error',
};

export const DISCOVERY_STATUS: Record<DiscoveryStatus, string> = {
  idle: 'Not searching',
  searching: 'Searching...',
  error: 'Search failed',
};

export const CONNECTION_STATUS: Record<ConnectionStatus, string> = {
  disconnected: 'Not connected',
  connecting: 'Connecting...',
  awaitingApproval: 'Waiting for host to accept',
  connected: 'Connected',
  reconnecting: 'Reconnecting...',
  failed: 'Connection failed',
};
