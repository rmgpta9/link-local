import { MockLinkLocalService } from './MockLinkLocalService';
import type { LinkLocalService } from './types';

/**
 * Single instance used by the whole app. When the Kotlin module is added,
 * this is the only place that switches from the mock to the native service.
 */
export const linkLocalService: LinkLocalService = new MockLinkLocalService();

export type {
  LinkLocalService,
  LinkLocalEvents,
  LinkLocalEventName,
} from './types';
