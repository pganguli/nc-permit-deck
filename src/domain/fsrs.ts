import { type CardProgress, newProgress, type Rating } from './models';
import { clamp } from './random';

/** What the UI shows under a rating button. */
export type IntervalPreview =
  /** The card comes back later in this same session. */
  | { kind: 'session' }
  | { kind: 'hours'; value: number }
  | { kind: 'days'; value: number }
  | { kind: 'months'; value: number };

export const MILLIS_PER_DAY = 86_400_000;
export const DESIRED_RETENTION = 0.9;
const MAX_INTERVAL_DAYS = 365;
const DECAY = -0.5;
const FACTOR = 19 / 81; // makes R(S, S) = 0.9
/**
 * Difficulty used to seed cards that have lapses or repetitions but no FSRS memory yet (a missed
 * exam question that was never studied). Matches the Android app's SM-2 seeding at the default
 * ease of 2.5, so both versions schedule identically.
 */
const SEED_DIFFICULTY = clamp(11 - (2.5 - 1.3) * 5, 1, 10);

/** FSRS-4.5 default parameters. */
const W = [
  0.4872, 1.4003, 3.7145, 13.8206, 5.1618, 1.2298, 0.8975, 0.031, 1.6474, 0.1367, 1.0461, 2.1072,
  0.0793, 0.3246, 1.587, 0.2272, 2.8755,
] as const;

const w = (i: number) => W[i]!;

const GRADE: Record<Rating, number> = { again: 1, hard: 2, good: 3, easy: 4 };

/** Probability of recalling a card `elapsedDays` after review, given stability `s`. */
export function retrievability(elapsedDays: number, s: number): number {
  return Math.pow(1 + (FACTOR * elapsedDays) / s, DECAY);
}

const initialStability = (g: number) => w(g - 1);

const initialDifficulty = (g: number) => clamp(w(4) - (g - 3) * w(5), 1, 10);

function nextDifficulty(d: number, g: number): number {
  const raw = d - w(6) * (g - 3);
  return clamp(w(7) * initialDifficulty(3) + (1 - w(7)) * raw, 1, 10); // mean reversion
}

function recallStability(d: number, s: number, r: number, g: number): number {
  const hardPenalty = g === 2 ? w(15) : 1;
  const easyBonus = g === 4 ? w(16) : 1;
  return (
    s *
    (Math.exp(w(8)) *
      (11 - d) *
      Math.pow(s, -w(9)) *
      (Math.exp(w(10) * (1 - r)) - 1) *
      hardPenalty *
      easyBonus +
      1)
  );
}

function forgetStability(d: number, s: number, r: number): number {
  return Math.min(
    s,
    w(11) * Math.pow(d, -w(12)) * (Math.pow(s + 1, w(13)) - 1) * Math.exp(w(14) * (1 - r)),
  );
}

function intervalFor(s: number): number {
  return clamp((s / FACTOR) * (Math.pow(DESIRED_RETENTION, 1 / DECAY) - 1), 1, MAX_INTERVAL_DAYS);
}

type Memory = { s: number; d: number } | null;

/** Memory state for a card, or null if it has never been reviewed. */
function memoryOf(p: CardProgress): Memory {
  if (p.stability > 0) return { s: p.stability, d: p.difficulty };
  if (p.repetitions > 0 || p.lapses > 0) return { s: Math.max(p.intervalDays, 0.5), d: SEED_DIFFICULTY };
  return null;
}

function elapsedDays(prev: CardProgress, nowMillis: number): number {
  return Math.max(0, (nowMillis - prev.lastReviewedAt) / MILLIS_PER_DAY);
}

function nextMemory(prev: CardProgress, memory: Memory, g: number, nowMillis: number) {
  if (memory == null) return { s: initialStability(g), d: initialDifficulty(g) };
  const r = retrievability(elapsedDays(prev, nowMillis), memory.s);
  const s = g === 1 ? forgetStability(memory.d, memory.s, r) : recallStability(memory.d, memory.s, r, g);
  return { s, d: nextDifficulty(memory.d, g) };
}

/**
 * Whole-day interval for `rating`, kept strictly ordered Hard < Good < Easy (as Anki does), so the
 * buttons stay meaningful even when stability is tiny, e.g. right after a lapse.
 */
function orderedInterval(prev: CardProgress, memory: Memory, rating: Rating, nowMillis: number): number {
  const raw = (r: Rating) => Math.round(intervalFor(nextMemory(prev, memory, GRADE[r], nowMillis).s));
  let hard = raw('hard');
  let good = raw('good');
  let easy = raw('easy');
  hard = Math.min(hard, good);
  good = Math.max(good, hard + 1);
  easy = Math.max(easy, good + 1);
  const days = rating === 'hard' ? hard : rating === 'easy' ? easy : good;
  return Math.min(days, MAX_INTERVAL_DAYS);
}

/**
 * FSRS-4.5 scheduler (the algorithm Anki uses by default), with its published default weights.
 *
 * Each card has a memory *stability* S (days until recall probability falls to 90%) and a
 * *difficulty* D (1–10). Intervals target DESIRED_RETENTION. Because the next stability depends on
 * how likely the card was to be recalled at review time, early reviews (cramming) barely grow the
 * interval and overdue successes grow it a lot — no special-casing needed.
 *
 * Pure and deterministic given `nowMillis`.
 *
 * @param capDueAtMillis optional latest due time (e.g. the day before the learner's test).
 */
export function schedule(
  current: CardProgress | null,
  questionId: string,
  rating: Rating,
  nowMillis: number,
  capDueAtMillis: number | null = null,
): CardProgress {
  const prev = current ?? newProgress(questionId);
  const memory = memoryOf(prev);
  const { s, d } = nextMemory(prev, memory, GRADE[rating], nowMillis);
  const base: CardProgress = {
    ...prev,
    stability: s,
    difficulty: d,
    lastReviewedAt: nowMillis,
    firstReviewedAt: prev.firstReviewedAt === 0 ? nowMillis : prev.firstReviewedAt,
  };

  if (rating === 'again') {
    // Lapse: the card is shown again later in this session and is due right away.
    return {
      ...base,
      repetitions: 0,
      intervalDays: 0,
      dueTimestamp: nowMillis,
      lapses: prev.lapses + 1,
      totalIncorrect: prev.totalIncorrect + 1,
    };
  }

  let interval = orderedInterval(prev, memory, rating, nowMillis);
  let due = nowMillis + Math.trunc(interval * MILLIS_PER_DAY);
  if (capDueAtMillis != null && capDueAtMillis > nowMillis && due > capDueAtMillis) {
    due = capDueAtMillis;
    interval = (capDueAtMillis - nowMillis) / MILLIS_PER_DAY;
  }
  return {
    ...base,
    repetitions: prev.repetitions + 1,
    intervalDays: interval,
    dueTimestamp: due,
    totalCorrect: prev.totalCorrect + 1,
  };
}

/** Applies a missed exam answer as a lapse on the card's memory model (without a self-rating). */
export function applyExamMiss(prev: CardProgress, nowMillis: number): CardProgress {
  const memory = memoryOf(prev);
  let s = prev.stability;
  let d = prev.difficulty;
  if (memory != null) {
    s = forgetStability(memory.d, memory.s, retrievability(elapsedDays(prev, nowMillis), memory.s));
    d = nextDifficulty(memory.d, 1);
  }
  return {
    ...prev,
    stability: s,
    difficulty: d,
    repetitions: 0,
    intervalDays: 0,
    lapses: prev.lapses + 1,
    dueTimestamp: nowMillis,
    lastReviewedAt: nowMillis,
  };
}

/** Previews the interval each rating would produce if the card were rated at `nowMillis`. */
export function preview(
  current: CardProgress | null,
  rating: Rating,
  nowMillis: number,
  capDueAtMillis: number | null = null,
): IntervalPreview {
  if (rating === 'again') return { kind: 'session' };
  const next = schedule(current, current?.questionId ?? '', rating, nowMillis, capDueAtMillis);
  const days = (next.dueTimestamp - nowMillis) / MILLIS_PER_DAY;
  if (days < 1) return { kind: 'hours', value: Math.max(1, Math.round(days * 24)) };
  if (days < 30) return { kind: 'days', value: Math.max(1, Math.round(days)) };
  return { kind: 'months', value: Math.round(days / 30) };
}

export function formatPreview(p: IntervalPreview): string {
  switch (p.kind) {
    case 'session':
      return 'Soon';
    case 'hours':
      return `${p.value}h`;
    case 'days':
      return `${p.value}d`;
    case 'months':
      return `${p.value}mo`;
  }
}
