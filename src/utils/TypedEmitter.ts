/**
 * Minimal typed event emitter. Every `on` returns its own unsubscribe function,
 * so callers can't forget which handler to remove (no duplicate listeners).
 */
export class TypedEmitter<Events extends Record<string, unknown>> {
  private handlers: {
    [K in keyof Events]?: Set<(payload: Events[K]) => void>;
  } = {};

  on<K extends keyof Events>(
    event: K,
    handler: (payload: Events[K]) => void,
  ): () => void {
    const set = this.handlers[event] ?? new Set<(payload: Events[K]) => void>();
    set.add(handler);
    this.handlers[event] = set;
    return () => {
      set.delete(handler);
    };
  }

  emit<K extends keyof Events>(event: K, payload: Events[K]): void {
    this.handlers[event]?.forEach(handler => handler(payload));
  }

  removeAll(): void {
    this.handlers = {};
  }
}
