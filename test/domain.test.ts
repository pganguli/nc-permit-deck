import { describe, expect, it } from 'vitest';
import {
  generateKnowledgeTest,
  generateSignsTest,
  generateWeakTopicDrill,
  isSyntheticSignQuestion,
  withShuffledOptions,
} from '../src/domain/examGenerator';
import { type IntervalPreview, preview, schedule } from '../src/domain/fsrs';
import { computeMastery } from '../src/domain/mastery';
import type { CardProgress, Question, Rating } from '../src/domain/models';
import { isPassingScore, NEW_CARDS_PER_DAY, newCardsAllowedToday, startOfLocalDay } from '../src/domain/progressRules';
import { seededRng } from '../src/domain/random';
import { DAY, items, NC, NC_QUESTIONS, progress } from './helpers';

const days = (n: number): IntervalPreview => ({ kind: 'days', value: n });

describe('exam generation', () => {
  it('knowledge test includes every category and fills 25 even when one category is small', () => {
    const all = items();
    const exam = generateKnowledgeTest(all, NC, seededRng(1));
    expect(exam).toHaveLength(25);
    expect(new Set(exam.map((q) => q.id)).size).toBe(25);
    expect(new Set(exam.map((q) => q.category))).toEqual(new Set(NC.categories.map((c) => c.id)));

    const partial = all.filter((it) => it.question.category !== 'licensing_gdl' || it.question.id === 'us-nc/lic_01');
    const partialExam = generateKnowledgeTest(partial, NC, seededRng(2));
    expect(partialExam).toHaveLength(25);
    expect(new Set(partialExam.map((q) => q.id)).size).toBe(25);
    expect(partialExam.some((q) => q.category === 'licensing_gdl')).toBe(true);
  });

  it('weak-topic drill targets the highest-error category and handles zero count', () => {
    const all = items((id, cat) =>
      cat === 'alcohol_dwi'
        ? progress(id, { totalIncorrect: 4, lapses: 2 })
        : progress(id, { totalCorrect: 5, repetitions: 3 }),
    );
    const drill = generateWeakTopicDrill(all, { count: 10, rng: seededRng(3) });
    expect(drill).toHaveLength(10);
    expect(new Set(drill.map((q) => q.id)).size).toBe(10);
    // Weakest topic dominates, but untargeted drills mix topics (at most 60% from one).
    const byCat = new Map<string, number>();
    for (const q of drill) byCat.set(q.category, (byCat.get(q.category) ?? 0) + 1);
    expect(byCat.get('alcohol_dwi')).toBe(6);
    expect(byCat.size).toBeGreaterThan(1);

    const signsDrill = generateWeakTopicDrill(all, { targetCategory: 'signs_markings', count: 10 });
    expect(signsDrill).toHaveLength(10);
    expect(signsDrill.every((q) => q.category === 'signs_markings')).toBe(true);

    expect(generateWeakTopicDrill(all, { count: 0 })).toEqual([]);
    expect(generateWeakTopicDrill([], { count: 10 })).toEqual([]);

    const tiny = all.filter((it) => it.question.category === 'signs_markings').slice(0, 4);
    const tinyDrill = generateWeakTopicDrill(tiny, { targetCategory: 'signs_markings', count: 10 });
    expect(tinyDrill).toHaveLength(4);
    expect(new Set(tinyDrill.map((q) => q.id)).size).toBe(4);
  });

  it('shuffled options keep the same correct answer and vary its position', () => {
    const q = NC_QUESTIONS[0]!;
    const correctText = q.options[q.correctIndex];
    const positions = new Set<number>();
    for (let seed = 0; seed < 40; seed++) {
      const s = withShuffledOptions(q, seededRng(seed));
      expect(s.options[s.correctIndex]).toBe(correctText);
      expect(new Set(s.options)).toEqual(new Set(q.options));
      positions.add(s.correctIndex);
    }
    expect(positions.size, 'Correct answer should land in every position').toBe(4);
  });

  it('signs test covers every sign with distinct meanings and no overlapping railroad options', () => {
    const rail = new Set([NC.signs.RAILROAD_CIRCLE!.shortMeaning, NC.signs.RAILROAD_CROSSBUCK!.shortMeaning]);
    // Many seeds: distractors are random, so one seed can miss a bad combination.
    for (let seed = 0; seed < 50; seed++) {
      const test: Question[] = generateSignsTest(NC, seededRng(seed));
      expect(test).toHaveLength(NC.signTexts.length);
      expect(new Set(test.map((q) => q.signType))).toEqual(new Set(NC.signTexts.map(([s]) => s)));
      for (const q of test) {
        expect(q.options[q.correctIndex]).toBe(NC.signs[q.signType!]!.shortMeaning);
        expect(new Set(q.options).size).toBe(4);
        expect(isSyntheticSignQuestion(q.id)).toBe(true);
        expect(q.options.filter((o) => rail.has(o)).length, `Both railroad meanings in ${q.id}`).toBeLessThanOrEqual(1);
      }
    }
  });
});

describe('mastery', () => {
  it('clears needs-attention and keeps mastered consistent', () => {
    const missedOnce = (id: string) => (id === 'us-nc/rul_01' || id === 'us-nc/rul_02' ? 1 : 0);
    const all = items((id, cat) => {
      if (cat === 'rules_speed') {
        return progress(id, {
          repetitions: 3,
          intervalDays: 7,
          totalCorrect: 2,
          totalIncorrect: missedOnce(id),
          examCorrect: 2,
          examIncorrect: missedOnce(id),
          lastReviewedAt: 5000,
        });
      }
      if (cat === 'points_privileges') {
        // More misses than hits: must NOT count as mastered even if reps >= 2.
        return progress(id, {
          repetitions: 2,
          intervalDays: 6,
          totalCorrect: 2,
          totalIncorrect: 4,
          examCorrect: 2,
          examIncorrect: 4,
          lastReviewedAt: 5000,
        });
      }
      return null;
    });
    const masteries = computeMastery(all, NC.categories, NC.exam.passPercent, 10_000);
    const rules = masteries.find((m) => m.category.id === 'rules_speed')!;
    expect(rules.accuracyPct).toBe(Math.round((rules.totalCards * 2 * 100) / (rules.totalCards * 2 + 2)));
    expect(rules.masteredCards).toBe(rules.totalCards);
    expect(rules.masteryPct).toBe(100);
    expect(rules.needsAttention).toBe(false);

    const points = masteries.find((m) => m.category.id === 'points_privileges')!;
    expect(points.masteredCards).toBe(0);
    expect(points.masteryPct).toBeLessThan(100);
    expect(points.needsAttention).toBe(true);
  });

  it("doesn't flag a fresh topic as weak after one correct review", () => {
    const firstSign = NC_QUESTIONS.find((q) => q.category === 'signs_markings')!;
    const base = items((id) => (id === firstSign.id ? schedule(null, id, 'good', 1000) : null));
    const signs = computeMastery(base, NC.categories, NC.exam.passPercent, 1000).find(
      (m) => m.category.id === 'signs_markings',
    )!;
    expect(signs.reviewedCards).toBe(1);
    expect(signs.accuracyPct, 'Flashcard self-ratings must not count as exam accuracy').toBeNull();
    expect(signs.needsAttention).toBe(false);

    const signsWithMisses = (n: number) => {
      const missIds = new Set(
        NC_QUESTIONS.filter((q) => q.category === 'signs_markings')
          .slice(0, n)
          .map((q) => q.id),
      );
      const withMisses = base.map((it) =>
        missIds.has(it.question.id) ? { ...it, progress: schedule(null, it.question.id, 'again', 1000) } : it,
      );
      return computeMastery(withMisses, NC.categories, NC.exam.passPercent, 1000).find(
        (m) => m.category.id === 'signs_markings',
      )!.needsAttention;
    };
    expect(signsWithMisses(1), 'One miss must not flag a whole topic').toBe(false);
    expect(signsWithMisses(3)).toBe(true);
  });
});

describe('progress rules', () => {
  it('uses an exact 80% pass boundary', () => {
    expect(isPassingScore(20, 25, 80)).toBe(true);
    expect(isPassingScore(19, 25, 80)).toBe(false);
    expect(isPassingScore(8, 10, 80)).toBe(true);
    expect(isPassingScore(0, 0, 80)).toBe(false);
  });

  it('new-card allowance counts only cards first studied today', () => {
    const now = 1000 * DAY;
    const today = startOfLocalDay(now);
    const studiedToday = Array.from({ length: 5 }, (_, i) => progress(`t${i}`, { firstReviewedAt: today + 1 }));
    const studiedBefore = Array.from({ length: 30 }, (_, i) => progress(`b${i}`, { firstReviewedAt: today - 1 }));
    expect(newCardsAllowedToday([...studiedToday, ...studiedBefore, null], now)).toBe(NEW_CARDS_PER_DAY - 5);
    const tooMany = Array.from({ length: NEW_CARDS_PER_DAY + 3 }, (_, i) => progress(`x${i}`, { firstReviewedAt: today }));
    expect(newCardsAllowedToday(tooMany, now)).toBe(0);
  });
});

describe('FSRS', () => {
  const asDays = (p: IntervalPreview) => (p.kind === 'days' ? p.value : p.kind === 'months' ? p.value * 30 : 0);

  it('new-card intervals and previews follow the default weights', () => {
    const t0 = 100 * DAY;
    expect(preview(null, 'again', t0)).toEqual({ kind: 'session' });
    expect(preview(null, 'hard', t0)).toEqual(days(1));
    expect(preview(null, 'good', t0)).toEqual(days(4));
    expect(preview(null, 'easy', t0)).toEqual(days(14));

    const good = schedule(null, 'q', 'good', t0);
    expect(good.repetitions).toBe(1);
    expect(good.stability).toBeCloseTo(3.7145, 4);
    expect(good.firstReviewedAt).toBe(t0);

    const second = schedule(good, 'q', 'good', good.dueTimestamp);
    expect(second.repetitions).toBe(2);
    expect(second.stability).toBeGreaterThan(10);
    expect(second.intervalDays).toBeGreaterThan(good.intervalDays * 2);

    const d = (r: Rating) => asDays(preview(second, r, second.dueTimestamp));
    expect(d('hard')).toBeLessThan(d('good'));
    expect(d('good')).toBeLessThan(d('easy'));

    // Right after a lapse stability is tiny, but the buttons must still differ.
    const lapsed = schedule(second, 'q', 'again', second.dueTimestamp);
    const soon = lapsed.lastReviewedAt + 60_000;
    const previews = (['hard', 'good', 'easy'] as const).map((r) => JSON.stringify(preview(lapsed, r, soon)));
    expect(new Set(previews).size).toBe(3);
  });

  it('a lapse resets the streak and shrinks stability', () => {
    const t0 = 100 * DAY;
    const good = schedule(null, 'q', 'good', t0);
    const second = schedule(good, 'q', 'good', good.dueTimestamp);
    const lapsed = schedule(second, 'q', 'again', second.dueTimestamp);
    expect(lapsed.repetitions).toBe(0);
    expect(lapsed.lapses).toBe(1);
    expect(lapsed.dueTimestamp).toBe(second.dueTimestamp);
    expect(lapsed.stability).toBeLessThan(second.stability);
    expect(lapsed.difficulty).toBeGreaterThan(second.difficulty);

    let card: CardProgress | null = null;
    for (let i = 0; i < 12; i++) card = schedule(card, 'q', 'again', t0 + i * DAY);
    expect(card!.difficulty).toBeGreaterThanOrEqual(1);
    expect(card!.difficulty).toBeLessThanOrEqual(10);
    expect(card!.stability).toBeGreaterThan(0);
  });

  it("early review doesn't inflate intervals", () => {
    const t0 = 10 * DAY;
    const first = schedule(null, 'q', 'good', t0);
    const second = schedule(first, 'q', 'good', first.dueTimestamp);
    const early = schedule(second, 'q', 'good', first.dueTimestamp + DAY / 24);
    expect(early.intervalDays).toBeLessThanOrEqual(second.intervalDays + 1);
    expect(early.stability).toBeLessThan(second.stability * 1.05);
    const onTime = schedule(second, 'q', 'good', second.dueTimestamp);
    expect(onTime.intervalDays).toBeGreaterThan(second.intervalDays * 1.5);
  });

  it('seeds cards with lapses but no memory, and honours the test-date cap', () => {
    const now = 100 * DAY;
    const legacy = progress('q', {
      repetitions: 3,
      intervalDays: 10,
      lastReviewedAt: now - 10 * DAY,
      dueTimestamp: now,
      firstReviewedAt: 1,
    });
    const next = schedule(legacy, 'q', 'good', now);
    expect(next.intervalDays).toBeGreaterThan(10);
    expect(next.stability).toBeGreaterThan(0);
    expect(next.difficulty).toBeGreaterThanOrEqual(1);
    expect(next.difficulty).toBeLessThanOrEqual(10);

    const cap = now + 3 * DAY;
    const capped = schedule(legacy, 'q', 'good', now, cap);
    expect(capped.dueTimestamp).toBe(cap);
    expect(capped.intervalDays).toBeLessThanOrEqual(3);
    expect(preview(legacy, 'easy', now, cap)).toEqual(days(3));
  });
});
