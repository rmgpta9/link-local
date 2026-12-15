import {
  initialSessionState,
  sessionReducer,
} from '../src/context/sessionReducer';

const peer = { peerId: 'p1', deviceName: 'Pixel' };

test('accepting a request clears it and marks the peer connected', () => {
  let state = sessionReducer(initialSessionState, {
    type: 'connectionRequest',
    payload: { peer },
  });
  expect(state.pendingRequest).toEqual(peer);

  state = sessionReducer(state, {
    type: 'connectionStatusChanged',
    payload: { status: 'connected', peer },
  });
  expect(state.pendingRequest).toBeNull();
  expect(state.peer).toEqual(peer);
});

test('reconnecting shows a message that clears once connected again', () => {
  let state = sessionReducer(initialSessionState, {
    type: 'connectionStatusChanged',
    payload: {
      status: 'reconnecting',
      reason: 'Reconnecting (attempt 1 of 5)...',
    },
  });
  expect(state.notice).toBe('Reconnecting (attempt 1 of 5)...');
  state = sessionReducer(state, {
    type: 'connectionStatusChanged',
    payload: { status: 'connected', peer },
  });
  expect(state.notice).toBeNull();
});

test('a dropped connection also ends any call', () => {
  let state = sessionReducer(initialSessionState, {
    type: 'callStatusChanged',
    payload: { status: 'active' },
  });
  state = sessionReducer(state, {
    type: 'connectionStatusChanged',
    payload: { status: 'disconnected', reason: 'Network lost' },
  });
  expect(state.callStatus).toBe('idle');
  expect(state.peer).toBeNull();
  expect(state.notice).toBe('Network lost');
});

test('discovered hosts are de-duplicated by id', () => {
  const host = {
    id: 'h1',
    deviceName: 'A',
    ipAddress: '10.0.0.2',
    port: 8888,
    roomId: 'ABC234',
  };
  let state = sessionReducer(initialSessionState, {
    type: 'hostFound',
    payload: { host },
  });
  state = sessionReducer(state, {
    type: 'hostFound',
    payload: { host: { ...host, port: 9000 } },
  });
  expect(state.discoveredHosts).toHaveLength(1);
  expect(state.discoveredHosts[0].port).toBe(9000);
});
