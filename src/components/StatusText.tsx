import React from 'react';
import { StyleSheet, Text } from 'react-native';
import { colors } from '../theme';

/** "Status: <value>" line used on the Host and Client screens. */
export function StatusText({ value }: { value: string }) {
  return (
    <Text style={styles.text}>
      Status: <Text style={styles.value}>{value}</Text>
    </Text>
  );
}

const styles = StyleSheet.create({
  text: { fontSize: 15, color: colors.textMuted, marginBottom: 8 },
  value: { color: colors.text, fontWeight: 'bold' },
});
