import { generateRoomId } from '../src/utils/roomId';
import { isValidRoomId, validateManualHost } from '../src/utils/validation';

test('generated room IDs are valid', () => {
  for (let i = 0; i < 50; i += 1) {
    expect(isValidRoomId(generateRoomId())).toBe(true);
  }
});

test('manual host input is validated', () => {
  expect(validateManualHost('192.168.1.24', '8888', 'k7p2qx')).toEqual({});
  const errors = validateManualHost('192.168.1.300', '80', 'abc');
  expect(errors.ipAddress).toBeDefined();
  expect(errors.port).toBeDefined();
  expect(errors.roomId).toBeDefined();
});
