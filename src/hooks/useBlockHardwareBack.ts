import { useEffect } from 'react';
import { BackHandler } from 'react-native';

/**
 * Swallows the Android back button while mounted (e.g. on call screens, where
 * leaving must go through Accept/Reject/End so the call is cleaned up).
 * An optional handler runs instead of the default back action.
 */
export function useBlockHardwareBack(onBack?: () => void): void {
  useEffect(() => {
    const subscription = BackHandler.addEventListener(
      'hardwareBackPress',
      () => {
        onBack?.();
        return true;
      },
    );
    return () => subscription.remove();
  }, [onBack]);
}
