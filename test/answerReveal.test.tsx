// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/preact';
import { afterEach, describe, expect, it } from 'vitest';
import { MemoryStore, Repository } from '../src/data/repository';
import { seededRng } from '../src/domain/random';
import { ExamController, examSelectors } from '../src/state/exam';
import { currentCard, StudyController } from '../src/state/study';
import { AppContext, type AppServices } from '../src/ui/hooks';
import { StudyScreen } from '../src/ui/screens/Study';
import { TestsScreen } from '../src/ui/screens/Tests';
import { NC } from './helpers';

function services(): AppServices {
  const repo = new Repository(NC, new MemoryStore());
  return {
    repo,
    study: new StudyController(repo, Date.now, seededRng(1)),
    exam: new ExamController(repo, Date.now, seededRng(1)),
  };
}

const has = (text: string) => document.body.textContent!.includes(text);

afterEach(() => cleanup());

describe('answer reveal', () => {
  it("the next card never shows its answer", async () => {
    const s = services();
    render(
      <AppContext.Provider value={s}>
        <StudyScreen />
      </AppContext.Provider>,
    );
    const first = currentCard(s.study.state)!.question;
    const second = s.study.state.queue[1]!.question;
    expect(has(first.flashcardAnswer)).toBe(false);

    fireEvent.click(screen.getByText('Show answer'));
    expect(has(first.flashcardAnswer)).toBe(true);

    fireEvent.click(screen.getByText('Good'));
    expect(has(second.flashcardPrompt)).toBe(true);
    expect(has(second.flashcardAnswer)).toBe(false);
    expect(has(second.explanation)).toBe(false);
    expect(has(first.flashcardAnswer)).toBe(false);
  });

  it("a drill hides the next question's explanation", () => {
    const s = services();
    s.exam.startWeakTopicDrill('alcohol_dwi', false);
    render(
      <AppContext.Provider value={s}>
        <TestsScreen />
      </AppContext.Provider>,
    );
    const first = examSelectors.currentQuestion(s.exam.state)!;
    const second = s.exam.state.questions[1]!;
    fireEvent.click(screen.getByText(first.options[0]!));
    expect(has(first.explanation)).toBe(true);

    fireEvent.click(screen.getByText('Next question'));
    expect(has(second.questionText)).toBe(true);
    expect(has(second.explanation)).toBe(false);
    s.exam.dispose();
  });
});
