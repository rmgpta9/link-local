import React from 'react';
import { ActivityIndicator, StyleSheet, Text } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { AppButton } from '../../components';
import { useSession } from '../../context/SessionContext';
import { useBlockHardwareBack } from '../../hooks/useBlockHardwareBack';
import { colors } from '../../theme';

/** Client: ringing the host until it accepts or rejects. */
export function OutgoingCallScreen() {
  const { state, actions } = useSession();
  useBlockHardwareBack(actions.endCall);

  return (
    <SafeAreaView style={styles.container}>
      <Text style={styles.label}>Calling...</Text>
      <Text style={styles.name}>{state.peer?.deviceName ?? 'Host'}</Text>
      <ActivityIndicator color={colors.primary} style={styles.spinner} />
      <AppButton title="Cancel" variant="danger" onPress={actions.endCall} />
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    justifyContent: 'center',
    padding: 24,
    backgroundColor: colors.background,
  },
  label: { fontSize: 16, color: colors.textMuted, textAlign: 'center' },
  name: {
    fontSize: 26,
    fontWeight: 'bold',
    color: colors.text,
    textAlign: 'center',
    marginTop: 8,
  },
  spinner: { marginVertical: 40 },
});
