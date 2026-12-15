import { requireNativeComponent, ViewStyle, StyleProp } from 'react-native';

interface VideoViewProps {
  /** "local" = your camera, "remote" = the other phone's video (Stage 5). */
  stream: 'local' | 'remote';
  /** Flip left-right, so the front camera looks like a mirror. */
  mirror?: boolean;
  /** Draw above other video (the small preview over the full-screen video). */
  overlay?: boolean;
  style?: StyleProp<ViewStyle>;
}

/**
 * The Kotlin view from VideoViewManager.kt ("LinkLocalVideoView").
 * It draws the WebRTC video with the GPU; React Native only sets its size and props.
 */
export const VideoView =
  requireNativeComponent<VideoViewProps>('LinkLocalVideoView');
