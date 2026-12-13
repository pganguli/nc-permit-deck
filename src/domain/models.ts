import type { SignType } from './signs';

/** A topic of a question bank, usually one handbook chapter or section. Defined by the bank. */
export interface Category {
  /** Stable id, unique within the bank; stored with exam history. */
  id: string;
  title: string;
  shortTitle: string;
  /** Handbook chapter(s) the topic covers. */
  source: string;
  summary: string;
}

/** A question as the app uses it: ids are namespaced by bank, options are a list. */
export interface Question {
  /** "<bankId>/<question id>", so progress from different banks never collides. */
  id: string;
  bankId: string;
  /** Category id within the bank. */
  category: string;
  handbookSection: string;
  flashcardPrompt: string;
  flashcardAnswer: string;
  questionText: string;
  /** Always four. */
  options: string[];
  correctIndex: number;
  explanation: string;
  signType: SignType | null;
}

/** The learner's history with one question, as flashcard and exam item. */
export interface CardProgress {
  questionId: string;
  repetitions: number;
  intervalDays: number;
  dueTimestamp: number;
  lapses: number;
  /** Every correct answer, from flashcard self-ratings and exams alike. */
  totalCorrect: number;
  totalIncorrect: number;
  lastReviewedAt: number;
  /** When the card was first studied as a flashcard; 0 = still new. Drives the daily new-card limit. */
  firstReviewedAt: number;
  /** Objective results from exams and drills only (self-ratings excluded). */
  examCorrect: number;
  examIncorrect: number;
  /** FSRS memory stability in days (0 = no FSRS state yet). */
  stability: number;
  /** FSRS difficulty, 1–10 (0 = no FSRS state yet). */
  difficulty: number;
}

export function newProgress(questionId: string): CardProgress {
  return {
    questionId,
    repetitions: 0,
    intervalDays: 0,
    dueTimestamp: 0,
    lapses: 0,
    totalCorrect: 0,
    totalIncorrect: 0,
    lastReviewedAt: 0,
    firstReviewedAt: 0,
    examCorrect: 0,
    examIncorrect: 0,
    stability: 0,
    difficulty: 0,
  };
}

export interface QuestionWithProgress {
  question: Question;
  progress: CardProgress | null;
}

export const RATINGS = ['again', 'hard', 'good', 'easy'] as const;
export type Rating = (typeof RATINGS)[number];

/** Persisted in exam history — never rename existing entries. */
export const EXAM_MODES = ['OFFICIAL_25', 'WEAK_TOPIC_DRILL', 'CATEGORY_DRILL', 'SIGNS_TEST'] as const;
/**
 * OFFICIAL_25 is the full practice knowledge test, sized by the bank's exam rules. The name dates
 * from when every test had 25 questions; it's persisted, so it stays.
 */
export type ExamMode = (typeof EXAM_MODES)[number];

/** Test-style modes hide feedback until the end and allow navigating/changing answers. */
export function isTestStyle(mode: ExamMode): boolean {
  return mode === 'OFFICIAL_25' || mode === 'SIGNS_TEST';
}

export interface ExamAttempt {
  id: string;
  bankId: string;
  mode: ExamMode;
  totalQuestions: number;
  correctCount: number;
  durationSeconds: number;
  timestamp: number;
  /** Category ids within the bank. */
  weakestCategory: string | null;
  categoryFilter: string | null;
  /** Questions actually answered; the rest counted as wrong. */
  answeredCount: number;
}

export interface CategoryMastery {
  category: Category;
  totalCards: number;
  reviewedCards: number;
  masteredCards: number;
  /** Studied flashcards due for review now. */
  dueCards: number;
  /** Flashcards never studied yet. */
  newCards: number;
  examCorrect: number;
  examIncorrect: number;
  /** Memory-strength estimate from flashcard progress, 0–100. */
  masteryPct: number;
  /** Exam/drill accuracy, or null if no exam answers yet. */
  accuracyPct: number | null;
  needsAttention: boolean;
}
