import React, { useEffect, useState } from 'react';
import {
  ActivityIndicator,
  ScrollView,
  StyleSheet,
  Text,
  TouchableOpacity,
} from 'react-native';
import {
  AppButton,
  DemoModeBanner,
  NoticeBanner,
  Section,
  StatusText,
  TextField,
} from '../../components';
import { useSession } from '../../context/SessionContext';
import type { RootScreenProps } from '../../navigation/types';
import { colors } from '../../theme';
import type { DiscoveredHost, ManualHostInput } from '../../types/session';
import { normalizeRoomId } from '../../utils/roomId';
import { CONNECTION_STATUS } from '../../utils/statusLabels';
import { ManualHostErrors, validateManualHost } from '../../utils/validation';

export function ClientScreen({ navigation }: RootScreenProps<'Client'>) {
  const { state, actions } = useSession();
  const { connectionStatus, discoveredHosts, discoveryStatus } = state;

  const [selected, setSelected] = useState<DiscoveredHost | null>(null);
  const [ip, setIp] = useState('');
  const [port, setPort] = useState('8888');
  const [roomId, setRoomId] = useState('');
  const [errors, setErrors] = useState<ManualHostErrors>({});

  const searching = discoveryStatus === 'searching';
  const disconnected =
    connectionStatus === 'disconnected' || connectionStatus === 'failed';
  const waiting =
    connectionStatus === 'connecting' ||
    connectionStatus === 'awaitingApproval' ||
    connectionStatus === 'reconnecting';

  // Going back to Home stops searching and disconnects.
  useEffect(
    () =>
      navigation.addListener('beforeRemove', () => {
        actions.leaveMode();
      }),
    [navigation, actions],
  );

  // Start searching as soon as the screen opens (leaveMode stops it on exit).
  useEffect(() => {
    actions.startSearching();
    // Run once on open only.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Clear the selection if that host is no longer on the list.
  useEffect(() => {
    if (selected && !discoveredHosts.some(h => h.id === selected.id)) {
      setSelected(null);
    }
  }, [discoveredHosts, selected]);

  const connect = (target: ManualHostInput) => {
    actions.connectToHost(target);
  };

  const connectManually = () => {
    const found = validateManualHost(ip, port, roomId);
    setErrors(found);
    if (Object.keys(found).length === 0) {
      connect({
        ipAddress: ip.trim(),
        port: Number(port),
        roomId: normalizeRoomId(roomId),
      });
    }
  };

  return (
    <ScrollView
      contentContainerStyle={styles.container}
      keyboardShouldPersistTaps="handled"
    >
      <DemoModeBanner />
      <NoticeBanner message={state.notice} onDismiss={actions.clearNotice} />

      <StatusText value={CONNECTION_STATUS[connectionStatus]} />

      {disconnected ? (
        <>
          <Section title="Available Hosts">
            {discoveredHosts.map(host => (
              <TouchableOpacity
                key={host.id}
                style={[
                  styles.hostItem,
                  selected?.id === host.id && styles.hostSelected,
                ]}
                onPress={() => setSelected(host)}
              >
                <Text style={styles.hostName}>{host.deviceName}</Text>
                <Text style={styles.hint}>
                  {host.ipAddress}:{host.port} | Room {host.roomId}
                </Text>
              </TouchableOpacity>
            ))}

            {searching ? (
              <ActivityIndicator color={colors.primary} style={styles.gap} />
            ) : null}
            {!searching && discoveredHosts.length === 0 ? (
              <Text style={styles.hint}>No hosts found yet.</Text>
            ) : null}

            <AppButton
              title={searching ? 'Stop Searching' : 'Search for Hosts'}
              variant="outline"
              onPress={
                searching ? actions.stopSearching : actions.startSearching
              }
            />
          </Section>

          <AppButton
            title="Connect"
            disabled={!selected}
            onPress={() => selected && connect(selected)}
          />

          <Text style={styles.or}>or enter host details</Text>

          <Section title="Manual Connect">
            <TextField
              label="IP Address"
              placeholder="192.168.1.24"
              keyboardType="decimal-pad"
              value={ip}
              onChangeText={setIp}
              error={errors.ipAddress}
            />
            <TextField
              label="Port"
              keyboardType="number-pad"
              value={port}
              onChangeText={setPort}
              error={errors.port}
            />
            <TextField
              label="Room ID"
              autoCapitalize="characters"
              maxLength={6}
              value={roomId}
              onChangeText={text => setRoomId(normalizeRoomId(text))}
              error={errors.roomId}
            />
            <AppButton title="Connect" onPress={connectManually} />
          </Section>
        </>
      ) : null}

      {waiting ? (
        <>
          <ActivityIndicator color={colors.primary} style={styles.gap} />
          <AppButton
            title="Cancel"
            variant="outline"
            onPress={actions.disconnect}
          />
        </>
      ) : null}

      {connectionStatus === 'connected' ? (
        <>
          <Text style={styles.text}>
            Connected to {state.peer?.deviceName ?? 'host'}.
          </Text>
          <AppButton
            testID="join-video-call"
            title="Join Video Call"
            onPress={actions.startVideoCall}
          />
          <AppButton
            title="Disconnect"
            variant="outline"
            onPress={actions.disconnect}
          />
        </>
      ) : null}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: {
    padding: 16,
    gap: 12,
    backgroundColor: colors.background,
    flexGrow: 1,
  },
  text: { fontSize: 15, color: colors.text },
  hint: { fontSize: 13, color: colors.textMuted },
  gap: { marginVertical: 8 },
  or: { textAlign: 'center', color: colors.textMuted },
  hostItem: {
    borderWidth: 1,
    borderColor: colors.border,
    borderRadius: 6,
    padding: 10,
    marginBottom: 8,
    backgroundColor: colors.background,
  },
  hostSelected: { borderColor: colors.primary, borderWidth: 2 },
  hostName: { fontSize: 15, fontWeight: 'bold', color: colors.text },
});
