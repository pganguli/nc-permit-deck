import { useEffect, useState } from 'preact/hooks';
import { Card } from './components';
import { Icon } from './icons';

interface InstallPromptEvent extends Event {
  prompt(): Promise<void>;
  userChoice: Promise<{ outcome: 'accepted' | 'dismissed' }>;
}

let deferredPrompt: InstallPromptEvent | null = null;
const listeners = new Set<() => void>();
const DISMISS_KEY = 'ncpd.ui.installDismissed';

/** Call at startup: browsers fire this once, possibly before any screen renders. */
export function initInstallPrompt() {
  window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault();
    deferredPrompt = e as InstallPromptEvent;
    listeners.forEach((l) => l());
  });
  window.addEventListener('appinstalled', () => {
    deferredPrompt = null;
    listeners.forEach((l) => l());
  });
}

export function isStandalone(): boolean {
  return (
    window.matchMedia?.('(display-mode: standalone)').matches ||
    (navigator as Navigator & { standalone?: boolean }).standalone === true
  );
}

export function isIos(): boolean {
  return (
    /iPad|iPhone|iPod/.test(navigator.userAgent) ||
    (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1)
  );
}

export function isAndroid(): boolean {
  return /Android/i.test(navigator.userAgent);
}

function readDismissed(): boolean {
  try {
    return localStorage.getItem(DISMISS_KEY) === '1';
  } catch {
    return false;
  }
}

/**
 * Suggests installing the app. On iOS this matters most: Safari deletes a site's storage after
 * about a week without a visit, unless the site was added to the Home Screen.
 */
export function InstallCard() {
  const [, setTick] = useState(0);
  const [dismissed, setDismissed] = useState(readDismissed);
  useEffect(() => {
    const l = () => setTick((n) => n + 1);
    listeners.add(l);
    return () => void listeners.delete(l);
  }, []);

  if (dismissed || isStandalone()) return null;
  const ios = isIos();
  // Chrome only fires its install prompt after it judges the site engaging enough, so Android
  // gets the menu steps until then (and in browsers that never fire it, like Firefox).
  const androidHint = !deferredPrompt && !ios && isAndroid();
  if (!deferredPrompt && !ios && !androidHint) return null;

  const dismiss = () => {
    setDismissed(true);
    try {
      localStorage.setItem(DISMISS_KEY, '1');
    } catch {
      /* per-device convenience only */
    }
  };

  return (
    <Card class="pad-20 stack-10 install-card">
      <div class="row-between">
        <h2 class="title-md navy">Install the app</h2>
        <button type="button" class="icon-btn" aria-label="Dismiss" onClick={dismiss}>
          <Icon name="close" size={18} />
        </button>
      </div>
      {ios ? (
        <p class="body-sm muted">
          Tap <Icon name="share" size={16} class="inline-icon" aria-label="Share" /> <strong>Share</strong>, then{' '}
          <strong>Add to Home Screen</strong>. It works offline, and Safari keeps your progress. Without it,
          Safari can erase your progress if you don't visit for a week.
        </p>
      ) : androidHint ? (
        <p class="body-sm muted">
          Open your browser's <strong>⋮</strong> menu and tap <strong>Add to home screen</strong>, then choose{' '}
          <strong>Install</strong>. It opens from your app drawer like any app, even offline.
        </p>
      ) : (
        <>
          <p class="body-sm muted">Open it from your home screen or desktop, even offline. Your progress stays on this device.</p>
          <button
            type="button"
            class="btn btn-accent"
            onClick={async () => {
              const prompt = deferredPrompt;
              if (!prompt) return;
              await prompt.prompt();
              await prompt.userChoice;
              deferredPrompt = null;
              listeners.forEach((l) => l());
            }}
          >
            <Icon name="install" size={18} />
            Install
          </button>
        </>
      )}
    </Card>
  );
}
