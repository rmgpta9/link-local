import { createNavigationContainerRef } from '@react-navigation/native';
import type { RootStackParamList } from './types';

/** Lets state changes (e.g. an incoming call) drive navigation from outside a screen. */
export const navigationRef = createNavigationContainerRef<RootStackParamList>();
