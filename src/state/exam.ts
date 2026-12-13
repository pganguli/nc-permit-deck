import type { Repository } from '../data/repository';
import {
  generateKnowledgeTest,
  generateSignsTest,
  generateWeakTopicDrill,
  isSyntheticSignQuestion,
} from '../domain/examGenerator';
import { EXAM_MODES, type ExamMode, isTestStyle, type Question } from '../domain/models';
import { isPassingScore, scorePercent } from '../domain/progressRules';
import { defaultRng, groupBy, type Rng } from '../domain/random';
import { type Clock, Store, systemClock } from './store';

const DRILL_DURATION_SECONDS = 10 * 60;
const TIMER_TICK_MS = 500;
const SESSION_KEY = 'exam';

export type ExamPhase = 'lobby' | 'inProgress' | 'completed';

export interface ExamState {
  phase: ExamPhase;
  mode: ExamMode;
  /** Category id a topic drill is limited to. */
  categoryFilter: string | null;
  timerEnabled: boolean;
  totalDurationSeconds: number;
  remainingSeconds: number;
  /** Wall-clock start, so a test survives reloads and keeps time while the tab is closed. */
  startedAt: number;
  questions: Question[];
  currentIndex: number;
  /** Question id → chosen option index, in the shuffled order shown to the learner. */
  answers: Record<string, number>;
  /** Question ids marked to revisit (test-style modes only). */
  flagged: string[];
  timeExpired: boolean;
  /** Whether the finished attempt was recorded in history. */
  attemptSaved: boolean;
  showMissedOnlyInReview: boolean;
}

export interface ExamCategoryStat {
  category: string;
  total: number;
  correct: number;
  pct: number;
}

export const examSelectors = {
  currentQuestion: (s: ExamState) => s.questions[s.currentIndex],
  /** Drills reveal the answer immediately; test-style modes wait until submission. */
  revealsFeedback: (s: ExamState) => !isTestStyle(s.mode),
  selectedOptionIndex(s: ExamState): number | undefined {
    const q = s.questions[s.currentIndex];
    return q ? s.answers[q.id] : undefined;
  },
  /** In drills an answer is final once chosen; in test-style modes it can be changed. */
  isAnswerLocked: (s: ExamState) => examSelectors.revealsFeedback(s) && examSelectors.selectedOptionIndex(s) != null,
  isCurrentFlagged(s: ExamState) {
    const q = s.questions[s.currentIndex];
    return q != null && s.flagged.includes(q.id);
  },
  isLastQuestion: (s: ExamState) => s.currentIndex + 1 >= s.questions.length,
  correctCount: (s: ExamState) => s.questions.filter((q) => s.answers[q.id] === q.correctIndex).length,
  answeredCount: (s: ExamState) => s.questions.filter((q) => s.answers[q.id] != null).length,
  unansweredCount: (s: ExamState) => s.questions.length - examSelectors.answeredCount(s),
  scorePct: (s: ExamState) => scorePercent(examSelectors.correctCount(s), s.questions.length),
  passed: (s: ExamState, passPercent: number) =>
    isPassingScore(examSelectors.correctCount(s), s.questions.length, passPercent),
  /** Per-category results, weakest first. */
  categoryBreakdown(s: ExamState): ExamCategoryStat[] {
    return [...groupBy(s.questions, (q) => q.category)]
      .map(([category, list]) => {
        const correct = list.filter((q) => s.answers[q.id] === q.correctIndex).length;
        return { category, total: list.length, correct, pct: scorePercent(correct, list.length) };
      })
      .sort((a, b) => a.pct - b.pct);
  },
  weakestCategory(s: ExamState): string | null {
    if (s.mode === 'SIGNS_TEST') return null;
    return examSelectors.categoryBreakdown(s).find((c) => c.correct < c.total)?.category ?? null;
  },
  missedQuestions: (s: ExamState) => s.questions.filter((q) => s.answers[q.id] !== q.correctIndex),
};

const LOBBY: ExamState = {
  phase: 'lobby',
  mode: 'OFFICIAL_25',
  categoryFilter: null,
  timerEnabled: true,
  totalDurationSeconds: 0,
  remainingSeconds: 0,
  startedAt: 0,
  questions: [],
  currentIndex: 0,
  answers: {},
  flagged: [],
  timeExpired: false,
  attemptSaved: false,
  showMissedOnlyInReview: false,
};

/**
 * Practice tests and drills. Port of the Android ExamViewModel, plus persistence: the session is
 * saved on every change so a reload (or a closed tab) resumes the test where it was.
 */
export class ExamController extends Store<ExamState> {
  private timer: ReturnType<typeof setInterval> | null = null;

  constructor(
    private readonly repo: Repository,
    private readonly now: Clock = systemClock,
    private readonly rng: Rng = defaultRng,
  ) {
    super(LOBBY);
    this.restore();
  }

  get passPercent(): number {
    return this.repo.bank.exam.passPercent;
  }

  get isInProgress(): boolean {
    return this.state.phase === 'inProgress';
  }

  protected override setState(next: ExamState) {
    super.setState(next);
    this.repo.writeSession(SESSION_KEY, next.phase === 'lobby' ? null : next);
  }

  /** Picks up a session saved before a reload; finishes it if its time ran out meanwhile. */
  restore() {
    this.stopTimer();
    const saved = this.repo.readSession<ExamState>(SESSION_KEY);
    if (!saved || !isValidSession(saved)) {
      super.setState(LOBBY);
      return;
    }
    this._state = { ...LOBBY, ...saved };
    if (saved.phase === 'inProgress' && saved.timerEnabled) {
      this.tick();
      if (this.isInProgress) this.startTimer();
    }
    super.setState(this._state);
  }

  startKnowledgeTest() {
    this.start('OFFICIAL_25', null, true);
  }

  startSignsTest() {
    this.start('SIGNS_TEST', null, false);
  }

  /** `category` is a category id; null drills the learner's weakest topics. */
  startWeakTopicDrill(category: string | null = null, timerEnabled = true) {
    this.start(category == null ? 'WEAK_TOPIC_DRILL' : 'CATEGORY_DRILL', category, timerEnabled);
  }

  private start(mode: ExamMode, category: string | null, timerEnabled: boolean) {
    this.stopTimer();
    const bank = this.repo.bank;
    const items = this.repo.questionsWithProgress();
    let questions: Question[];
    if (mode === 'SIGNS_TEST') questions = generateSignsTest(bank, this.rng);
    else if (mode === 'OFFICIAL_25') questions = generateKnowledgeTest(items, bank, this.rng);
    else {
      questions = generateWeakTopicDrill(items, { targetCategory: category, nowMillis: this.now(), rng: this.rng });
    }
    if (questions.length === 0) {
      this.setState(LOBBY);
      return;
    }
    const duration = mode === 'OFFICIAL_25' ? bank.exam.timeLimitMinutes * 60 : DRILL_DURATION_SECONDS;
    this.setState({
      ...LOBBY,
      phase: 'inProgress',
      mode,
      categoryFilter: category,
      timerEnabled,
      totalDurationSeconds: duration,
      remainingSeconds: duration,
      startedAt: this.now(),
      questions,
    });
    if (timerEnabled) this.startTimer();
  }

  private elapsedSeconds(): number {
    return Math.max(0, Math.floor((this.now() - this.state.startedAt) / 1000));
  }

  private startTimer() {
    this.stopTimer();
    this.timer = setInterval(() => this.tick(), TIMER_TICK_MS);
  }

  private stopTimer() {
    if (this.timer != null) clearInterval(this.timer);
    this.timer = null;
  }

  /** Updates the countdown; public so tests can drive time without real timers. */
  tick() {
    const s = this.state;
    if (s.phase !== 'inProgress' || !s.timerEnabled) return;
    const remaining = Math.max(0, s.totalDurationSeconds - this.elapsedSeconds());
    if (remaining !== s.remainingSeconds) {
      // Countdown ticks aren't worth a storage write; the start time is already saved.
      this._state = { ...s, remainingSeconds: remaining };
      super.setState(this._state);
    }
    if (remaining === 0) this.finish(true);
  }

  selectAnswer(optionIndex: number) {
    const s = this.state;
    if (s.phase !== 'inProgress' || examSelectors.isAnswerLocked(s)) return;
    const q = examSelectors.currentQuestion(s);
    if (!q || optionIndex < 0 || optionIndex >= q.options.length) return;
    this.update({ answers: { ...s.answers, [q.id]: optionIndex } });
    // Drills give instant feedback, so record the result for spaced repetition right away.
    // Test-style modes record on submission, since answers can still change.
    if (examSelectors.revealsFeedback(s)) this.record(q, optionIndex === q.correctIndex);
  }

  /** Drills: advance after answering (finishing on the last one). Tests: move freely. */
  nextQuestion() {
    const s = this.state;
    if (s.phase !== 'inProgress') return;
    if (examSelectors.revealsFeedback(s)) {
      if (!examSelectors.isAnswerLocked(s)) return;
      if (examSelectors.isLastQuestion(s)) {
        this.finish(false);
        return;
      }
    } else if (examSelectors.isLastQuestion(s)) {
      return;
    }
    this.update({ currentIndex: s.currentIndex + 1 });
  }

  previousQuestion() {
    this.goToQuestion(this.state.currentIndex - 1);
  }

  goToQuestion(index: number) {
    const s = this.state;
    if (s.phase !== 'inProgress' || examSelectors.revealsFeedback(s)) return;
    if (index < 0 || index >= s.questions.length) return;
    this.update({ currentIndex: index });
  }

  toggleFlag() {
    const s = this.state;
    if (s.phase !== 'inProgress' || examSelectors.revealsFeedback(s)) return;
    const id = examSelectors.currentQuestion(s)?.id;
    if (!id) return;
    this.update({ flagged: s.flagged.includes(id) ? s.flagged.filter((f) => f !== id) : [...s.flagged, id] });
  }

  /** Grades the exam now; unanswered questions count as wrong. */
  submit() {
    this.finish(false);
  }

  /** Leaves the exam without grading or recording it. */
  abandon() {
    if (this.state.phase === 'inProgress') this.returnToLobby();
  }

  private finish(expired: boolean) {
    this.stopTimer();
    const s = this.state;
    if (s.phase !== 'inProgress') return;

    // An attempt with nothing answered says nothing about the learner; don't clutter history.
    const answered = examSelectors.answeredCount(s);
    const save = answered > 0;
    const remaining = s.timerEnabled ? Math.max(0, s.totalDurationSeconds - this.elapsedSeconds()) : s.remainingSeconds;
    this.update({ phase: 'completed', timeExpired: expired, attemptSaved: save, remainingSeconds: remaining });
    if (!save) return;

    if (!examSelectors.revealsFeedback(s)) {
      for (const q of s.questions) {
        const a = s.answers[q.id];
        if (a != null) this.record(q, a === q.correctIndex);
      }
    }
    let elapsed = this.elapsedSeconds();
    if (s.timerEnabled) elapsed = Math.min(elapsed, s.totalDurationSeconds);
    this.repo.saveExamAttempt({
      mode: s.mode,
      totalQuestions: s.questions.length,
      correctCount: examSelectors.correctCount(s),
      answeredCount: answered,
      durationSeconds: Math.max(1, elapsed),
      timestamp: this.now(),
      weakestCategory: examSelectors.weakestCategory(s),
      categoryFilter: s.categoryFilter,
    });
  }

  private record(q: Question, isCorrect: boolean) {
    if (isSyntheticSignQuestion(q.id)) return;
    this.repo.recordExamAnswerResult(q.id, isCorrect, this.now());
  }

  toggleMissedFilter() {
    this.update({ showMissedOnlyInReview: !this.state.showMissedOnlyInReview });
  }

  returnToLobby() {
    this.stopTimer();
    this.setState(LOBBY);
  }

  /** Retakes the finished exam's mode with the same settings. */
  retake() {
    const s = this.state;
    if (s.mode === 'OFFICIAL_25') this.startKnowledgeTest();
    else if (s.mode === 'SIGNS_TEST') this.startSignsTest();
    else this.startWeakTopicDrill(s.mode === 'CATEGORY_DRILL' ? s.categoryFilter : null, s.timerEnabled);
  }

  dispose() {
    this.stopTimer();
  }
}

function isValidSession(s: Partial<ExamState>): s is ExamState {
  return (
    (s.phase === 'inProgress' || s.phase === 'completed') &&
    EXAM_MODES.includes(s.mode as ExamMode) &&
    Array.isArray(s.questions) &&
    s.questions.length > 0 &&
    s.questions.every((q) => q && typeof q.id === 'string' && Array.isArray(q.options)) &&
    typeof s.answers === 'object' &&
    s.answers != null &&
    Array.isArray(s.flagged) &&
    typeof s.startedAt === 'number'
  );
}
