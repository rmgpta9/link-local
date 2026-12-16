/**
 * Domain types shared by the UI, the state layer and the service layer.
 * They describe what the app shows, not how the native layer implements it.
 */

export type AppMode = 'host' | 'client';

/** Lifecycle of the local signaling server on the Host device. */
export type HostStatus =
  | 'idle'
  | 'starting'
  | 'advertising'
  | 'stopping'
  | 'error';

/** Lifecycle of the Client's search for hosts on the local network. */
export type DiscoveryStatus = 'idle' | 'searching' | 'error';

/** Signaling link between the two devices (TCP). */
export type ConnectionStatus =
  | 'disconnected'
  | 'connecting' // socket is opening
  | 'awaitingApproval' // client sent a connection request, host has not answered
  | 'connected'
  | 'reconnecting'
  | 'failed';

/** Video call state on top of an established connection. */
export type CallStatus =
  | 'idle'
  | 'outgoing' // client is ringing the host
  | 'incoming' // host is being rung
  | 'connecting' // accepted, WebRTC is negotiating
  | 'active'
  | 'reconnecting' // brief network drop during a call; ends after 15 s
  | 'ended';

/** Connection details the Host advertises (shown on screen and over NSD). */
export interface HostInfo {
  deviceName: string;
  ipAddress: string;
  port: number;
  roomId: string;
}

/** A Host found by the Client, either via NSD discovery or typed in manually. */
export interface DiscoveredHost {
  id: string;
  deviceName: string;
  ipAddress: string;
  port: number;
  roomId: string;
}

/** A device that asked to join the Host's room. */
export interface PeerInfo {
  peerId: string;
  deviceName: string;
}

export interface MediaState {
  microphoneEnabled: boolean;
  cameraEnabled: boolean;
  usingFrontCamera: boolean;
}

export interface ManualHostInput {
  ipAddress: string;
  port: number;
  roomId: string;
}
