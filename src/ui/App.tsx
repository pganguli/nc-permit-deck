import { useEffect, useRef } from 'preact/hooks';
import { type IconName, Icon } from './icons';
import { type Route, routeHref, useHashRoute, useServices, useSubscription } from './hooks';
import { HomeScreen } from './screens/Home';
import { ProgressScreen } from './screens/Progress';
import { SignsScreen } from './screens/Signs';
import { StudyScreen } from './screens/Study';
import { TestsScreen } from './screens/Tests';

const TABS: { route: Route; label: string; icon: IconName }[] = [
  { route: 'home', label: 'Home', icon: 'home' },
  { route: 'study', label: 'Study', icon: 'cards' },
  { route: 'tests', label: 'Tests', icon: 'quiz' },
  { route: 'progress', label: 'Progress', icon: 'chart' },
];

export function App() {
  const { repo, study, exam } = useServices();
  const route = useHashRoute();
  useSubscription(repo);
  useSubscription(exam);
  const mainRef = useRef<HTMLElement>(null);

  useEffect(() => {
    // Returning to Study after finishing a session picks up cards that became due since.
    if (route === 'study') study.refreshIfSessionComplete();
    window.scrollTo?.({ top: 0 });
    const titles: Record<Route, string> = {
      home: 'NC Permit Deck',
      study: 'Study · NC Permit Deck',
      tests: 'Practice tests · NC Permit Deck',
      progress: 'Progress · NC Permit Deck',
      signs: 'Signs & key numbers · NC Permit Deck',
    };
    document.title = titles[route];
  }, [route, study]);

  const showNav = route !== 'signs';
  const examInProgress = exam.state.phase === 'inProgress';

  return (
    <div class={`shell${showNav ? '' : ' shell-no-nav'}`}>
      <a class="skip-link" href="#main">
        Skip to content
      </a>
      {showNav && (
        <nav class="nav" aria-label="Main">
          {TABS.map((t) => {
            const active = route === t.route;
            return (
              <a key={t.route} class={`nav-item${active ? ' active' : ''}`} href={routeHref(t.route)} aria-current={active ? 'page' : undefined}>
                <span class="nav-indicator">
                  <Icon name={t.icon} size={22} />
                  {t.route === 'tests' && examInProgress && <span class="nav-dot" aria-label="Test in progress" />}
                </span>
                <span class="nav-label">{t.label}</span>
              </a>
            );
          })}
        </nav>
      )}
      <main id="main" ref={mainRef} tabIndex={-1}>
        {repo.saveFailed && (
          <div class="banner" role="alert">
            <Icon name="warning" size={18} />
            <span>
              This browser isn't saving your progress (private browsing or storage turned off). It will be lost when you
              close this tab.
            </span>
          </div>
        )}
        {route === 'home' && <HomeScreen />}
        {route === 'study' && <StudyScreen />}
        {route === 'tests' && <TestsScreen />}
        {route === 'progress' && <ProgressScreen />}
        {route === 'signs' && <SignsScreen />}
      </main>
    </div>
  );
}
