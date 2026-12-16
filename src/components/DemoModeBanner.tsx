import React from 'react';
import { StyleSheet, Text } from 'react-native';
import { useSession } from '../context/SessionContext';
import { colors } from '../theme';

/** Shown only when the Kotlin module is missing (e.g. in Jest tests). */
export function DemoModeBanner() {
  const { isDemoMode } = useSession();
  if (!isDemoMode) {
    return null;
  }
  return (
    <Text style={styles.text}>
      Demo mode: everything on this screen is simulated.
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
