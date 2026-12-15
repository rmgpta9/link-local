import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { AppButton } from '../../components';
import { useSession } from '../../context/SessionContext';
import { useBlockHardwareBack } from '../../hooks/useBlockHardwareBack';
import { colors } from '../../theme';

/** Host: a connected client is calling. */
export function IncomingCallScreen() {
  const { state, actions } = useSession();
  // Pressing back rejects the call so the caller is told straight away.
  useBlockHardwareBack(actions.rejectCall);

  return (
    <SafeAreaView style={styles.container}>
      <Text style={styles.label}>Incoming video call</Text>
      <Text style={styles.name}>{state.peer?.deviceName ?? 'Unknown'}</Text>

      <View style={styles.buttons}>
        <View style={styles.flex}>
          <AppButton
            title="Reject"
            variant="danger"
            onPress={actions.rejectCall}
          />
        </View>
        <View style={styles.flex}>
          <AppButton
            title="Accept"
            variant="success"
            onPress={actions.acceptCall}
          />
        </View>
      </View>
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
    marginBottom: 48,
  },
  buttons: { flexDirection: 'row', gap: 16 },
  flex: { flex: 1 },
});
