import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { AppButton, VideoView } from '../../components';
import { useSession } from '../../context/SessionContext';
import { useBlockHardwareBack } from '../../hooks/useBlockHardwareBack';
import { useCallTimer } from '../../hooks/useCallTimer';
import { colors } from '../../theme';

/**
 * Remote video fills the screen, local preview sits in the corner.
 * Both are native video views (VideoView) drawing the WebRTC streams.
 */
export function CallScreen() {
  const { state, actions, usesRealCamera } = useSession();
  const { media, callStatus } = state;
  const isActive = callStatus === 'active';
  const isReconnecting = callStatus === 'reconnecting';
  // Keeps counting through a brief drop.
  const timer = useCallTimer(isActive || isReconnecting);

  // The call must be ended with the End button so everything is released.
  useBlockHardwareBack();

  return (
    <SafeAreaView style={styles.container}>
      <View style={styles.remoteVideo}>
        {usesRealCamera && (isActive || isReconnecting) ? (
          <VideoView stream="remote" style={StyleSheet.absoluteFill} />
        ) : (
          <Text style={styles.videoText}>
            {state.peer?.deviceName ?? 'Remote'} video
          </Text>
        )}
        <Text style={styles.status}>
          {isActive
            ? timer
            : isReconnecting
            ? `Reconnecting... ${timer}`
            : 'Connecting...'}
        </Text>

        <View style={styles.localVideo}>
          {media.cameraEnabled && usesRealCamera ? (
            <VideoView
              stream="local"
              mirror={media.usingFrontCamera}
              overlay
              style={StyleSheet.absoluteFill}
            />
          ) : (
            <Text style={styles.videoText}>
              {media.cameraEnabled ? 'You' : 'Camera off'}
            </Text>
          )}
        </View>
      </View>

      <View style={styles.controls}>
        <View style={styles.flex}>
          <AppButton
            title={media.microphoneEnabled ? 'Mute' : 'Unmute'}
            variant="outline"
            onPress={actions.toggleMicrophone}
          />
        </View>
        <View style={styles.flex}>
          <AppButton
            title={media.cameraEnabled ? 'Camera Off' : 'Camera On'}
            variant="outline"
            onPress={actions.toggleCamera}
          />
        </View>
        <View style={styles.flex}>
          <AppButton
            title="Switch"
            variant="outline"
            onPress={actions.switchCamera}
          />
        </View>
      </View>
      <AppButton title="End Call" variant="danger" onPress={actions.endCall} />
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: colors.callBackground,
    padding: 12,
  },
  remoteVideo: {
    flex: 1,
    backgroundColor: '#333333',
    borderRadius: 8,
    alignItems: 'center',
    justifyContent: 'center',
  },
  localVideo: {
    position: 'absolute',
    top: 12,
    right: 12,
    width: 100,
    height: 140,
    backgroundColor: '#555555',
    borderRadius: 6,
    overflow: 'hidden',
    alignItems: 'center',
    justifyContent: 'center',
  },
  videoText: { color: colors.onCall, fontSize: 14 },
  // Drawn over the bottom of the video, so it stays readable.
  status: {
    position: 'absolute',
    bottom: 12,
    color: colors.onCall,
    fontSize: 14,
    backgroundColor: 'rgba(0,0,0,0.5)',
    paddingHorizontal: 8,
    paddingVertical: 2,
    borderRadius: 4,
  },
  controls: { flexDirection: 'row', gap: 8, marginVertical: 12 },
  flex: { flex: 1 },
});
