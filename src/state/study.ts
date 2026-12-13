import type { Repository } from '../data/repository';
import { type IntervalPreview, MILLIS_PER_DAY, preview, schedule } from '../domain/fsrs';
import { type Category, type QuestionWithProgress, RATINGS, type Rating } from '../domain/models';
import {
  isDue,
  isExamMissedNew,
  isNew,
  isReviewDue,
  NEW_CARDS_PER_DAY,
  newCardsAllowedToday,
  startOfLocalDay,
} from '../domain/progressRules';
import { defaultRng, groupBy, type Rng, shuffled } from '../domain/random';
import { type Clock, Store, systemClock } from './store';

/** How many cards later an "Again" card reappears within the same session (Anki-style). */
const AGAIN_REINSERT_OFFSET = 4;

export interface StudyState {
  selectedCategory: Category | null;
  queue: QuestionWithProgress[];
  currentIndex: number;
  isFlipped: boolean;
  reviewedInSession: number;
  againInSession: number;
  /** Cards in the queue still due (reviews + today's new cards). */
  dueRemainingInDeck: number;
  /** Never-studied cards held back today by the daily new-card limit. */
  newCardsHeldBack: number;
  isSessionComplete: boolean;
  includeAheadMode: boolean;
  /** Interval each rating would give the current card, computed when the card is shown. */
  intervalPreviews: Partial<Record<Rating, IntervalPreview>>;
}

export function currentCard(s: StudyState): QuestionWithProgress | undefined {
  return s.queue[s.currentIndex];
}

/** Flashcard sessions: builds the day's queue and records ratings. Port of the Android StudyViewModel. */
export class StudyController extends Store<StudyState> {
  constructor(
    private readonly repo: Repository,
    private readonly now: Clock = systemClock,
    private readonly rng: Rng = defaultRng,
  ) {
    super(null as unknown as StudyState);
    this._state = this.buildDeck(null, false);
  }

  get categories(): Category[] {
    return this.repo.bank.categories;
  }

  selectCategory(category: Category | null) {
    this.setState(this.buildDeck(category, false));
  }

  /**
   * Studies ahead: unlocks another day's batch of new cards now, for learners on a tight deadline.
   * They're scheduled normally, so tomorrow's reviews grow accordingly.
   */
  learnMoreNewCards() {
    this.repo.updateSettings({
      extraNewCards: this.extraNewCardsToday() + NEW_CARDS_PER_DAY,
      extraNewCardsDay: startOfLocalDay(this.now()),
    });
    this.selectCategory(this.state.selectedCategory);
  }

  studyAllAhead() {
    this.setState(this.buildDeck(this.state.selectedCategory, true));
  }

  /** Re-queries the deck when returning to a finished session, so newly due cards show up. */
  refreshIfSessionComplete() {
    if (this.state.isSessionComplete) this.selectCategory(this.state.selectedCategory);
  }

  /** Rebuilds the deck unless the learner is partway through a session (e.g. another tab changed data). */
  refreshIfIdle() {
    if (this.state.isSessionComplete || this.state.reviewedInSession === 0) {
      this.selectCategory(this.state.selectedCategory);
    }
  }

  private extraNewCardsToday(): number {
    const { extraNewCards, extraNewCardsDay } = this.repo.settings;
    return extraNewCardsDay === startOfLocalDay(this.now()) ? extraNewCards : 0;
  }

  /** Latest time a card may be scheduled: the day before the learner's test, if one is set. */
  private dueCap(): number | null {
    const test = this.repo.settings.testDateMillis;
    return test == null ? null : test - MILLIS_PER_DAY;
  }

  private previewsFor(card: QuestionWithProgress | undefined, now: number): StudyState['intervalPreviews'] {
    if (!card) return {};
    const cap = this.dueCap();
    return Object.fromEntries(RATINGS.map((r) => [r, preview(card.progress, r, now, cap)]));
  }

  private buildDeck(category: Category | null, includeAhead: boolean): StudyState {
    const all = this.repo.questionsWithProgress();
    const now = this.now();
    const filtered = category == null ? all : all.filter((it) => it.question.category === category.id);

    // Reviews first (most-lapsed, then most overdue), including cards missed in exams.
    const reviews = filtered
      .filter((it) => isReviewDue(it.progress, now) || isExamMissedNew(it.progress))
      .sort(
        (a, b) =>
          (b.progress?.lapses ?? 0) - (a.progress?.lapses ?? 0) ||
          (a.progress?.dueTimestamp ?? 0) - (b.progress?.dueTimestamp ?? 0),
      );
    const reviewIds = new Set(reviews.map((it) => it.question.id));
    // The daily limit counts cards introduced across all topics, not just this one.
    const allowance = newCardsAllowedToday(
      all.map((it) => it.progress),
      now,
      this.extraNewCardsToday(),
    );
    const newCandidates = interleaveByCategory(
      filtered.filter((it) => isNew(it.progress) && !reviewIds.has(it.question.id)),
    );
    const newToday = newCandidates.slice(0, allowance);
    const queue = includeAhead ? interleaveByCategory(shuffled(filtered, this.rng)) : [...reviews, ...newToday];

    return {
      selectedCategory: category,
      queue,
      currentIndex: 0,
      isFlipped: false,
      reviewedInSession: 0,
      againInSession: 0,
      dueRemainingInDeck: reviews.length + newToday.length,
      newCardsHeldBack: includeAhead ? 0 : newCandidates.length - newToday.length,
      isSessionComplete: queue.length === 0,
      includeAheadMode: includeAhead,
      intervalPreviews: this.previewsFor(queue[0], now),
    };
  }

  flipCard() {
    const s = this.state;
    if (s.isSessionComplete || !currentCard(s)) return;
    this.update({ isFlipped: !s.isFlipped });
  }

  rateCard(rating: Rating) {
    const s = this.state;
    if (!s.isFlipped || s.isSessionComplete) return;
    const card = currentCard(s);
    if (!card) return;

    const now = this.now();
    const cap = this.dueCap();
    const isAgain = rating === 'again';
    const wasDue = isDue(card.progress, now);

    const queue = s.queue.slice();
    if (isAgain) {
      const updated = { ...card, progress: schedule(card.progress, card.question.id, rating, now, cap) };
      queue.splice(Math.min(s.currentIndex + AGAIN_REINSERT_OFFSET, queue.length), 0, updated);
    }

    let dueRemaining = s.dueRemainingInDeck;
    if (!wasDue && isAgain) dueRemaining += 1;
    else if (wasDue && !isAgain) dueRemaining = Math.max(0, dueRemaining - 1);
    const nextIndex = s.currentIndex + 1;

    this.setState({
      ...s,
      queue,
      currentIndex: nextIndex,
      isFlipped: false,
      reviewedInSession: s.reviewedInSession + 1,
      againInSession: s.againInSession + (isAgain ? 1 : 0),
      dueRemainingInDeck: dueRemaining,
      isSessionComplete: nextIndex >= queue.length,
      intervalPreviews: this.previewsFor(queue[nextIndex], now),
    });

    this.repo.recordAnkiReview(card.question.id, rating, now, cap);
  }
}

/** Round-robins across topics so a session mixes subjects instead of doing one at a time. */
function interleaveByCategory(items: QuestionWithProgress[]): QuestionWithProgress[] {
  const buckets = [...groupBy(items, (it) => it.question.category).values()].map((b) => b.slice());
  const out: QuestionWithProgress[] = [];
  while (out.length < items.length) {
    for (const bucket of buckets) {
      const next = bucket.shift();
      if (next) out.push(next);
    }
  }
  return out;
}
