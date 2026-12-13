import type { Category, Question } from './models';
import { type SignType, signTypeOrNull } from './signs';

/**
 * A self-contained question bank for one jurisdiction's knowledge test, loaded from JSON.
 *
 * The format is documented in docs/question-bank.md and described by
 * docs/question-bank.schema.json. Bundled banks live in src/banks/<id>.json.
 */
export interface BankFile {
  /** Format of this file; bump when making incompatible changes to the schema. */
  formatVersion: number;
  /** Stable, unique id such as "us-nc". Prefixes every question id, so never change it. */
  id: string;
  /** Display name of the jurisdiction, e.g. "North Carolina". */
  name: string;
  /** BCP 47 language tag of the content. */
  language: string;
  /** Content version, bumped whenever questions change. */
  version: string;
  source: { title: string; publisher: string; edition?: string; url?: string };
  exam: ExamRules;
  categories: Category[];
  /** Short reference facts shown in the signs guide. */
  keyFacts?: string[];
  /** Sign meanings for this jurisdiction, keyed by sign type name. */
  signs?: Record<string, SignText>;
  questions: BankQuestion[];
}

export interface ExamRules {
  /** Questions in a full practice knowledge test. */
  questionCount: number;
  /** Practice pass mark used by the app. */
  passPercent: number;
  timeLimitMinutes: number;
  /** Present if the jurisdiction tests sign recognition; enables the practice signs test. */
  signsTest?: {
    /** Category that sign-test results and sign questions belong to. */
    category: string;
    /** Handbook citation shown with sign-test answers. */
    source: string;
  };
}

export interface SignText {
  meaning: string;
  shortMeaning: string;
}

export interface BankQuestion {
  /** Unique within the bank. Progress is keyed by it, so never reuse or renumber ids. */
  id: string;
  category: string;
  /** Handbook citation, including page numbers. */
  source: string;
  flashcard: { front: string; back: string };
  question: string;
  options: string[];
  /** Zero-based index into options. Options are shuffled when shown. */
  answer: number;
  explanation: string;
  /** Optional sign type name to draw alongside the question. */
  sign?: string;
}

export const FORMAT_VERSION = 1;
export const OPTION_COUNT = 4;
export const ID_SEPARATOR = '/';
const ID_PATTERN = /^[a-z0-9]+(-[a-z0-9]+)*$/;
const QUESTION_ID_PATTERN = /^[A-Za-z0-9_-]+$/;

/** A parsed, validated bank with lookups the app needs. */
export class QuestionBank {
  readonly id: string;
  readonly name: string;
  readonly version: string;
  readonly source: BankFile['source'];
  readonly exam: ExamRules;
  readonly categories: Category[];
  readonly keyFacts: string[];
  readonly signs: Record<string, SignText>;
  readonly categoriesById: Map<string, Category>;
  /** Signs this bank describes, in file order, with their jurisdiction-specific wording. */
  readonly signTexts: [SignType, SignText][];
  /** Every question in app form, with bank-namespaced ids. */
  readonly questions: Question[];

  constructor(readonly file: BankFile) {
    this.id = file.id;
    this.name = file.name;
    this.version = file.version;
    this.source = file.source;
    this.exam = file.exam;
    this.categories = file.categories;
    this.keyFacts = file.keyFacts ?? [];
    this.signs = file.signs ?? {};
    this.categoriesById = new Map(file.categories.map((c) => [c.id, c]));
    this.signTexts = Object.entries(this.signs).flatMap(([name, text]) => {
      const type = signTypeOrNull(name);
      return type ? [[type, text] as [SignType, SignText]] : [];
    });
    this.questions = file.questions.map((q) => ({
      id: this.storedId(q.id),
      bankId: file.id,
      category: q.category,
      handbookSection: q.source,
      flashcardPrompt: q.flashcard.front,
      flashcardAnswer: q.flashcard.back,
      questionText: q.question,
      options: q.options.slice(),
      correctIndex: q.answer,
      explanation: q.explanation,
      signType: signTypeOrNull(q.sign),
    }));
  }

  category(id: string | null | undefined): Category | undefined {
    return id == null ? undefined : this.categoriesById.get(id);
  }

  /** Globally unique id of a question in this bank, as stored with progress. */
  storedId(localId: string): string {
    return `${this.id}${ID_SEPARATOR}${localId}`;
  }
}

/** Structural problems that would break the app, as human-readable messages; empty if valid. */
export function validateBank(bank: BankFile): string[] {
  const problems: string[] = [];
  const add = (msg: string) => problems.push(msg);
  const categoryIds = new Set((bank.categories ?? []).map((c) => c.id));
  const signs = bank.signs ?? {};
  const knownSigns = Object.keys(signs).filter((s) => signTypeOrNull(s) != null);

  if (bank.formatVersion !== FORMAT_VERSION) add(`Unsupported formatVersion ${bank.formatVersion}`);
  if (!ID_PATTERN.test(bank.id ?? '')) {
    add(`Bank id "${bank.id}" must be lowercase letters, digits, and dashes`);
  }
  if (!bank.categories?.length) add('No categories');
  if (!bank.questions?.length) add('No questions');

  duplicates((bank.categories ?? []).map((c) => c.id)).forEach((id) =>
    add(`Duplicate category id "${id}"`),
  );
  duplicates((bank.questions ?? []).map((q) => q.id)).forEach((id) =>
    add(`Duplicate question id "${id}"`),
  );

  const exam = bank.exam;
  if (!exam) {
    add('Missing exam rules');
  } else {
    if (!(exam.questionCount > 0)) add('exam.questionCount must be positive');
    if (!(exam.passPercent >= 1 && exam.passPercent <= 100)) add('exam.passPercent must be 1–100');
    if (!(exam.timeLimitMinutes > 0)) add('exam.timeLimitMinutes must be positive');
    if (exam.signsTest) {
      if (!categoryIds.has(exam.signsTest.category)) {
        add(`exam.signsTest.category "${exam.signsTest.category}" is not a category`);
      }
      if (knownSigns.length < 4) add('The signs test needs at least 4 signs');
    }
  }
  Object.keys(signs)
    .filter((s) => signTypeOrNull(s) == null)
    .forEach((s) => add(`Unknown sign "${s}"`));

  const used = new Set((bank.questions ?? []).map((q) => q.category));
  (bank.categories ?? [])
    .filter((c) => !used.has(c.id))
    .forEach((c) => add(`Category "${c.id}" has no questions`));

  for (const q of bank.questions ?? []) {
    const at = `Question "${q.id}"`;
    if (!QUESTION_ID_PATTERN.test(q.id)) add(`${at}: id must be letters, digits, '_' or '-'`);
    if (!categoryIds.has(q.category)) add(`${at}: unknown category "${q.category}"`);
    const options = Array.isArray(q.options) ? q.options : [];
    if (options.length !== OPTION_COUNT) add(`${at}: needs exactly ${OPTION_COUNT} options`);
    if (!Number.isInteger(q.answer) || q.answer < 0 || q.answer >= options.length) {
      add(`${at}: answer index ${q.answer} out of range`);
    }
    if (new Set(options.map((o) => o.trim().toLowerCase())).size !== options.length) {
      add(`${at}: options must be distinct`);
    }
    const fields = [q.source, q.flashcard?.front, q.flashcard?.back, q.question, q.explanation, ...options];
    if (fields.some((f) => typeof f !== 'string' || f.trim() === '')) add(`${at}: has an empty field`);
    if (q.sign != null && signTypeOrNull(q.sign) == null) add(`${at}: unknown sign "${q.sign}"`);
  }
  return problems;
}

/** Parses a bank and rejects it if validation finds problems. Unknown keys are ignored. */
export function parseBank(json: unknown): QuestionBank {
  const file = (typeof json === 'string' ? JSON.parse(json) : json) as BankFile;
  const problems = validateBank(file);
  if (problems.length > 0) {
    throw new Error(`Question bank "${file.id}" is invalid:\n${problems.join('\n')}`);
  }
  return new QuestionBank(file);
}

function duplicates(ids: string[]): string[] {
  const seen = new Set<string>();
  const dupes = new Set<string>();
  for (const id of ids) (seen.has(id) ? dupes : seen).add(id);
  return [...dupes];
}
