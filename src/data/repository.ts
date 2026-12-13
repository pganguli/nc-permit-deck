import type { QuestionBank } from '../domain/bank';
import { applyExamMiss, schedule } from '../domain/fsrs';
import {
  type CardProgress,
  EXAM_MODES,
  type ExamAttempt,
  type ExamMode,
  newProgress,
  type QuestionWithProgress,
  type Rating,
} from '../domain/models';

/** The subset of the Web Storage API the app uses; tests pass an in-memory version. */
export interface KeyValueStore {
  getItem(key: string): string | null;
  setItem(key: string, value: string): void;
  removeItem(key: string): void;
}

export class MemoryStore implements KeyValueStore {
  readonly data = new Map<string, string>();
  getItem(key: string) {
    return this.data.get(key) ?? null;
  }
  setItem(key: string, value: string) {
    this.data.set(key, value);
  }
  removeItem(key: string) {
    this.data.delete(key);
  }
}

/** Every key the app writes starts with this, so other sites' data on the same origin is untouched. */
export const STORAGE_PREFIX = 'ncpd.v1.';

export interface Settings {
  /** Local midnight of the learner's scheduled DMV test day, or null if not set. */
  testDateMillis: number | null;
  /** New cards unlocked beyond the daily limit by studying ahead, and the day they apply to. */
  extraNewCards: number;
  extraNewCardsDay: number;
}

const DEFAULT_SETTINGS: Settings = { testDateMillis: null, extraNewCards: 0, extraNewCardsDay: 0 };

export const BACKUP_APP_ID = 'nc-permit-deck';
export const BACKUP_VERSION = 1;

/** What "Save backup" writes: everything needed to restore progress in another browser. */
export interface BackupFile {
  app: typeof BACKUP_APP_ID;
  backupVersion: number;
  exportedAt: string;
  bankId: string;
  bankVersion: string;
  progress: CardProgress[];
  examAttempts: ExamAttempt[];
  settings: { testDateMillis: number | null };
}

/**
 * Progress, exam history, and settings for one question bank, kept in Web Storage.
 *
 * Reads come from an in-memory copy; every change is written through immediately (storage is
 * synchronous, so nothing is ever left half-saved). If the browser refuses the write, the app
 * keeps working from memory and `saveFailed` tells the UI to warn the learner.
 */
export class Repository {
  private progress = new Map<string, CardProgress>();
  private attempts: ExamAttempt[] = [];
  private _settings: Settings = DEFAULT_SETTINGS;
  private cachedItems: QuestionWithProgress[] | null = null;
  private listeners = new Set<() => void>();
  /** True once a write has failed (private mode, quota, storage disabled). */
  saveFailed = false;

  constructor(
    readonly bank: QuestionBank,
    private readonly store: KeyValueStore,
  ) {
    this.load();
  }

  private key(name: string) {
    return `${STORAGE_PREFIX}${name}.${this.bank.id}`;
  }

  private get settingsKey() {
    return `${STORAGE_PREFIX}settings`;
  }

  /** Re-reads everything from storage, e.g. after another tab changed it. */
  reload() {
    this.load();
    this.emit();
  }

  private load() {
    const progress = readJson(this.store, this.key('progress'));
    this.progress = new Map();
    if (progress && typeof progress === 'object') {
      for (const raw of Object.values(progress as Record<string, unknown>)) {
        const p = sanitizeProgress(raw);
        if (p) this.progress.set(p.questionId, p);
      }
    }
    const attempts = readJson(this.store, this.key('attempts'));
    this.attempts = Array.isArray(attempts)
      ? attempts.flatMap((a) => sanitizeAttempt(a, this.bank.id) ?? []).sort((a, b) => b.timestamp - a.timestamp)
      : [];
    const settings = readJson(this.store, this.settingsKey);
    this._settings = sanitizeSettings(settings);
    this.cachedItems = null;
  }

  subscribe(listener: () => void): () => void {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  }

  private emit() {
    for (const l of this.listeners) l();
  }

  private write(key: string, value: unknown) {
    try {
      if (value == null) this.store.removeItem(key);
      else this.store.setItem(key, JSON.stringify(value));
    } catch {
      this.saveFailed = true;
    }
  }

  private persistProgress() {
    this.cachedItems = null;
    this.write(this.key('progress'), Object.fromEntries(this.progress));
  }

  private persistAttempts() {
    this.write(this.key('attempts'), this.attempts);
  }

  /** Every question of the bank with its progress, ordered by category then id. */
  questionsWithProgress(): QuestionWithProgress[] {
    if (this.cachedItems == null) {
      this.cachedItems = this.bank.questions
        .slice()
        .sort((a, b) => compare(a.category, b.category) || compare(a.id, b.id))
        .map((question) => ({ question, progress: this.progress.get(question.id) ?? null }));
    }
    return this.cachedItems;
  }

  progressFor(questionId: string): CardProgress | null {
    return this.progress.get(questionId) ?? null;
  }

  /** Newest first. */
  examAttempts(): readonly ExamAttempt[] {
    return this.attempts;
  }

  get settings(): Readonly<Settings> {
    return this._settings;
  }

  updateSettings(patch: Partial<Settings>) {
    this._settings = { ...this._settings, ...patch };
    this.write(this.settingsKey, this._settings);
    this.emit();
  }

  recordAnkiReview(questionId: string, rating: Rating, nowMillis: number, capDueAtMillis: number | null = null) {
    this.progress.set(questionId, schedule(this.progressFor(questionId), questionId, rating, nowMillis, capDueAtMillis));
    this.persistProgress();
    this.emit();
  }

  recordExamAnswerResult(questionId: string, isCorrect: boolean, nowMillis: number) {
    const existing = this.progressFor(questionId) ?? newProgress(questionId);
    let updated: CardProgress;
    if (isCorrect && existing.firstReviewedAt > 0) {
      // Already a studied flashcard: a correct answer is a successful recall for FSRS, so the
      // memory model (which depends on time since the last review) stays consistent.
      updated = { ...schedule(existing, questionId, 'good', nowMillis), examCorrect: existing.examCorrect + 1 };
    } else if (isCorrect) {
      updated = {
        ...existing,
        totalCorrect: existing.totalCorrect + 1,
        examCorrect: existing.examCorrect + 1,
        lastReviewedAt: nowMillis,
      };
    } else {
      // A miss is a lapse in FSRS terms: weaken the memory and make the card due now so the
      // concept resurfaces in Study.
      updated = {
        ...applyExamMiss(existing, nowMillis),
        totalIncorrect: existing.totalIncorrect + 1,
        examIncorrect: existing.examIncorrect + 1,
      };
    }
    this.progress.set(questionId, updated);
    this.persistProgress();
    this.emit();
  }

  saveExamAttempt(attempt: Omit<ExamAttempt, 'id' | 'bankId'>) {
    const saved: ExamAttempt = { ...attempt, id: newId(), bankId: this.bank.id };
    this.attempts = [saved, ...this.attempts].sort((a, b) => b.timestamp - a.timestamp);
    this.persistAttempts();
    this.emit();
  }

  /** Wipes progress, exam history, and any session in progress for this bank. Keeps the test date. */
  resetAllProgress() {
    this.progress.clear();
    this.attempts = [];
    this.persistProgress();
    this.persistAttempts();
    this.writeSession('exam', null);
    this.updateSettings({ extraNewCards: 0, extraNewCardsDay: 0 });
  }

  /** Small per-bank state that should survive a reload, like a test in progress. */
  readSession<T>(name: string): T | null {
    return (readJson(this.store, this.key(`session.${name}`)) as T | null) ?? null;
  }

  writeSession(name: string, value: unknown) {
    this.write(this.key(`session.${name}`), value);
  }

  /** Whether the learner has anything worth backing up. */
  get hasData(): boolean {
    return this.progress.size > 0 || this.attempts.length > 0;
  }

  exportBackup(nowMillis: number): BackupFile {
    return {
      app: BACKUP_APP_ID,
      backupVersion: BACKUP_VERSION,
      exportedAt: new Date(nowMillis).toISOString(),
      bankId: this.bank.id,
      bankVersion: this.bank.version,
      progress: [...this.progress.values()],
      examAttempts: this.attempts,
      settings: { testDateMillis: this._settings.testDateMillis },
    };
  }

  /**
   * Replaces this bank's progress, history, and test date with a backup's. Throws with a message
   * for the learner if the file isn't a backup of this app and bank.
   */
  importBackup(data: unknown): { cards: number; attempts: number } {
    const file = data as Partial<BackupFile> | null;
    if (!file || typeof file !== 'object' || file.app !== BACKUP_APP_ID) {
      throw new Error("This file isn't an NC Permit Deck backup.");
    }
    if (typeof file.backupVersion !== 'number' || file.backupVersion > BACKUP_VERSION) {
      throw new Error('This backup was made by a newer version of the app. Update the app and try again.');
    }
    if (file.bankId !== this.bank.id) {
      throw new Error(`This backup is for a different question bank (${String(file.bankId)}).`);
    }
    const progress = Array.isArray(file.progress) ? file.progress.flatMap((p) => sanitizeProgress(p) ?? []) : [];
    const attempts = Array.isArray(file.examAttempts)
      ? file.examAttempts.flatMap((a) => sanitizeAttempt(a, this.bank.id) ?? [])
      : [];
    this.progress = new Map(progress.map((p) => [p.questionId, p]));
    this.attempts = attempts.sort((a, b) => b.timestamp - a.timestamp);
    this.persistProgress();
    this.persistAttempts();
    this.writeSession('exam', null);
    this.updateSettings({
      testDateMillis: finiteOrNull(file.settings?.testDateMillis),
      extraNewCards: 0,
      extraNewCardsDay: 0,
    });
    return { cards: progress.length, attempts: attempts.length };
  }
}

function readJson(store: KeyValueStore, key: string): unknown {
  try {
    const text = store.getItem(key);
    return text == null ? null : JSON.parse(text);
  } catch {
    return null;
  }
}

const compare = (a: string, b: string) => (a < b ? -1 : a > b ? 1 : 0);

const num = (v: unknown, fallback = 0) => (typeof v === 'number' && Number.isFinite(v) ? v : fallback);

const finiteOrNull = (v: unknown) => (typeof v === 'number' && Number.isFinite(v) ? v : null);

const strOrNull = (v: unknown) => (typeof v === 'string' ? v : null);

function newId(): string {
  return typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `${Date.now().toString(36)}-${Math.random().toString(36).slice(2)}`;
}

/** Accepts stored or imported progress, filling gaps with defaults; null if unusable. */
function sanitizeProgress(raw: unknown): CardProgress | null {
  if (!raw || typeof raw !== 'object') return null;
  const r = raw as Record<string, unknown>;
  if (typeof r.questionId !== 'string' || r.questionId === '') return null;
  const base = newProgress(r.questionId);
  for (const key of Object.keys(base) as (keyof CardProgress)[]) {
    if (key !== 'questionId') (base[key] as number) = num(r[key]);
  }
  return base;
}

function sanitizeAttempt(raw: unknown, bankId: string): ExamAttempt | null {
  if (!raw || typeof raw !== 'object') return null;
  const r = raw as Record<string, unknown>;
  if (!EXAM_MODES.includes(r.mode as ExamMode)) return null;
  const totalQuestions = num(r.totalQuestions);
  if (totalQuestions <= 0) return null;
  return {
    id: typeof r.id === 'string' && r.id ? r.id : newId(),
    bankId,
    mode: r.mode as ExamMode,
    totalQuestions,
    correctCount: num(r.correctCount),
    durationSeconds: num(r.durationSeconds),
    timestamp: num(r.timestamp),
    weakestCategory: strOrNull(r.weakestCategory),
    categoryFilter: strOrNull(r.categoryFilter),
    answeredCount: num(r.answeredCount, totalQuestions),
  };
}

function sanitizeSettings(raw: unknown): Settings {
  const r = (raw && typeof raw === 'object' ? raw : {}) as Record<string, unknown>;
  return {
    testDateMillis: finiteOrNull(r.testDateMillis),
    extraNewCards: num(r.extraNewCards),
    extraNewCardsDay: num(r.extraNewCardsDay),
  };
}
