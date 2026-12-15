import { NavigationContainer } from '@react-navigation/native';
import { createNativeStackNavigator } from '@react-navigation/native-stack';
import React from 'react';
import { CallScreen } from '../screens/call/CallScreen';
import { IncomingCallScreen } from '../screens/call/IncomingCallScreen';
import { OutgoingCallScreen } from '../screens/call/OutgoingCallScreen';
import { ClientScreen } from '../screens/client/ClientScreen';
import { HomeScreen } from '../screens/HomeScreen';
import { HostScreen } from '../screens/host/HostScreen';
import { navigationRef } from './navigationRef';
import type { RootStackParamList } from './types';
import { useCallNavigation } from './useCallNavigation';

const Stack = createNativeStackNavigator<RootStackParamList>();

// Call screens have no header and can't be swiped away;
// they are left only through their own buttons.
const callScreenOptions = {
  headerShown: false,
  gestureEnabled: false,
} as const;

function Screens() {
  useCallNavigation();

  return (
    <Stack.Navigator initialRouteName="Home">
      <Stack.Screen
        name="Home"
        component={HomeScreen}
        options={{ headerShown: false }}
      />
      <Stack.Screen
        name="Host"
        component={HostScreen}
        options={{ title: 'Host Mode' }}
      />
      <Stack.Screen
        name="Client"
        component={ClientScreen}
        options={{ title: 'Client Mode' }}
      />
      <Stack.Screen
        name="IncomingCall"
        component={IncomingCallScreen}
        options={callScreenOptions}
      />
      <Stack.Screen
        name="OutgoingCall"
        component={OutgoingCallScreen}
        options={callScreenOptions}
      />
      <Stack.Screen
        name="Call"
        component={CallScreen}
        options={callScreenOptions}
      />
    </Stack.Navigator>
  );
}

export function RootNavigator() {
  return (
    <NavigationContainer ref={navigationRef}>
      <Screens />
    </NavigationContainer>
  );
}
