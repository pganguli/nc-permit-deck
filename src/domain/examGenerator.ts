import type { QuestionBank, SignText } from './bank';
import type { Question, QuestionWithProgress } from './models';
import { isReviewed } from './progressRules';
import { defaultRng, groupBy, type Rng, shuffled, sortedByDescending, sumOf } from './random';
import { SIGN_INFO, type SignType } from './signs';

export const DRILL_SIZE = 10;
/** An untargeted weak-topic drill never takes more than this share from a single topic. */
const MAX_DRILL_SHARE_PER_CATEGORY = 0.6;
/** Questions answered correctly this recently are pushed to the back of drills. */
const RECENT_WINDOW_MILLIS = 12 * 60 * 60 * 1000;
export const SIGN_QUESTION_ID_PREFIX = 'signtest_';

/** Returns a copy with the options in random order and `correctIndex` remapped to match. */
export function withShuffledOptions(q: Question, rng: Rng = defaultRng): Question {
  const order = shuffled(
    q.options.map((_, i) => i),
    rng,
  );
  return { ...q, options: order.map((i) => q.options[i]!), correctIndex: order.indexOf(q.correctIndex) };
}

/**
 * Builds a full practice knowledge test (the bank's question count) balanced across all of the
 * bank's categories, so none is ever omitted. Options are shuffled so answer position can't be
 * memorized.
 */
export function generateKnowledgeTest(
  allItems: readonly QuestionWithProgress[],
  bank: QuestionBank,
  rng: Rng = defaultRng,
): Question[] {
  if (allItems.length === 0) return [];
  const examSize = bank.exam.questionCount;
  const perCategory = Math.max(1, Math.floor(examSize / bank.categories.length));
  const signsCategory = bank.exam.signsTest?.category;
  const byCategory = groupBy(allItems, (it) => it.question.category);
  const selected: QuestionWithProgress[] = [];

  // An even share from each category (3 each for 25 questions over 8 topics)...
  for (const category of bank.categories) {
    const prioritized = sortedByDescending(shuffled(byCategory.get(category.id) ?? [], rng), (it) => {
      const p = it.progress;
      return (p?.totalIncorrect ?? 0) * 3 + (isReviewed(p) ? 0 : 2);
    });
    selected.push(...prioritized.slice(0, perCategory));
  }

  // ...then fill the remainder favouring signs and previously missed questions.
  const selectedIds = new Set(selected.map((it) => it.question.id));
  const remaining = sortedByDescending(
    shuffled(
      allItems.filter((it) => !selectedIds.has(it.question.id)),
      rng,
    ),
    (it) => (it.question.category === signsCategory ? 2 : 0) + (it.progress?.totalIncorrect ?? 0) * 3,
  );
  selected.push(...remaining.slice(0, Math.max(0, examSize - selected.length)));

  return shuffled(
    selected.slice(0, examSize).map((it) => withShuffledOptions(it.question, rng)),
    rng,
  );
}

/**
 * Builds a focused drill targeting either one category (by id) or the learner's weakest topics.
 * Untargeted drills mix topics (no single topic above 60%), and questions the learner just got
 * right are deprioritized so repeated drills don't keep serving the same handful of items.
 */
export function generateWeakTopicDrill(
  allItems: readonly QuestionWithProgress[],
  options: { targetCategory?: string | null; count?: number; nowMillis?: number; rng?: Rng } = {},
): Question[] {
  const { targetCategory = null, count = DRILL_SIZE, nowMillis = Date.now(), rng = defaultRng } = options;
  if (allItems.length === 0 || count <= 0) return [];

  const recentPenalty = (it: QuestionWithProgress): number => {
    const p = it.progress;
    if (p == null) return 0;
    const recentlyRight = p.lastReviewedAt > nowMillis - RECENT_WINDOW_MILLIS && p.totalCorrect > p.totalIncorrect;
    return recentlyRight ? 50 : 0;
  };

  if (targetCategory != null) {
    return sortedByDescending(
      shuffled(
        allItems.filter((it) => it.question.category === targetCategory),
        rng,
      ),
      (it) => {
        const p = it.progress;
        return (p?.totalIncorrect ?? 0) * 5 + (p?.lapses ?? 0) * 3 - (p?.repetitions ?? 0) - recentPenalty(it);
      },
    )
      .slice(0, count)
      .map((it) => withShuffledOptions(it.question, rng));
  }

  // Rank categories by weakness (highest error rate / lapses, then least mastered).
  const categoryWeakness = new Map<string, number>();
  for (const [cat, items] of groupBy(allItems, (it) => it.question.category)) {
    const wrong = sumOf(items, (it) => it.progress?.totalIncorrect ?? 0);
    const correct = sumOf(items, (it) => it.progress?.totalCorrect ?? 0);
    const lapses = sumOf(items, (it) => it.progress?.lapses ?? 0);
    const total = wrong + correct;
    const errorRate = total > 0 ? wrong / total : 0.35;
    const practiced = items.filter((it) => (it.progress?.repetitions ?? 0) >= 2).length;
    categoryWeakness.set(cat, errorRate * 100 + lapses * 5 - practiced * 2);
  }

  const ranked = sortedByDescending(shuffled(allItems, rng), (it) => {
    const catScore = categoryWeakness.get(it.question.category) ?? 0;
    const qMiss = (it.progress?.totalIncorrect ?? 0) * 15;
    const qLapse = (it.progress?.lapses ?? 0) * 8;
    return catScore + qMiss + qLapse - recentPenalty(it);
  });

  const perCategoryCap = Math.max(1, Math.ceil(count * MAX_DRILL_SHARE_PER_CATEGORY));
  const taken = new Map<string, number>();
  const picked: Question[] = [];
  for (const it of ranked) {
    if (picked.length === count) break;
    const cat = it.question.category;
    const n = taken.get(cat) ?? 0;
    if (n >= perCategoryCap) continue;
    taken.set(cat, n + 1);
    picked.push(it.question);
  }
  // Small banks: top up ignoring the cap rather than returning a short drill.
  if (picked.length < count) {
    const ids = new Set(picked.map((q) => q.id));
    picked.push(
      ...ranked
        .map((it) => it.question)
        .filter((q) => !ids.has(q.id))
        .slice(0, count - picked.length),
    );
  }
  return shuffled(
    picked.map((q) => withShuffledOptions(q, rng)),
    rng,
  );
}

const RAILROAD: ReadonlySet<SignType> = new Set(['RAILROAD_CIRCLE', 'RAILROAD_CROSSBUCK']);

/**
 * Practice signs test: one question per sign in the bank, shown as a graphic with no wording,
 * asking what it means. Distractors are other signs' meanings, never both railroad signs in one
 * question, since their meanings overlap. These questions are synthetic and are not tracked as
 * flashcards. Empty if the bank has no signs test.
 */
export function generateSignsTest(bank: QuestionBank, rng: Rng = defaultRng): Question[] {
  const rules = bank.exam.signsTest;
  if (!rules) return [];
  const signs = bank.signTexts;
  if (signs.length < 4) return [];
  return shuffled(signs, rng).map(([sign, text]) => {
    const chosen: [SignType, SignText][] = [[sign, text]];
    for (const candidate of shuffled(
      signs.filter(([s]) => s !== sign),
      rng,
    )) {
      if (chosen.length === 4) break;
      const clashes = RAILROAD.has(candidate[0]) && chosen.some(([s]) => RAILROAD.has(s));
      if (!clashes) chosen.push(candidate);
    }
    const options = shuffled(chosen, rng).map(([, t]) => t.shortMeaning);
    return {
      id: SIGN_QUESTION_ID_PREFIX + sign,
      bankId: bank.id,
      category: rules.category,
      handbookSection: rules.source,
      flashcardPrompt: '',
      flashcardAnswer: text.shortMeaning,
      questionText: 'What does this sign mean?',
      options,
      correctIndex: options.indexOf(text.shortMeaning),
      explanation: `${SIGN_INFO[sign].label}: ${text.meaning}`,
      signType: sign,
    };
  });
}

export function isSyntheticSignQuestion(questionId: string): boolean {
  return questionId.startsWith(SIGN_QUESTION_ID_PREFIX);
}
