import type { CardProgress } from './models';

/** How many never-studied flashcards are introduced per day, so day one isn't an 84-card wall. */
export const NEW_CARDS_PER_DAY = 20;

/** Uses integer cross-multiplication so 20/25 at 80% is exactly a pass with no floating-point drift. */
export function isPassingScore(correct: number, total: number, passPercent: number): boolean {
  return total > 0 && correct * 100 >= total * passPercent;
}

export function scorePercent(correct: number, total: number): number {
  return total > 0 ? Math.floor((correct * 100) / total) : 0;
}

type P = CardProgress | null | undefined;

/** A card with no progress has never been studied and is therefore due. */
export const isDue = (p: P, nowMillis: number): boolean => p == null || p.dueTimestamp <= nowMillis;

/** Never studied as a flashcard (it may still have been seen in an exam). */
export const isNew = (p: P): boolean => p == null || p.firstReviewedAt === 0;

/** A studied flashcard that is due again. */
export const isReviewDue = (p: P, nowMillis: number): boolean => !isNew(p) && isDue(p, nowMillis);

/** Missed in an exam but never studied as a flashcard — surfaces ahead of the new-card limit. */
export const isExamMissedNew = (p: P): boolean => p != null && isNew(p) && p.lapses > 0;

export const isReviewed = (p: P): boolean => p != null && p.lastReviewedAt > 0;

export const isMastered = (p: P): boolean =>
  p != null && p.repetitions >= 2 && p.intervalDays >= 3 && p.totalIncorrect <= p.totalCorrect;

export function startOfLocalDay(nowMillis: number): number {
  const d = new Date(nowMillis);
  d.setHours(0, 0, 0, 0);
  return d.getTime();
}

/** Whole calendar days from today to `dayMillis` (both local), robust to DST changes. */
export function calendarDaysBetween(fromMillis: number, toMillis: number): number {
  return Math.round((startOfLocalDay(toMillis) - startOfLocalDay(fromMillis)) / 86_400_000);
}

/**
 * New flashcards the learner may still start today, given everything studied so far.
 * `extraToday` is any additional allowance the learner unlocked by choosing to study ahead.
 */
export function newCardsAllowedToday(all: readonly P[], nowMillis: number, extraToday = 0): number {
  const dayStart = startOfLocalDay(nowMillis);
  const introducedToday = all.filter((p) => p != null && p.firstReviewedAt >= dayStart).length;
  return Math.max(0, NEW_CARDS_PER_DAY + extraToday - introducedToday);
}
