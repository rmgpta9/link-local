import React from 'react';
import { StyleSheet, Text } from 'react-native';
import { useSession } from '../context/SessionContext';
import { colors } from '../theme';

/** Shown while the screens are driven by the simulated service. */
export function DemoModeBanner() {
  const { isDemoMode } = useSession();
  if (!isDemoMode) {
    return null;
  }
  return (
    <Text style={styles.text}>
      Demo mode: host search and video calls are still simulated.
    </Text>
  );
}

const styles = StyleSheet.create({
  text: {
    color: colors.warning,
    fontSize: 13,
    textAlign: 'center',
    marginBottom: 12,
  },
});
