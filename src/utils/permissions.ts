import { Alert, Linking, PermissionsAndroid, Platform } from 'react-native';

/**
 * granted: both allowed.
 * denied:  refused this time; asking again shows the popup again.
 * blocked: "Don't allow" chosen twice (or "Don't ask again"); Android won't show the
 *          popup any more, so the user has to allow it in Settings.
 */
export type PermissionResult = 'granted' | 'denied' | 'blocked';

const CALL_PERMISSIONS = [
  PermissionsAndroid.PERMISSIONS.CAMERA,
  PermissionsAndroid.PERMISSIONS.RECORD_AUDIO,
];

/** Shows Android's permission popup for the camera and microphone if needed. */
export async function requestCallPermissions(): Promise<PermissionResult> {
  if (Platform.OS !== 'android') {
    return 'granted';
  }
  const results = Object.values(
    await PermissionsAndroid.requestMultiple(CALL_PERMISSIONS),
  );
  if (results.every(r => r === PermissionsAndroid.RESULTS.GRANTED)) {
    return 'granted';
  }
  if (results.some(r => r === PermissionsAndroid.RESULTS.NEVER_ASK_AGAIN)) {
    return 'blocked';
  }
  return 'denied';
}

/** Explains why the call can't start, with a shortcut to Settings when needed. */
export function showPermissionHelp(result: PermissionResult): void {
  if (result === 'blocked') {
    Alert.alert(
      'Camera and microphone are off',
      'Allow Camera and Microphone for LinkLocal in Settings, then come back and try again.',
      [
        { text: 'Cancel', style: 'cancel' },
        { text: 'Open Settings', onPress: () => Linking.openSettings() },
      ],
    );
  } else if (result === 'denied') {
    Alert.alert(
      'Permission needed',
      'Video calls need the camera and microphone. Tap the button again to allow them.',
    );
  }
}
