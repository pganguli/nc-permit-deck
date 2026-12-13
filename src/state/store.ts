/** Minimal observable state holder; screens re-render when it changes (see useStore). */
export class Store<S> {
  private listeners = new Set<() => void>();

  constructor(protected _state: S) {}

  get state(): S {
    return this._state;
  }

  protected setState(next: S) {
    this._state = next;
    for (const l of this.listeners) l();
  }

  protected update(patch: Partial<S>) {
    this.setState({ ...this._state, ...patch });
  }

  subscribe = (listener: () => void): (() => void) => {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  };
}

export type Clock = () => number;
export const systemClock: Clock = () => Date.now();
