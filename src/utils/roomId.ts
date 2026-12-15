// Excludes look-alike characters (0/O, 1/I/L) so the ID is easy to read aloud and type.
const ALPHABET = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789';

export const ROOM_ID_LENGTH = 6;

export function generateRoomId(length: number = ROOM_ID_LENGTH): string {
  let id = '';
  for (let i = 0; i < length; i += 1) {
    id += ALPHABET[Math.floor(Math.random() * ALPHABET.length)];
  }
  return id;
}

export function normalizeRoomId(input: string): string {
  return input.trim().toUpperCase();
}
