import React, {
  createContext,
  PropsWithChildren,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useReducer,
} from 'react';
import { linkLocalService, LinkLocalEventName } from '../services/linkLocal';
import {
  requestCallPermissions,
  showPermissionHelp,
} from '../utils/permissions';

/** Asks for camera + mic if needed; explains what to do if refused. */
async function hasCallPermissions(): Promise<boolean> {
  if (!linkLocalService.usesRealCamera) {
    return true; // the simulation uses no real camera
  }
  const result = await requestCallPermissions();
  showPermissionHelp(result);
  return result === 'granted';
}
import type {
  AppMode,
  DiscoveredHost,
  ManualHostInput,
} from '../types/session';
import {
  initialSessionState,
  SessionAction,
  sessionReducer,
  SessionState,
} from './sessionReducer';

const EVENT_NAMES: LinkLocalEventName[] = [
  'hostStatusChanged',
  'discoveryStatusChanged',
  'hostFound',
  'hostLost',
  'connectionRequest',
  'connectionStatusChanged',
  'callStatusChanged',
  'mediaStateChanged',
  'error',
];

export interface SessionActions {
  setMode(mode: AppMode | null): void;
  clearNotice(): void;
  /** Stops hosting/discovery, drops any connection and returns to a clean state. */
  leaveMode(): Promise<void>;

  startHosting(): Promise<void>;
  stopHosting(): Promise<void>;
  acceptRequest(): Promise<void>;
  rejectRequest(): Promise<void>;

  startSearching(): Promise<void>;
  stopSearching(): Promise<void>;
  connectToHost(target: ManualHostInput | DiscoveredHost): Promise<void>;
  disconnect(): Promise<void>;

  startVideoCall(): Promise<void>;
  acceptCall(): Promise<void>;
  rejectCall(): Promise<void>;
  endCall(): Promise<void>;
  toggleMicrophone(): Promise<void>;
  toggleCamera(): Promise<void>;
  switchCamera(): Promise<void>;
}

interface SessionContextValue {
  state: SessionState;
  actions: SessionActions;
  isDemoMode: boolean;
  usesRealCamera: boolean;
}

const SessionContext = createContext<SessionContextValue | null>(null);

export function SessionProvider({ children }: PropsWithChildren) {
  const [state, dispatch] = useReducer(sessionReducer, initialSessionState);

  // Exactly one subscription per event for the app's lifetime, removed on unmount.
  useEffect(() => {
    const unsubscribers = EVENT_NAMES.map(name =>
      linkLocalService.addListener(name, payload =>
        dispatch({ type: name, payload } as SessionAction),
      ),
    );
    return () => unsubscribers.forEach(unsubscribe => unsubscribe());
  }, []);

  /** Runs a service call and turns a thrown error into an on-screen notice. */
  const run = useCallback(async (task: () => Promise<unknown>) => {
    try {
      await task();
    } catch (e) {
      const message = e instanceof Error ? e.message : String(e);
      dispatch({ type: 'setNotice', notice: message });
    }
  }, []);

  const actions = useMemo<SessionActions>(
    () => ({
      setMode: mode => dispatch({ type: 'setMode', mode }),
      clearNotice: () => dispatch({ type: 'setNotice', notice: null }),
      leaveMode: () =>
        run(async () => {
          await linkLocalService.endCall().catch(() => undefined);
          await linkLocalService.disconnect().catch(() => undefined);
          await linkLocalService.stopDiscovery().catch(() => undefined);
          await linkLocalService.stopLocalServer().catch(() => undefined);
          dispatch({ type: 'setMode', mode: null });
        }),

      startHosting: () => run(() => linkLocalService.startLocalServer()),
      stopHosting: () => run(() => linkLocalService.stopLocalServer()),
      acceptRequest: () =>
        run(async () => {
          if (state.pendingRequest) {
            await linkLocalService.acceptConnection(
              state.pendingRequest.peerId,
            );
          }
        }),
      rejectRequest: () =>
        run(async () => {
          if (state.pendingRequest) {
            await linkLocalService.rejectConnection(
              state.pendingRequest.peerId,
            );
          }
        }),

      startSearching: () =>
        run(async () => {
          dispatch({ type: 'clearDiscoveredHosts' });
          await linkLocalService.startDiscovery();
        }),
      stopSearching: () => run(() => linkLocalService.stopDiscovery()),
      connectToHost: target =>
        run(async () => {
          await linkLocalService.stopDiscovery();
          await linkLocalService.connectToHost({
            ipAddress: target.ipAddress,
            port: target.port,
            roomId: target.roomId,
          });
        }),
      disconnect: () => run(() => linkLocalService.disconnect()),

      // Both need the camera and mic, so ask for permission first.
      startVideoCall: () =>
        run(async () => {
          if (await hasCallPermissions()) {
            await linkLocalService.startVideoCall();
          }
        }),
      acceptCall: () =>
        run(async () => {
          if (await hasCallPermissions()) {
            await linkLocalService.acceptCall();
          }
        }),
      rejectCall: () => run(() => linkLocalService.rejectCall()),
      endCall: () => run(() => linkLocalService.endCall()),
      toggleMicrophone: () => run(() => linkLocalService.toggleMicrophone()),
      toggleCamera: () => run(() => linkLocalService.toggleCamera()),
      switchCamera: () => run(() => linkLocalService.switchCamera()),
    }),
    [run, state.pendingRequest],
  );

  const value = useMemo(
    () => ({
      state,
      actions,
      isDemoMode: linkLocalService.isMock,
      usesRealCamera: linkLocalService.usesRealCamera,
    }),
    [state, actions],
  );

  return (
    <SessionContext.Provider value={value}>{children}</SessionContext.Provider>
  );
}

export function useSession(): SessionContextValue {
  const context = useContext(SessionContext);
  if (!context) {
    throw new Error('useSession must be used inside <SessionProvider>');
  }
  return context;
}
