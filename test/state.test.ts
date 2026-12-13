import { describe, expect, it } from 'vitest';
import { MemoryStore, Repository } from '../src/data/repository';
import { NEW_CARDS_PER_DAY } from '../src/domain/progressRules';
import { seededRng } from '../src/domain/random';
import { currentCard, StudyController } from '../src/state/study';
import { ExamController, examSelectors as ex } from '../src/state/exam';
import { homeView, progressView } from '../src/state/selectors';
import { DAY, NC, NC_QUESTIONS } from './helpers';

const BANK_SIZE = NC_QUESTIONS.length;

function setup(start = 1_000 * DAY + 10 * 3_600_000) {
  const store = new MemoryStore();
  let now = start;
  const clock = {
    now: () => now,
    advance: (ms: number) => {
      now += ms;
    },
    set: (ms: number) => {
      now = ms;
    },
  };
  const repo = new Repository(NC, store);
  return { store, repo, clock };
}

describe('Repository', () => {
  it('records exam results without counting them as studying the flashcard', () => {
    const { repo } = setup();
    repo.recordExamAnswerResult('us-nc/lic_01', true, 1_000);
    const afterCorrect = repo.progressFor('us-nc/lic_01')!;
    expect(afterCorrect.examCorrect).toBe(1);
    expect(afterCorrect.lapses).toBe(0);

    repo.recordExamAnswerResult('us-nc/lic_01', false, 2_000);
    const afterMiss = repo.progressFor('us-nc/lic_01')!;
    expect(afterMiss.examIncorrect).toBe(1);
    expect(afterMiss.lapses).toBe(1);
    expect(afterMiss.repetitions).toBe(0);
    expect(afterMiss.dueTimestamp).toBe(2_000);
    expect(afterMiss.firstReviewedAt, "Exam answers don't count as studying the flashcard").toBe(0);

    repo.recordAnkiReview('us-nc/lic_02', 'good', 3_000);
    const rated = repo.progressFor('us-nc/lic_02')!;
    expect(rated.examCorrect + rated.examIncorrect).toBe(0);
    expect(rated.firstReviewedAt).toBe(3_000);
  });

  it('persists to storage and survives a reload; reset wipes this bank only', () => {
    const { store, repo } = setup();
    repo.recordAnkiReview('us-nc/lic_01', 'good', 1_000);
    repo.saveExamAttempt({
      mode: 'OFFICIAL_25',
      totalQuestions: 25,
      correctCount: 20,
      answeredCount: 25,
      durationSeconds: 60,
      timestamp: 5,
      weakestCategory: null,
      categoryFilter: null,
    });
    repo.updateSettings({ testDateMillis: 42 * DAY });

    const reopened = new Repository(NC, store);
    expect(reopened.progressFor('us-nc/lic_01')?.repetitions).toBe(1);
    expect(reopened.examAttempts()).toHaveLength(1);
    expect(reopened.settings.testDateMillis).toBe(42 * DAY);

    store.setItem('unrelated', 'keep');
    reopened.resetAllProgress();
    expect(reopened.progressFor('us-nc/lic_01')).toBeNull();
    expect(reopened.examAttempts()).toHaveLength(0);
    expect(reopened.settings.testDateMillis, 'Reset keeps the test date').toBe(42 * DAY);
    expect(store.getItem('unrelated')).toBe('keep');
    expect(new Repository(NC, store).hasData).toBe(false);
  });

  it('ignores corrupt storage instead of crashing', () => {
    const store = new MemoryStore();
    store.setItem('ncpd.v1.progress.us-nc', '{not json');
    store.setItem('ncpd.v1.attempts.us-nc', JSON.stringify([{ mode: 'NOPE' }, null, 7]));
    store.setItem('ncpd.v1.settings', '"hello"');
    const repo = new Repository(NC, store);
    expect(repo.hasData).toBe(false);
    expect(repo.settings.testDateMillis).toBeNull();
  });

  it('keeps working in memory when the browser refuses writes', () => {
    const store = new MemoryStore();
    store.setItem = () => {
      throw new DOMException('Quota exceeded', 'QuotaExceededError');
    };
    const repo = new Repository(NC, store);
    repo.recordAnkiReview('us-nc/lic_01', 'good', 1_000);
    expect(repo.saveFailed).toBe(true);
    expect(repo.progressFor('us-nc/lic_01')?.repetitions).toBe(1);
  });

  it('round-trips a backup into a fresh browser and rejects foreign files', () => {
    const { repo } = setup();
    repo.recordAnkiReview('us-nc/lic_01', 'good', 1_000);
    repo.recordExamAnswerResult('us-nc/dwi_01', false, 2_000);
    repo.saveExamAttempt({
      mode: 'SIGNS_TEST',
      totalQuestions: 19,
      correctCount: 18,
      answeredCount: 19,
      durationSeconds: 90,
      timestamp: 3_000,
      weakestCategory: null,
      categoryFilter: null,
    });
    repo.updateSettings({ testDateMillis: 77 * DAY });
    const file = JSON.parse(JSON.stringify(repo.exportBackup(4_000)));

    const fresh = new Repository(NC, new MemoryStore());
    expect(fresh.importBackup(file)).toEqual({ cards: 2, attempts: 1 });
    expect(fresh.progressFor('us-nc/lic_01')).toEqual(repo.progressFor('us-nc/lic_01'));
    expect(fresh.progressFor('us-nc/dwi_01')).toEqual(repo.progressFor('us-nc/dwi_01'));
    expect(fresh.examAttempts()[0]?.mode).toBe('SIGNS_TEST');
    expect(fresh.settings.testDateMillis).toBe(77 * DAY);

    expect(() => fresh.importBackup({ hello: 1 })).toThrow(/isn't an NC Permit Deck backup/);
    expect(() => fresh.importBackup({ ...file, bankId: 'us-sc' })).toThrow(/different question bank/);
    expect(() => fresh.importBackup({ ...file, backupVersion: 99 })).toThrow(/newer version/);
    expect(fresh.progressFor('us-nc/lic_01'), 'A rejected file changes nothing').not.toBeNull();
  });
});

describe('StudyController', () => {
  it('limits new cards, interleaves topics, and reinserts Again cards', () => {
    const { repo, clock } = setup();
    const study = new StudyController(repo, clock.now, seededRng(1));
    let s = study.state;
    expect(s.queue).toHaveLength(NEW_CARDS_PER_DAY);
    expect(s.newCardsHeldBack).toBe(BANK_SIZE - NEW_CARDS_PER_DAY);
    // Round-robin: the first cards come from different topics.
    const firstTopics = s.queue.slice(0, NC.categories.length).map((it) => it.question.category);
    expect(new Set(firstTopics).size).toBe(NC.categories.length);

    const signs = NC.categories.find((c) => c.id === 'signs_markings')!;
    const signsCount = NC_QUESTIONS.filter((q) => q.category === signs.id).length;
    study.selectCategory(signs);
    s = study.state;
    expect(s.queue).toHaveLength(Math.min(signsCount, NEW_CARDS_PER_DAY));

    const firstId = currentCard(s)!.question.id;
    study.rateCard('again'); // ignored until flipped
    expect(study.state.reviewedInSession).toBe(0);
    study.flipCard();
    study.rateCard('again');
    s = study.state;
    expect(s.currentIndex).toBe(1);
    expect(s.againInSession).toBe(1);
    expect(s.queue).toHaveLength(Math.min(signsCount, NEW_CARDS_PER_DAY) + 1);
    expect(s.queue[4]?.question.id).toBe(firstId);

    const secondId = currentCard(s)!.question.id;
    study.flipCard();
    study.rateCard('good');

    // A new session: the lapsed card comes first; the Good one is scheduled out.
    study.selectCategory(signs);
    const reloaded = study.state.queue.map((it) => it.question.id);
    expect(reloaded[0]).toBe(firstId);
    expect(reloaded).not.toContain(secondId);
    expect(reloaded).toHaveLength(1 + Math.min(signsCount - 2, NEW_CARDS_PER_DAY - 2));

    // Practice-all mode includes every card in the topic.
    study.studyAllAhead();
    expect(study.state.includeAheadMode).toBe(true);
    expect(study.state.queue).toHaveLength(signsCount);
  });

  it('study ahead unlocks another batch of never-studied cards, remembered across reloads', () => {
    const { repo, store, clock } = setup();
    const study = new StudyController(repo, clock.now, seededRng(2));
    const firstBatch = study.state.queue.map((it) => it.question.id);
    for (let i = 0; i < NEW_CARDS_PER_DAY; i++) {
      study.flipCard();
      study.rateCard('good');
    }
    expect(study.state.isSessionComplete).toBe(true);
    study.selectCategory(null);
    expect(study.state.queue, 'Daily limit reached').toHaveLength(0);
    expect(study.state.newCardsHeldBack).toBe(BANK_SIZE - NEW_CARDS_PER_DAY);

    study.learnMoreNewCards();
    const second = study.state.queue.map((it) => it.question.id);
    expect(second).toHaveLength(NEW_CARDS_PER_DAY);
    expect(second.some((id) => firstBatch.includes(id))).toBe(false);
    expect(study.state.newCardsHeldBack).toBe(BANK_SIZE - 2 * NEW_CARDS_PER_DAY);

    const reopened = new StudyController(new Repository(NC, store), clock.now);
    expect(reopened.state.queue).toHaveLength(NEW_CARDS_PER_DAY);

    clock.advance(DAY); // the unlocked batch only applies to the day it was unlocked
    const tomorrow = new StudyController(new Repository(NC, store), clock.now);
    expect(tomorrow.state.newCardsHeldBack).toBeLessThanOrEqual(BANK_SIZE - 2 * NEW_CARDS_PER_DAY);
  });

  it('caps scheduled reviews at the day before the test date', () => {
    const { repo, clock } = setup(100 * DAY);
    repo.updateSettings({ testDateMillis: clock.now() + 2 * DAY });
    const study = new StudyController(repo, clock.now);
    const id = currentCard(study.state)!.question.id;
    study.flipCard();
    study.rateCard('easy');
    expect(repo.progressFor(id)!.dueTimestamp, 'Due the day before the test').toBe(clock.now() + DAY);
  });
});

describe('ExamController', () => {
  it('scores drills, saves attempts, expires timers, and abandons without saving', () => {
    const { repo, clock } = setup();
    const exam = new ExamController(repo, clock.now, seededRng(4));

    // Nothing answered: completed but not saved.
    exam.startKnowledgeTest();
    expect(exam.state.questions).toHaveLength(25);
    exam.submit();
    expect(exam.state.phase).toBe('completed');
    expect(exam.state.attemptSaved).toBe(false);
    expect(repo.examAttempts()).toHaveLength(0);

    exam.startWeakTopicDrill('alcohol_dwi', true);
    expect(exam.state.mode).toBe('CATEGORY_DRILL');
    expect(ex.revealsFeedback(exam.state)).toBe(true);
    for (let i = 0; i < 10; i++) {
      expect(exam.state.currentIndex).toBe(i);
      const q = ex.currentQuestion(exam.state)!;
      const chosen = i < 8 ? q.correctIndex : (q.correctIndex + 1) % 4;
      exam.nextQuestion(); // locked until answered
      expect(exam.state.currentIndex).toBe(i);
      exam.selectAnswer(chosen);
      expect(ex.isAnswerLocked(exam.state)).toBe(true);
      exam.selectAnswer((chosen + 1) % 4); // can't change a drill answer
      expect(ex.selectedOptionIndex(exam.state)).toBe(chosen);
      exam.nextQuestion();
    }
    expect(exam.state.phase).toBe('completed');
    expect(ex.correctCount(exam.state)).toBe(8);
    expect(ex.passed(exam.state, 80)).toBe(true);
    expect(repo.examAttempts()[0]?.weakestCategory).toBe('alcohol_dwi');

    exam.startWeakTopicDrill(null, true);
    exam.selectAnswer(0);
    clock.advance(10 * 60 * 1000 + 1);
    exam.tick();
    expect(exam.state.timeExpired).toBe(true);
    expect(exam.state.remainingSeconds).toBe(0);
    expect(repo.examAttempts()).toHaveLength(2);
    expect(repo.examAttempts()[0]?.durationSeconds).toBe(600);

    exam.startWeakTopicDrill(null, false);
    exam.selectAnswer(0);
    exam.abandon();
    expect(exam.state.phase).toBe('lobby');
    expect(repo.examAttempts()).toHaveLength(2);
    exam.dispose();
  });

  it('the knowledge test is test-style: navigate, flag, change answers, record on submit', () => {
    const { repo, clock } = setup();
    const exam = new ExamController(repo, clock.now, seededRng(5));
    exam.startKnowledgeTest();
    expect(ex.revealsFeedback(exam.state)).toBe(false);
    const q0 = ex.currentQuestion(exam.state)!;
    exam.selectAnswer((q0.correctIndex + 1) % 4);
    exam.selectAnswer(q0.correctIndex); // changing is allowed
    expect(ex.isAnswerLocked(exam.state)).toBe(false);
    expect(ex.selectedOptionIndex(exam.state)).toBe(q0.correctIndex);
    exam.nextQuestion();
    exam.nextQuestion();
    expect(exam.state.currentIndex).toBe(2);
    exam.toggleFlag();
    expect(ex.isCurrentFlagged(exam.state)).toBe(true);
    exam.previousQuestion();
    expect(exam.state.currentIndex).toBe(1);
    exam.goToQuestion(24);
    exam.nextQuestion(); // no wrap past the end
    expect(exam.state.phase).toBe('inProgress');
    expect(exam.state.currentIndex).toBe(24);

    expect(repo.progressFor(q0.id), 'Not recorded until submitted').toBeNull();
    clock.advance(65_000);
    exam.submit();
    expect(ex.correctCount(exam.state)).toBe(1);
    expect(ex.passed(exam.state, 80)).toBe(false);
    expect(repo.progressFor(q0.id)!.examCorrect).toBe(1);
    expect(repo.examAttempts()[0]).toMatchObject({ mode: 'OFFICIAL_25', answeredCount: 1, durationSeconds: 65 });
    exam.dispose();
  });

  it("the signs test doesn't touch flashcard progress", () => {
    const { repo, clock } = setup();
    const exam = new ExamController(repo, clock.now, seededRng(6));
    exam.startSignsTest();
    expect(exam.state.mode).toBe('SIGNS_TEST');
    expect(exam.state.timerEnabled).toBe(false);
    expect(exam.state.questions.every((q) => q.signType != null)).toBe(true);
    exam.state.questions.forEach((q, i) => {
      exam.goToQuestion(i);
      exam.selectAnswer(q.correctIndex);
    });
    exam.submit();
    expect(ex.passed(exam.state, 80)).toBe(true);
    expect(ex.weakestCategory(exam.state)).toBeNull();
    expect(repo.hasData).toBe(true);
    expect(repo.questionsWithProgress().every((it) => it.progress == null)).toBe(true);
    expect(repo.examAttempts()[0]?.mode).toBe('SIGNS_TEST');
  });

  it('resumes a test after a reload, and grades it if time ran out while closed', () => {
    const { repo, store, clock } = setup();
    const exam = new ExamController(repo, clock.now, seededRng(7));
    exam.startKnowledgeTest();
    exam.selectAnswer(0);
    exam.goToQuestion(3);
    exam.toggleFlag();
    exam.dispose();

    clock.advance(5 * 60_000);
    const resumed = new ExamController(new Repository(NC, store), clock.now);
    expect(resumed.state.phase).toBe('inProgress');
    expect(resumed.state.currentIndex).toBe(3);
    expect(resumed.state.flagged).toHaveLength(1);
    expect(resumed.state.remainingSeconds).toBe(25 * 60);
    resumed.dispose();

    clock.advance(60 * 60_000);
    const repo2 = new Repository(NC, store);
    const late = new ExamController(repo2, clock.now);
    expect(late.state.phase).toBe('completed');
    expect(late.state.timeExpired).toBe(true);
    expect(repo2.examAttempts()).toHaveLength(1);

    late.returnToLobby();
    expect(new ExamController(new Repository(NC, store), clock.now).state.phase).toBe('lobby');
  });
});

describe('home and progress views', () => {
  it('reflect reviews, exams, and a full reset', () => {
    const { repo, clock } = setup();
    let home = homeView(repo, clock.now());
    expect(home.totalCards).toBe(BANK_SIZE);
    expect(home.reviewsDueCount).toBe(0);
    expect(home.newCardsTodayCount).toBe(NEW_CARDS_PER_DAY);
    expect(home.readinessPct, 'No readiness until a practice test is taken').toBeNull();
    expect(progressView(repo, clock.now()).overallAccuracyPct).toBeNull();

    const attempt = (correct: number, answered: number, ts: number) =>
      repo.saveExamAttempt({
        mode: 'OFFICIAL_25',
        totalQuestions: 25,
        correctCount: correct,
        answeredCount: answered,
        durationSeconds: 600,
        timestamp: ts,
        weakestCategory: null,
        categoryFilter: null,
      });
    attempt(21, 25, 1);
    home = homeView(repo, clock.now());
    expect(home.readinessPct).toBe(84);
    expect(home.readinessTestCount).toBe(1);
    attempt(5, 5, 2); // mostly unanswered: doesn't count toward readiness
    expect(homeView(repo, clock.now()).readinessPct).toBe(84);

    // Two lapsed cards in one topic: due now and flagged as the weakest topic.
    repo.recordAnkiReview('us-nc/pts_01', 'again', clock.now() - 1_000);
    repo.recordAnkiReview('us-nc/pts_02', 'again', clock.now() - 1_000);
    home = homeView(repo, clock.now());
    expect(home.reviewsDueCount).toBe(2);
    expect(home.topWeakCategory?.category.id).toBe('points_privileges');
    const prog = progressView(repo, clock.now());
    expect(prog.weakTopicCount).toBe(1);
    expect(prog.totalReviewed).toBe(2);
    expect(prog.categoryMasteries[0]?.category.id, 'Weakest topic listed first').toBe('points_privileges');
    expect(prog.overallAccuracyPct, "Self-ratings aren't exam accuracy").toBeNull();

    repo.resetAllProgress();
    expect(progressView(repo, clock.now()).totalReviewed).toBe(0);
    expect(progressView(repo, clock.now()).examAttempts).toHaveLength(0);
    expect(homeView(repo, clock.now()).readinessPct).toBeNull();
  });

  it('counts days to the test date by calendar day', () => {
    const { repo } = setup();
    const now = new Date(2026, 2, 7, 23, 30).getTime(); // the night before a DST change in the US
    repo.updateSettings({ testDateMillis: new Date(2026, 2, 10).getTime() });
    expect(homeView(repo, now).daysUntilTest).toBe(3);
    repo.updateSettings({ testDateMillis: new Date(2026, 2, 7).getTime() });
    expect(homeView(repo, now).daysUntilTest).toBe(0);
    repo.updateSettings({ testDateMillis: new Date(2026, 2, 6).getTime() });
    expect(homeView(repo, now).daysUntilTest).toBeNull();
  });
});
