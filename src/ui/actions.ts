import type { Category } from '../domain/models';
import { type AppServices, navigate } from './hooks';

/** Cross-screen navigation shared by Home, Progress, and the test summary. */
export function openStudy({ study }: AppServices, category: Category | null) {
  study.selectCategory(category);
  navigate('study');
}

/** Starting a test from Home never discards one already underway; it resumes it instead. */
export function openKnowledgeTest({ exam }: AppServices) {
  if (!exam.isInProgress) exam.startKnowledgeTest();
  navigate('tests');
}

export function openDrill({ exam }: AppServices, category: Category | null) {
  if (!exam.isInProgress) exam.startWeakTopicDrill(category?.id ?? null, true);
  navigate('tests');
}
