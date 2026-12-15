import { ROOM_ID_LENGTH, normalizeRoomId } from './roomId';

const IPV4 =
  /^(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)(\.(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)){3}$/;

export function isValidIpv4(value: string): boolean {
  return IPV4.test(value.trim());
}

export function isValidPort(value: string): boolean {
  if (!/^\d+$/.test(value.trim())) {
    return false;
  }
  const port = Number(value);
  return port >= 1024 && port <= 65535;
}

export function isValidRoomId(value: string): boolean {
  return new RegExp(`^[A-Z0-9]{${ROOM_ID_LENGTH}}$`).test(
    normalizeRoomId(value),
  );
}

export interface ManualHostErrors {
  ipAddress?: string;
  port?: string;
  roomId?: string;
}

export function validateManualHost(
  ip: string,
  port: string,
  roomId: string,
): ManualHostErrors {
  const errors: ManualHostErrors = {};
  if (!isValidIpv4(ip)) {
    errors.ipAddress = 'Enter an IPv4 address, e.g. 192.168.1.24';
  }
  if (!isValidPort(port)) {
    errors.port = 'Port must be between 1024 and 65535';
  }
  if (!isValidRoomId(roomId)) {
    errors.roomId = `Room ID is ${ROOM_ID_LENGTH} letters/digits`;
  }
  return errors;
}
