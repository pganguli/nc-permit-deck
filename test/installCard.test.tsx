// @vitest-environment jsdom
import { act, cleanup, render, screen } from '@testing-library/preact';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { InstallCard, initInstallPrompt } from '../src/ui/install';

const setUserAgent = (ua: string) => vi.spyOn(navigator, 'userAgent', 'get').mockReturnValue(ua);
const PIXEL =
  'Mozilla/5.0 (Linux; Android 16; Pixel 8a) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Mobile Safari/537.36';

beforeAll(() => {
  window.matchMedia = ((q: string) => ({ matches: false, media: q })) as unknown as typeof window.matchMedia;
  initInstallPrompt();
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  localStorage.clear();
});

describe('InstallCard', () => {
  it("shows Android menu steps before Chrome's prompt, then a one-tap Install", () => {
    setUserAgent(PIXEL);
    render(<InstallCard />);
    expect(screen.getByText('Add to home screen')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Install' })).toBeNull();

    const prompt = Object.assign(new Event('beforeinstallprompt'), {
      prompt: vi.fn(async () => {}),
      userChoice: Promise.resolve({ outcome: 'accepted' as const }),
    });
    act(() => {
      window.dispatchEvent(prompt);
    });
    expect(screen.getByRole('button', { name: 'Install' })).toBeTruthy();
    expect(screen.queryByText('Add to home screen')).toBeNull();
  });

  it('stays hidden on desktop browsers without an install prompt', () => {
    window.dispatchEvent(new Event('appinstalled')); // clear any captured prompt
    setUserAgent('Mozilla/5.0 (X11; Linux x86_64; rv:140.0) Gecko/20100101 Firefox/140.0');
    render(<InstallCard />);
    expect(screen.queryByText('Install the app')).toBeNull();
  });
});
