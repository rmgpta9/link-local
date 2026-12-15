import React from 'react';
import { StyleSheet, Text, TouchableOpacity } from 'react-native';
import { colors } from '../theme';

interface Props {
  message: string | null;
  onDismiss: () => void;
}

/** Shows the last error or info message. Tap to hide it. */
export function NoticeBanner({ message, onDismiss }: Props) {
  if (!message) {
    return null;
  }
  return (
    <TouchableOpacity onPress={onDismiss} style={styles.banner}>
      <Text style={styles.text}>{message} (tap to hide)</Text>
    </TouchableOpacity>
  );
}

const styles = StyleSheet.create({
  banner: {
    backgroundColor: '#FFF3E0',
    borderColor: colors.warning,
    borderWidth: 1,
    borderRadius: 6,
    padding: 10,
    marginBottom: 16,
  },
  text: { color: colors.text, fontSize: 14 },
});
