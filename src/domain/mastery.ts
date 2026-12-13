import type { CardProgress, Category, CategoryMastery, QuestionWithProgress } from './models';
import { isMastered, isNew, isReviewDue, isReviewed } from './progressRules';
import { clamp, groupBy, sumOf } from './random';

const WEAK_MASTERY_PCT = 50;
const WEAK_UNREMEDIATED_LAPSES = 2;
/** Don't judge a topic on one or two data points, in either direction. */
const MIN_EVIDENCE = 3;

/**
 * Returns one CategoryMastery per category, in the given order. Exam accuracy below `passPercent`
 * (the bank's practice pass mark) flags a topic.
 */
export function computeMastery(
  items: readonly QuestionWithProgress[],
  categories: readonly Category[],
  passPercent: number,
  nowMillis: number,
): CategoryMastery[] {
  const grouped = groupBy(items, (it) => it.question.category);
  return categories.map((category) => {
    const progress = (grouped.get(category.id) ?? []).map((it) => it.progress);
    const total = progress.length;
    const reviewed = progress.filter(isReviewed).length;
    // Accuracy is objective: exam/drill answers only, never flashcard self-ratings.
    const examCorrect = sumOf(progress, (p) => p?.examCorrect ?? 0);
    const examIncorrect = sumOf(progress, (p) => p?.examIncorrect ?? 0);
    const attempts = examCorrect + examIncorrect;
    const accuracyPct = attempts > 0 ? Math.round((examCorrect * 100) / attempts) : null;

    const weighted = sumOf(progress, masteryWeight);
    const masteryPct = percentOf(weighted, total);
    // Weakness is judged only on cards the learner has actually seen, so studying one card
    // correctly in a fresh topic doesn't immediately flag the whole topic as "needs focus".
    const reviewedMasteryPct = percentOf(weighted, reviewed);
    const unremediatedLapses = progress.filter((p) => p != null && p.lapses > 0 && p.repetitions < 2).length;

    return {
      category,
      totalCards: total,
      reviewedCards: reviewed,
      masteredCards: progress.filter(isMastered).length,
      dueCards: progress.filter((p) => isReviewDue(p, nowMillis)).length,
      newCards: progress.filter(isNew).length,
      examCorrect,
      examIncorrect,
      masteryPct,
      accuracyPct,
      needsAttention:
        (attempts >= MIN_EVIDENCE && accuracyPct != null && accuracyPct < passPercent) ||
        (reviewed >= MIN_EVIDENCE && reviewedMasteryPct < WEAK_MASTERY_PCT) ||
        unremediatedLapses >= WEAK_UNREMEDIATED_LAPSES,
    };
  });
}

function masteryWeight(p: CardProgress | null): number {
  if (p == null || !isReviewed(p)) return 0;
  if (isMastered(p)) return 1;
  return p.totalCorrect > p.totalIncorrect ? 0.6 : 0.2;
}

function percentOf(weighted: number, count: number): number {
  return count === 0 ? 0 : clamp(Math.round((weighted / count) * 100), 0, 100);
}
