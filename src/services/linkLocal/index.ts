import { MockLinkLocalService } from './MockLinkLocalService';
import { NativeLinkLocalService } from './NativeLinkLocalService';
import { LinkLocalNative } from './nativeModule';
import type { LinkLocalService } from './types';

/**
 * Single instance used by the whole app: the Kotlin-backed service on a device,
 * the pure simulation where the native module doesn't exist (Jest tests).
 */
export const linkLocalService: LinkLocalService = LinkLocalNative
  ? new NativeLinkLocalService(LinkLocalNative)
  : new MockLinkLocalService();

export type {
  LinkLocalService,
  LinkLocalEvents,
  LinkLocalEventName,
} from './types';
