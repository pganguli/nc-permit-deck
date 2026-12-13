import { useMemo, useState } from 'preact/hooks';
import type { CategoryMastery } from '../../domain/models';
import { startOfLocalDay } from '../../domain/progressRules';
import { homeView } from '../../state/selectors';
import { openDrill, openKnowledgeTest, openStudy } from '../actions';
import { Card, Dialog, formatDate, plural } from '../components';
import { routeHref, useServices, useSubscription, useRepoNow } from '../hooks';
import { Icon } from '../icons';
import { InstallCard } from '../install';

export function HomeScreen() {
  const services = useServices();
  const { repo, exam } = services;
  const now = useRepoNow();
  useSubscription(exam);
  const view = useMemo(() => homeView(repo, now), [repo, now]);
  const examInProgress = exam.state.phase === 'inProgress';
  const nothingToday = view.reviewsDueCount + view.newCardsTodayCount === 0;

  return (
    <div class="screen stack-20">
      <header class="row-between">
        <div class="stack-4 grow">
          <h1 class="headline-lg">NC Permit Deck</h1>
          <p class="body-md muted">
            {view.readinessPct == null
              ? 'Take a practice test to estimate your readiness'
              : view.readinessTestCount === 1
                ? `Readiness = your last practice test score (target ${view.passPercent}%)`
                : `Readiness = average of your last ${view.readinessTestCount} practice tests (target ${view.passPercent}%)`}
          </p>
        </div>
        <ReadinessRing pct={view.readinessPct} passPercent={view.passPercent} />
      </header>

      <TestDateRow testDateMillis={view.testDateMillis} daysUntilTest={view.daysUntilTest} />

      <Card class="pad-20 stack-12">
        <h2 class="title-md navy">
          {nothingToday
            ? "You're caught up for today"
            : `Today: ${plural(view.reviewsDueCount, '%d review', '%d reviews')} · ${view.newCardsTodayCount} new`}
        </h2>
        <button type="button" class="btn btn-accent btn-lg" onClick={() => openStudy(services, null)}>
          <Icon name="cards" size={18} />
          Study flashcards
        </button>
        {examInProgress ? (
          <a class="btn btn-navy btn-lg" href={routeHref('tests')}>
            <Icon name="play" size={18} />
            Resume test in progress
          </a>
        ) : (
          <button type="button" class="btn btn-outline-navy btn-lg" onClick={() => openKnowledgeTest(services)}>
            <Icon name="quiz" size={18} />
            Take a practice test
          </button>
        )}
      </Card>

      {view.topWeakCategory && <WeakTopicCallout mastery={view.topWeakCategory} onClick={() => openDrill(services, view.topWeakCategory!.category)} />}

      <InstallCard />

      <section class="stack-10" aria-labelledby="topics-heading">
        <h2 id="topics-heading" class="title-md navy">
          Study by handbook topic
        </h2>
        <Card class="list">
          <a class="list-row" href={routeHref('signs')}>
            <span class="icon-tile">
              <Icon name="traffic" size={20} />
            </span>
            <span class="grow">
              <span class="title-sm navy block">Road signs &amp; key numbers</span>
              <span class="body-sm muted block">Visual sign guide and quick facts</span>
            </span>
            <Icon name="chevronRight" class="muted" />
          </a>
          {view.categoryMasteries.map((m) => (
            <button key={m.category.id} type="button" class="list-row" onClick={() => openStudy(services, m.category)}>
              <span class="grow">
                <span class="body-lg block">{m.category.title}</span>
                <span class="body-sm muted block">{m.category.source}</span>
              </span>
              <span class="label-md accent nowrap">
                {m.dueCards} due · {m.newCards} new
              </span>
              <Icon name="chevronRight" class="muted" />
            </button>
          ))}
        </Card>
      </section>
    </div>
  );
}

function ReadinessRing({ pct, passPercent }: { pct: number | null; passPercent: number }) {
  const r = 28;
  const c = 2 * Math.PI * r;
  const passing = (pct ?? 0) >= passPercent;
  return (
    <div class="ring" role="img" aria-label={pct == null ? 'Readiness not measured yet' : `Readiness: ${pct}%`}>
      <svg viewBox="0 0 64 64" width="64" height="64" aria-hidden="true">
        <circle cx="32" cy="32" r={r} fill="none" stroke="var(--accent-container)" stroke-width="6" />
        {pct != null && (
          <circle
            cx="32"
            cy="32"
            r={r}
            fill="none"
            stroke={passing ? 'var(--good)' : 'var(--accent)'}
            stroke-width="6"
            stroke-linecap="round"
            stroke-dasharray={`${(pct / 100) * c} ${c}`}
            transform="rotate(-90 32 32)"
          />
        )}
      </svg>
      <span class="ring-label">{pct == null ? '—' : `${pct}%`}</span>
    </div>
  );
}

function toInputDate(ms: number): string {
  const d = new Date(ms);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

function fromInputDate(value: string): number | null {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
  return m ? new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3])).getTime() : null;
}

function TestDateRow({ testDateMillis, daysUntilTest }: { testDateMillis: number | null; daysUntilTest: number | null }) {
  const { repo } = useServices();
  const [open, setOpen] = useState(false);
  const [draft, setDraft] = useState('');
  const dateText = testDateMillis == null ? null : formatDate(testDateMillis);
  const title =
    dateText == null
      ? 'Set your DMV test date'
      : daysUntilTest == null
        ? `Test date ${dateText} has passed — tap to update`
        : daysUntilTest === 0
          ? 'Your test is today — good luck!'
          : `Test in ${plural(daysUntilTest, '%d day', '%d days')} (${dateText})`;

  const save = (millis: number | null) => {
    repo.updateSettings({ testDateMillis: millis == null ? null : startOfLocalDay(millis) });
    setOpen(false);
  };

  return (
    <>
      <button
        type="button"
        class="tinted-row"
        onClick={() => {
          setDraft(testDateMillis == null ? '' : toInputDate(testDateMillis));
          setOpen(true);
        }}
      >
        <Icon name="calendar" class="navy" />
        <span class="grow">
          <span class="title-sm navy block">{title}</span>
          <span class="body-sm muted block">Reviews are scheduled to finish before your test</span>
        </span>
      </button>
      <Dialog
        open={open}
        onClose={() => setOpen(false)}
        title="Your DMV test date"
        labelledBy="test-date-title"
        actions={
          <>
            {testDateMillis != null && (
              <button type="button" class="btn btn-text" onClick={() => save(null)}>
                Clear
              </button>
            )}
            <button type="button" class="btn btn-text" onClick={() => setOpen(false)}>
              Cancel
            </button>
            <button
              type="button"
              class="btn btn-accent"
              disabled={fromInputDate(draft) == null}
              onClick={() => save(fromInputDate(draft))}
            >
              Save
            </button>
          </>
        }
      >
        <label class="field">
          <span class="label-md muted">Test date</span>
          <input
            type="date"
            value={draft}
            min={toInputDate(Date.now())}
            onInput={(e) => setDraft((e.target as HTMLInputElement).value)}
          />
        </label>
      </Dialog>
    </>
  );
}

function WeakTopicCallout({ mastery, onClick }: { mastery: CategoryMastery; onClick: () => void }) {
  return (
    <button type="button" class="callout callout-hard" onClick={onClick}>
      <span class="grow stack-2">
        <span class="label-mono hard block">
          {mastery.accuracyPct != null ? `NEEDS FOCUS · ${mastery.accuracyPct}% exam accuracy` : 'NEEDS FOCUS'}
        </span>
        <span class="title-sm navy block">{mastery.category.title}</span>
      </span>
      <span class="label-lg navy">Drill</span>
      <Icon name="chevronRight" class="navy" />
    </button>
  );
}
