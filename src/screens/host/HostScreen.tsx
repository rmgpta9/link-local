import React, { useEffect } from 'react';
import {
  ActivityIndicator,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import {
  AppButton,
  DemoModeBanner,
  NoticeBanner,
  Section,
  StatusText,
} from '../../components';
import { useSession } from '../../context/SessionContext';
import type { RootScreenProps } from '../../navigation/types';
import { colors } from '../../theme';
import { CONNECTION_STATUS, HOST_STATUS } from '../../utils/statusLabels';

export function HostScreen({ navigation }: RootScreenProps<'Host'>) {
  const { state, actions } = useSession();
  const { hostStatus, hostInfo, pendingRequest, peer, connectionStatus } =
    state;
  const isHosting = hostStatus === 'advertising';
  const isBusy = hostStatus === 'starting' || hostStatus === 'stopping';

  // Going back to Home stops the server and disconnects the client.
  useEffect(
    () =>
      navigation.addListener('beforeRemove', () => {
        actions.leaveMode();
      }),
    [navigation, actions],
  );

  return (
    <ScrollView contentContainerStyle={styles.container}>
      <DemoModeBanner />
      <NoticeBanner message={state.notice} onDismiss={actions.clearNotice} />

      <StatusText value={HOST_STATUS[hostStatus]} />

      {isBusy ? <ActivityIndicator color={colors.primary} /> : null}

      {!isHosting && !isBusy ? (
        <AppButton
          testID="start-hosting"
          title="Start Hosting"
          onPress={actions.startHosting}
        />
      ) : null}

      {isHosting && hostInfo ? (
        <>
          <Section title="Connection Details">
            <Row label="Room ID" value={hostInfo.roomId} />
            <Row label="IP Address" value={hostInfo.ipAddress} />
            <Row label="Port" value={String(hostInfo.port)} />
            <Row label="Device" value={hostInfo.deviceName} />
          </Section>

          <Section title="Connection">
            {pendingRequest ? (
              <>
                <Text style={styles.text}>
                  {pendingRequest.deviceName} wants to connect.
                </Text>
                <View style={styles.row}>
                  <View style={styles.flex}>
                    <AppButton
                      title="Reject"
                      variant="danger"
                      onPress={actions.rejectRequest}
                    />
                  </View>
                  <View style={styles.flex}>
                    <AppButton
                      title="Accept"
                      variant="success"
                      onPress={actions.acceptRequest}
                    />
                  </View>
                </View>
              </>
            ) : peer ? (
              <>
                <Text style={styles.text}>
                  {peer.deviceName}: {CONNECTION_STATUS[connectionStatus]}
                </Text>
                <Text style={styles.hint}>
                  Waiting for the client to start a video call.
                </Text>
                <AppButton
                  title="Disconnect"
                  variant="outline"
                  onPress={actions.disconnect}
                />
              </>
            ) : (
              <Text style={styles.hint}>
                Waiting for a client to connect...
              </Text>
            )}
          </Section>

          <AppButton
            title="Stop Hosting"
            variant="danger"
            onPress={actions.stopHosting}
          />
        </>
      ) : null}
    </ScrollView>
  );
}

function Row({ label, value }: { label: string; value: string }) {
  return (
    <View style={styles.infoRow}>
      <Text style={styles.label}>{label}</Text>
      <Text selectable style={styles.value}>
        {value}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { padding: 16, backgroundColor: colors.background, flexGrow: 1 },
  text: { fontSize: 15, color: colors.text, marginBottom: 8 },
  hint: { fontSize: 14, color: colors.textMuted, marginBottom: 8 },
  row: { flexDirection: 'row', gap: 12 },
  flex: { flex: 1 },
  infoRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    paddingVertical: 4,
  },
  label: { fontSize: 15, color: colors.textMuted },
  value: { fontSize: 15, color: colors.text, fontWeight: 'bold' },
});
