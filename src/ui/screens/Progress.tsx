import { useRef, useState } from 'preact/hooks';
import { buildAnkiBlob, deliverFile } from '../../data/files';
import type { CategoryMastery, ExamAttempt } from '../../domain/models';
import { isPassingScore, scorePercent } from '../../domain/progressRules';
import { progressView } from '../../state/selectors';
import { openDrill, openStudy } from '../actions';
import { Card, Dialog, formatDate, formatDateTime, ProgressBar } from '../components';
import { useRepoNow, useServices } from '../hooks';
import { Icon } from '../icons';

export function ProgressScreen() {
  const services = useServices();
  const { repo, study, exam } = services;
  const now = useRepoNow();
  const view = progressView(repo, now);
  const [resetOpen, setResetOpen] = useState(false);
  const [sheetId, setSheetId] = useState<string | null>(null);
  const sheet = view.categoryMasteries.find((m) => m.category.id === sheetId);

  return (
    <div class="screen stack-20">
      <header class="stack-4">
        <h1 class="headline-lg">Progress</h1>
        <p class="body-md muted">Tap a topic to study its cards or drill it.</p>
      </header>

      <Card class="stats">
        <Stat value={view.overallAccuracyPct == null ? '—' : `${view.overallAccuracyPct}%`} label="Exam accuracy" />
        <Stat value={`${view.totalReviewed}/${view.totalCards}`} label="Studied" />
        <Stat value={String(view.weakTopicCount)} label="Weak topics" highlight={view.weakTopicCount > 0} />
      </Card>

      <section class="stack-10" aria-labelledby="topics-title">
        <h2 id="topics-title" class="title-md navy">
          Topics (weakest first)
        </h2>
        <Card class="list">
          {view.categoryMasteries.map((m) => (
            <TopicRow key={m.category.id} m={m} passPercent={view.passPercent} onClick={() => setSheetId(m.category.id)} />
          ))}
        </Card>
      </section>

      <section class="stack-10" aria-labelledby="recent-title">
        <h2 id="recent-title" class="title-md navy">
          Recent tests
        </h2>
        {view.examAttempts.length === 0 ? (
          <p class="body-md muted">No tests completed yet.</p>
        ) : (
          <Card class="list">
            {view.examAttempts.slice(0, 5).map((a) => (
              <AttemptRow key={a.id} a={a} passPercent={view.passPercent} topic={view.categoriesById.get(a.categoryFilter ?? '')?.shortTitle} />
            ))}
          </Card>
        )}
      </section>

      <BackupCard />
      <AnkiCard />

      <div class="center">
        <button type="button" class="btn btn-text danger" onClick={() => setResetOpen(true)}>
          Reset all progress
        </button>
      </div>

      <Dialog
        open={resetOpen}
        onClose={() => setResetOpen(false)}
        labelledBy="reset-title"
        title="Reset progress?"
        actions={
          <>
            <button type="button" class="btn btn-text" onClick={() => setResetOpen(false)}>
              Cancel
            </button>
            <button
              type="button"
              class="btn btn-danger"
              onClick={() => {
                setResetOpen(false);
                exam.returnToLobby();
                repo.resetAllProgress();
                study.selectCategory(null);
              }}
            >
              Reset
            </button>
          </>
        }
      >
        <p class="body-md">Clears flashcard intervals, weak-topic stats, and test history on this device.</p>
      </Dialog>

      <Dialog
        open={sheet != null}
        onClose={() => setSheetId(null)}
        variant="sheet"
        labelledBy="sheet-title"
        title={sheet?.category.title}
      >
        {sheet && (
          <div class="stack-12">
            <p class="body-md muted">
              {sheet.category.source} · Mastered {sheet.masteredCards}/{sheet.totalCards}
            </p>
            <button
              type="button"
              class="btn btn-accent btn-lg"
              onClick={() => {
                setSheetId(null);
                openStudy(services, sheet.category);
              }}
            >
              Study flashcards
            </button>
            <button
              type="button"
              class="btn btn-outline btn-lg"
              onClick={() => {
                setSheetId(null);
                openDrill(services, sheet.category);
              }}
            >
              Take a 10-question drill
            </button>
          </div>
        )}
      </Dialog>
    </div>
  );
}

function Stat({ value, label, highlight }: { value: string; label: string; highlight?: boolean }) {
  return (
    <div class="stat">
      <span class={`headline-sm bold ${highlight ? 'hard' : 'navy'}`}>{value}</span>
      <span class="body-sm muted">{label}</span>
    </div>
  );
}

function TopicRow({ m, passPercent, onClick }: { m: CategoryMastery; passPercent: number; onClick: () => void }) {
  const color = m.needsAttention ? 'var(--hard)' : m.masteryPct >= passPercent ? 'var(--good)' : 'var(--accent)';
  const label = m.needsAttention
    ? `Needs focus (${m.accuracyPct ?? m.masteryPct}%)`
    : m.accuracyPct != null
      ? `${m.accuracyPct}% on exams`
      : `${m.masteryPct}% memorized`;
  return (
    <button type="button" class="list-row topic-row" onClick={onClick}>
      <span class="row-between full">
        <span class="title-sm grow">{m.category.title}</span>
        <span class="label-md nowrap" style={{ color }}>
          {label}
        </span>
        <Icon name="chevronRight" class="muted" />
      </span>
      <ProgressBar value={m.masteryPct / 100} color={color} label={`${m.category.title}: ${m.masteryPct}% memorized`} thick />
    </button>
  );
}

const MODE_LABEL = {
  OFFICIAL_25: 'Practice knowledge test',
  SIGNS_TEST: 'Practice signs test',
  WEAK_TOPIC_DRILL: 'Weak-topic drill',
  CATEGORY_DRILL: 'Drill',
} as const;

function AttemptRow({ a, passPercent, topic }: { a: ExamAttempt; passPercent: number; topic: string | undefined }) {
  const pct = scorePercent(a.correctCount, a.totalQuestions);
  const passed = isPassingScore(a.correctCount, a.totalQuestions, passPercent);
  const when = formatDateTime(a.timestamp);
  return (
    <div class="list-row static">
      <span class="grow">
        <span class="title-sm block">
          {a.mode === 'CATEGORY_DRILL' ? `Drill: ${topic ?? 'Topic'}` : MODE_LABEL[a.mode]}
        </span>
        <span class="body-sm muted block">
          {a.answeredCount < a.totalQuestions ? `${when} · answered ${a.answeredCount} of ${a.totalQuestions}` : when}
        </span>
      </span>
      <span class={`label-lg bold nowrap ${passed ? 'good' : 'again'}`}>
        {a.correctCount} / {a.totalQuestions} ({pct}%)
      </span>
    </div>
  );
}

type Notice = { tone: 'good' | 'again'; text: string } | null;

function BackupCard() {
  const { repo, study, exam } = useServices();
  const fileInput = useRef<HTMLInputElement>(null);
  const [notice, setNotice] = useState<Notice>(null);
  const [pending, setPending] = useState<{ data: unknown; exportedAt: string | null } | null>(null);

  const save = async () => {
    const backup = repo.exportBackup(Date.now());
    const blob = new Blob([JSON.stringify(backup, null, 1)], { type: 'application/json' });
    const day = new Date().toISOString().slice(0, 10);
    const delivered = await deliverFile(blob, `nc-permit-deck-backup-${day}.json`);
    if (delivered) setNotice({ tone: 'good', text: 'Backup saved. Keep the file somewhere safe, like cloud storage or email.' });
  };

  const choose = async (file: File | undefined) => {
    if (!file) return;
    try {
      const data = JSON.parse(await file.text());
      const exportedAt = typeof data?.exportedAt === 'string' ? data.exportedAt : null;
      setPending({ data, exportedAt });
    } catch {
      setNotice({ tone: 'again', text: "That file couldn't be read. Choose a backup saved from this app." });
    } finally {
      if (fileInput.current) fileInput.current.value = '';
    }
  };

  const restore = () => {
    if (!pending) return;
    try {
      exam.returnToLobby();
      const { cards, attempts } = repo.importBackup(pending.data);
      study.selectCategory(null);
      setNotice({ tone: 'good', text: `Restored ${cards} cards and ${attempts} tests.` });
    } catch (e) {
      setNotice({ tone: 'again', text: (e as Error).message });
    }
    setPending(null);
  };

  const exportedAt = pending?.exportedAt ? Date.parse(pending.exportedAt) : NaN;

  return (
    <Card class="pad-20 stack-10">
      <h2 class="title-md navy">Back up your progress</h2>
      <p class="body-sm muted">
        Your progress is saved only in this browser, with no account. Save a backup file to move to another device,
        or to keep your progress if the browser's data is cleared.
      </p>
      {repo.saveFailed && (
        <p class="body-sm again" role="alert">
          This browser isn't saving your progress (private browsing?). Save a backup before closing the tab.
        </p>
      )}
      {notice && (
        <p class={`body-sm ${notice.tone}`} role="status">
          {notice.text}
        </p>
      )}
      <div class="row-10 wrap">
        <button type="button" class="btn btn-outline grow" disabled={!repo.hasData} onClick={save}>
          <Icon name="download" size={18} />
          Save backup
        </button>
        <button type="button" class="btn btn-outline grow" onClick={() => fileInput.current?.click()}>
          <Icon name="upload" size={18} />
          Restore backup
        </button>
        <input
          ref={fileInput}
          type="file"
          accept="application/json,.json"
          hidden
          onChange={(e) => choose((e.target as HTMLInputElement).files?.[0])}
        />
      </div>
      <Dialog
        open={pending != null}
        onClose={() => setPending(null)}
        labelledBy="restore-title"
        title="Restore this backup?"
        actions={
          <>
            <button type="button" class="btn btn-text" onClick={() => setPending(null)}>
              Cancel
            </button>
            <button type="button" class="btn btn-accent" onClick={restore}>
              Restore
            </button>
          </>
        }
      >
        <p class="body-md">
          {Number.isFinite(exportedAt) ? `Backup from ${formatDate(exportedAt)}. ` : ''}
          It replaces the progress and test history in this browser.
        </p>
      </Dialog>
    </Card>
  );
}

function AnkiCard() {
  const { repo } = useServices();
  const [state, setState] = useState<'idle' | 'working' | 'failed'>('idle');
  const exportDeck = async () => {
    if (state === 'working') return;
    setState('working');
    try {
      const questions = repo.questionsWithProgress().map((it) => it.question);
      const blob = await buildAnkiBlob(repo.bank, questions);
      await deliverFile(blob, `${repo.bank.name} Permit Deck.apkg`);
      setState('idle');
    } catch (e) {
      console.error('Anki export failed', e);
      setState('failed');
    }
  };
  return (
    <Card class="pad-20 stack-10">
      <h2 class="title-md navy">Use these cards in Anki</h2>
      <p class="body-sm muted">
        Export every flashcard as an Anki package (.apkg) to import into Anki or AnkiDroid. Cards arrive as new, one
        subdeck per topic; re-exporting updates them instead of duplicating.
      </p>
      {state === 'failed' && (
        <p class="body-sm again" role="alert">
          Export failed. Please try again.
        </p>
      )}
      <button type="button" class="btn btn-outline" disabled={state === 'working'} onClick={exportDeck}>
        {state === 'working' ? 'Exporting…' : 'Export to Anki'}
      </button>
    </Card>
  );
}
