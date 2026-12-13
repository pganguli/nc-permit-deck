import type { Repository } from '../data/repository';
import { computeMastery } from '../domain/mastery';
import type { Category, CategoryMastery, ExamAttempt } from '../domain/models';
import { calendarDaysBetween, newCardsAllowedToday, scorePercent } from '../domain/progressRules';
import { sumOf } from '../domain/random';

/** How many recent practice knowledge tests feed the readiness estimate. */
const READINESS_TEST_WINDOW = 3;
/** A test counts toward readiness only if at least this share of it was answered. */
const READINESS_MIN_ANSWERED_PCT = 80;

export interface HomeView {
  totalCards: number;
  /** Studied flashcards due for review now. */
  reviewsDueCount: number;
  /** New flashcards available today under the daily limit. */
  newCardsTodayCount: number;
  masteredCardsCount: number;
  /**
   * Average score of the most recent practice knowledge tests, or null until one is taken. This is
   * the best available predictor of passing; flashcard memory strength is shown separately.
   */
  readinessPct: number | null;
  readinessTestCount: number;
  categoryMasteries: CategoryMastery[];
  /** The single weakest topic flagged as needing attention, if any. */
  topWeakCategory: CategoryMastery | null;
  passPercent: number;
  testDateMillis: number | null;
  /** Whole days until the test date (0 = today), or null if no date or it has passed. */
  daysUntilTest: number | null;
}

export function homeView(repo: Repository, now: number): HomeView {
  const bank = repo.bank;
  const questions = repo.questionsWithProgress();
  const masteries = computeMastery(questions, bank.categories, bank.exam.passPercent, now);
  const newTotal = sumOf(masteries, (m) => m.newCards);
  const recent = recentKnowledgeTests(repo.examAttempts());
  const testDate = repo.settings.testDateMillis;
  const days = testDate == null ? null : calendarDaysBetween(now, testDate);
  const weak = masteries.filter((m) => m.needsAttention);
  return {
    totalCards: questions.length,
    reviewsDueCount: sumOf(masteries, (m) => m.dueCards),
    newCardsTodayCount: Math.min(
      newTotal,
      newCardsAllowedToday(
        questions.map((q) => q.progress),
        now,
      ),
    ),
    masteredCardsCount: sumOf(masteries, (m) => m.masteredCards),
    readinessPct:
      recent.length > 0
        ? Math.trunc(sumOf(recent, (t) => scorePercent(t.correctCount, t.totalQuestions)) / recent.length)
        : null,
    readinessTestCount: recent.length,
    categoryMasteries: masteries,
    topWeakCategory: weak.reduce<CategoryMastery | null>(
      (min, m) => (min == null || (m.accuracyPct ?? m.masteryPct) < (min.accuracyPct ?? min.masteryPct) ? m : min),
      null,
    ),
    passPercent: bank.exam.passPercent,
    testDateMillis: testDate,
    daysUntilTest: days != null && days >= 0 ? days : null,
  };
}

function recentKnowledgeTests(attempts: readonly ExamAttempt[]): ExamAttempt[] {
  return attempts
    .filter(
      (a) =>
        a.mode === 'OFFICIAL_25' &&
        a.totalQuestions > 0 &&
        a.answeredCount * 100 >= a.totalQuestions * READINESS_MIN_ANSWERED_PCT,
    )
    .sort((a, b) => b.timestamp - a.timestamp)
    .slice(0, READINESS_TEST_WINDOW);
}

export interface ProgressView {
  /** Weakest topics first. */
  categoryMasteries: CategoryMastery[];
  examAttempts: readonly ExamAttempt[];
  totalReviewed: number;
  totalCards: number;
  overallAccuracyPct: number | null;
  weakTopicCount: number;
  passPercent: number;
  categoriesById: Map<string, Category>;
}

export function progressView(repo: Repository, now: number): ProgressView {
  const bank = repo.bank;
  const questions = repo.questionsWithProgress();
  const masteries = computeMastery(questions, bank.categories, bank.exam.passPercent, now).sort(
    (a, b) =>
      Number(b.needsAttention) - Number(a.needsAttention) ||
      (a.accuracyPct ?? 101) - (b.accuracyPct ?? 101) ||
      a.masteryPct - b.masteryPct,
  );
  // Objective accuracy: exam and drill answers only.
  const examCorrect = sumOf(masteries, (m) => m.examCorrect);
  const examAnswered = examCorrect + sumOf(masteries, (m) => m.examIncorrect);
  return {
    categoryMasteries: masteries,
    examAttempts: repo.examAttempts(),
    totalReviewed: sumOf(masteries, (m) => m.reviewedCards),
    totalCards: questions.length,
    overallAccuracyPct: examAnswered > 0 ? Math.round((examCorrect * 100) / examAnswered) : null,
    weakTopicCount: masteries.filter((m) => m.needsAttention).length,
    passPercent: bank.exam.passPercent,
    categoriesById: bank.categoriesById,
  };
}
