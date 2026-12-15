import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { AppButton, DemoModeBanner } from '../components';
import { useSession } from '../context/SessionContext';
import type { RootScreenProps } from '../navigation/types';
import { colors } from '../theme';

export function HomeScreen({ navigation }: RootScreenProps<'Home'>) {
  const { actions } = useSession();

  const startAsHost = () => {
    actions.setMode('host');
    navigation.navigate('Host');
  };

  const joinAsClient = () => {
    actions.setMode('client');
    navigation.navigate('Client');
  };

  return (
    <SafeAreaView style={styles.container}>
      <Text style={styles.title}>LinkLocal</Text>
      <Text style={styles.subtitle}>
        Video call between two phones on the same Wi-Fi or hotspot.
      </Text>

      <DemoModeBanner />

      <View style={styles.buttons}>
        <AppButton
          testID="start-as-host"
          title="Start as Host"
          onPress={startAsHost}
        />
        <AppButton
          testID="join-as-client"
          title="Join as Client"
          variant="outline"
          onPress={joinAsClient}
        />
      </View>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: colors.background,
    justifyContent: 'center',
    padding: 24,
  },
  title: {
    fontSize: 28,
    fontWeight: 'bold',
    color: colors.text,
    textAlign: 'center',
  },
  subtitle: {
    fontSize: 15,
    color: colors.textMuted,
    textAlign: 'center',
    marginTop: 8,
    marginBottom: 32,
  },
  buttons: { gap: 12 },
});
