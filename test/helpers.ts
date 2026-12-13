import bankJson from '../src/banks/us-nc.json';
import { type BankFile, parseBank } from '../src/domain/bank';
import { type CardProgress, newProgress, type QuestionWithProgress } from '../src/domain/models';

/** The bundled North Carolina bank. */
export const NC = parseBank(bankJson);
export const NC_FILE = bankJson as unknown as BankFile;
export const NC_QUESTIONS = NC.questions;

export const DAY = 86_400_000;

export function progress(questionId: string, patch: Partial<CardProgress> = {}): CardProgress {
  return { ...newProgress(questionId), ...patch };
}

export function items(f: (id: string, category: string) => CardProgress | null = () => null): QuestionWithProgress[] {
  return NC_QUESTIONS.map((q) => ({ question: q, progress: f(q.id, q.category) }));
}

export function byId(id: string) {
  const q = NC_QUESTIONS.find((x) => x.id === id);
  if (!q) throw new Error(`No question ${id}`);
  return q;
}
