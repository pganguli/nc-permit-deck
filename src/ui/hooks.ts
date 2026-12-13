import { createContext } from 'preact';
import { useContext, useEffect, useReducer, useState } from 'preact/hooks';
import type { Repository } from '../data/repository';
import type { ExamController } from '../state/exam';
import type { StudyController } from '../state/study';

export interface AppServices {
  repo: Repository;
  study: StudyController;
  exam: ExamController;
}

export const AppContext = createContext<AppServices>(null as unknown as AppServices);

export const useServices = () => useContext(AppContext);

interface Subscribable {
  subscribe(listener: () => void): () => void;
}

/** Re-renders when `source` notifies; returns a counter that changes each time. */
export function useSubscription(source: Subscribable): number {
  const [version, bump] = useReducer((n: number) => n + 1, 0);
  useEffect(() => source.subscribe(() => bump(0)), [source]);
  return version;
}

/** Re-renders on data changes and when the app returns to the foreground (so "due" counts refresh). */
export function useRepoNow(): number {
  const { repo } = useServices();
  useSubscription(repo);
  const [, bump] = useReducer((n: number) => n + 1, 0);
  useEffect(() => {
    const onVisible = () => document.visibilityState === 'visible' && bump(0);
    document.addEventListener('visibilitychange', onVisible);
    return () => document.removeEventListener('visibilitychange', onVisible);
  }, []);
  return Date.now();
}

export type Route = 'home' | 'study' | 'tests' | 'progress' | 'signs';

const ROUTES: Route[] = ['home', 'study', 'tests', 'progress', 'signs'];

function parseHash(): Route {
  const name = location.hash.replace(/^#\/?/, '');
  return (ROUTES as string[]).includes(name) ? (name as Route) : 'home';
}

export function routeHref(route: Route): string {
  return route === 'home' ? '#/' : `#/${route}`;
}

/** Whether the current page was reached by navigating inside the app (so Back stays in the app). */
let navigatedInApp = false;
export const hasInAppHistory = () => navigatedInApp;

export function useHashRoute(): Route {
  const [route, setRoute] = useState(parseHash);
  useEffect(() => {
    const onChange = () => {
      navigatedInApp = true;
      setRoute(parseHash());
    };
    window.addEventListener('hashchange', onChange);
    return () => window.removeEventListener('hashchange', onChange);
  }, []);
  return route;
}

export function navigate(route: Route) {
  const href = routeHref(route);
  if (location.hash === href || (route === 'home' && location.hash === '')) {
    window.dispatchEvent(new HashChangeEvent('hashchange'));
  } else {
    location.hash = href;
  }
}

/** Keyboard shortcuts that stay out of the way of form fields and open dialogs. */
export function useHotkeys(handler: (e: KeyboardEvent) => boolean | void, deps: unknown[]) {
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.defaultPrevented || e.ctrlKey || e.metaKey || e.altKey) return;
      const t = e.target as HTMLElement | null;
      if (t && (t.closest('input, textarea, select, [contenteditable]') || t.closest('dialog[open]'))) return;
      if (document.querySelector('dialog[open]')) return;
      // Enter/Space on a focused link or button should activate that control, not a shortcut.
      if ((e.key === 'Enter' || e.key === ' ') && t?.closest('a, button, [role="button"], summary')) return;
      if (handler(e) === true) e.preventDefault();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps);
}
