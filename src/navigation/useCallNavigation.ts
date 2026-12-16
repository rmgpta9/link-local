import { StackActions } from '@react-navigation/native';
import { useEffect } from 'react';
import { useSession } from '../context/SessionContext';
import { navigationRef } from './navigationRef';
import type { RootStackParamList } from './types';

const CALL_ROUTES: Array<keyof RootStackParamList> = [
  'IncomingCall',
  'OutgoingCall',
  'Call',
];

/**
 * The call screens follow `callStatus`, whichever device or event changed it
 * (a button here, the other phone hanging up, a dropped network).
 */
export function useCallNavigation(): void {
  const {
    state: { callStatus, mode },
  } = useSession();

  useEffect(() => {
    if (!navigationRef.isReady()) {
      return;
    }
    const current = navigationRef.getCurrentRoute()?.name;

    switch (callStatus) {
      case 'incoming':
        if (current !== 'IncomingCall') {
          navigationRef.navigate('IncomingCall');
        }
        break;
      case 'outgoing':
        if (current !== 'OutgoingCall') {
          navigationRef.navigate('OutgoingCall');
        }
        break;
      case 'connecting':
      case 'active':
      case 'reconnecting':
        if (current === 'IncomingCall' || current === 'OutgoingCall') {
          navigationRef.dispatch(StackActions.replace('Call'));
        } else if (current !== 'Call') {
          navigationRef.navigate('Call');
        }
        break;
      case 'idle':
      case 'ended':
        if (current && CALL_ROUTES.includes(current) && mode) {
          navigationRef.dispatch(
            StackActions.popTo(mode === 'host' ? 'Host' : 'Client'),
          );
        }
        break;
    }
  }, [callStatus, mode]);
}
