import { useEffect, useRef, useState } from 'preact/hooks';
import type { Question } from '../../domain/models';
import { examSelectors as ex, type ExamState } from '../../state/exam';
import { openStudy } from '../actions';
import { Card, Dialog, formatSeconds, ProgressBar, plural } from '../components';
import { useHotkeys, useServices, useSubscription } from '../hooks';
import { Icon } from '../icons';
import { RoadSign } from '../RoadSign';

const LETTERS = ['A', 'B', 'C', 'D'];

export function TestsScreen() {
  const { exam } = useServices();
  useSubscription(exam);
  const s = exam.state;
  if (s.phase === 'inProgress') return <ActiveExam s={s} />;
  if (s.phase === 'completed') return <ExamSummary s={s} />;
  return <Lobby />;
}

function Lobby() {
  const { exam, repo } = useServices();
  const bank = repo.bank;
  const [timer, setTimer] = useState(true);
  const [showTopics, setShowTopics] = useState(false);
  const rules = bank.exam;

  return (
    <div class="screen stack-18">
      <header class="stack-4">
        <h1 class="headline-lg">Practice tests</h1>
        <p class="body-md muted">Rehearse the DMV knowledge and signs tests, or drill weak topics.</p>
      </header>

      <div class="card card-navy pad-20 stack-12">
        <h2 class="title-lg">Practice knowledge test</h2>
        <p class="body-sm">
          {plural(rules.questionCount, '%d question', '%d questions')} across all {bank.categories.length} topics ·{' '}
          {rules.timeLimitMinutes}:00 timer · no feedback until you submit. The length, timer, and {rules.passPercent}%
          target are practice settings; the handbook doesn't publish the real test's.
        </p>
        <button type="button" class="btn btn-accent btn-lg" onClick={() => exam.startKnowledgeTest()}>
          Start test
        </button>
      </div>

      {rules.signsTest && (
        <Card class="pad-20 stack-12">
          <h2 class="title-lg navy">Practice signs test</h2>
          <p class="body-sm muted">The DMV signs test is separate: identify each sign by its shape and color alone.</p>
          <button type="button" class="btn btn-accent" onClick={() => exam.startSignsTest()}>
            Start signs test
          </button>
        </Card>
      )}

      <Card class="pad-20 stack-12">
        <h2 class="title-lg navy">Weak-topic drill</h2>
        <p class="body-sm muted">10 questions mixed from your weakest topics, with instant explanations.</p>
        <label class="switch-row">
          <span class="body-md">10-minute timer</span>
          <input
            type="checkbox"
            role="switch"
            class="switch"
            checked={timer}
            onChange={(e) => setTimer((e.target as HTMLInputElement).checked)}
          />
        </label>
        <button type="button" class="btn btn-accent" onClick={() => exam.startWeakTopicDrill(null, timer)}>
          Start drill
        </button>
      </Card>

      <Card class="list">
        <button
          type="button"
          class="list-row list-row-lg"
          aria-expanded={showTopics}
          aria-controls="topic-drills"
          onClick={() => setShowTopics(!showTopics)}
        >
          <span class="grow">
            <span class="title-md navy block">Drill one topic</span>
            <span class="body-sm muted block">10 questions from a single handbook topic</span>
          </span>
          <Icon name={showTopics ? 'chevronUp' : 'chevronDown'} class="navy" />
        </button>
        <div id="topic-drills" hidden={!showTopics}>
          {bank.categories.map((c) => (
            <button key={c.id} type="button" class="list-row" onClick={() => exam.startWeakTopicDrill(c.id, timer)}>
              <span class="body-md grow">{c.title}</span>
              <Icon name="chevronRight" class="accent" />
            </button>
          ))}
        </div>
      </Card>
    </div>
  );
}

function ActiveExam({ s }: { s: ExamState }) {
  const { exam } = useServices();
  const [endOpen, setEndOpen] = useState(false);
  const q = ex.currentQuestion(s);
  const reveals = ex.revealsFeedback(s);
  const locked = ex.isAnswerLocked(s);
  const selected = ex.selectedOptionIndex(s);
  const isLast = ex.isLastQuestion(s);

  const scrollRef = useRef<HTMLDivElement>(null);
  useEffect(() => {
    scrollRef.current?.scrollTo?.({ top: 0 });
    window.scrollTo?.({ top: 0 });
  }, [s.currentIndex]);

  useHotkeys(
    (e) => {
      const key = e.key.toLowerCase();
      const idx = ['1', '2', '3', '4'].indexOf(key) >= 0 ? Number(key) - 1 : ['a', 'b', 'c', 'd'].indexOf(key);
      if (idx >= 0) {
        exam.selectAnswer(idx);
        return true;
      }
      if (!reveals && e.key === 'ArrowRight') {
        exam.nextQuestion();
        return true;
      }
      if (!reveals && e.key === 'ArrowLeft') {
        exam.previousQuestion();
        return true;
      }
      if (reveals && locked && e.key === 'Enter') {
        exam.nextQuestion();
        return true;
      }
    },
    [s],
  );

  if (!q) return null;
  const timerTone = !s.timerEnabled
    ? 'neutral'
    : s.remainingSeconds <= 60
      ? 'again'
      : s.remainingSeconds <= 300
        ? 'hard'
        : 'neutral';
  const timerLabel = s.timerEnabled ? formatSeconds(s.remainingSeconds) : 'Untimed';
  const wasCorrect = selected === q.correctIndex;

  return (
    <div class="screen screen-fill stack-12">
      <div class="row-between">
        <h1 class="title-md navy">
          {s.currentIndex + 1} of {s.questions.length}
        </h1>
        <div class="row-6">
          <span class={`timer timer-${timerTone}`} role="timer" aria-label={`Time remaining: ${timerLabel}`}>
            <Icon name="timer" size={15} />
            <span aria-hidden="true">{timerLabel}</span>
          </span>
          <button type="button" class="btn btn-text" onClick={() => setEndOpen(true)}>
            End
          </button>
        </div>
      </div>

      <ProgressBar value={(s.currentIndex + 1) / Math.max(1, s.questions.length)} label="Test progress" />

      {!reveals && <QuestionNavigator s={s} />}

      <div class="exam-body stack-12" ref={scrollRef}>
        <Card class="pad-20 stack-12">
          {q.signType && (
            <div class="center">
              <RoadSign sign={q.signType} size={108} />
            </div>
          )}
          <h2 class="title-md" id="question-text">
            {q.questionText}
          </h2>
        </Card>

        <div class="stack-12" role="radiogroup" aria-labelledby="question-text">
          {q.options.map((text, i) => (
            <AnswerOption
              key={`${q.id}-${i}`}
              letter={LETTERS[i]!}
              text={text}
              selected={selected === i}
              correct={i === q.correctIndex}
              reveal={locked}
              disabled={locked}
              onClick={() => exam.selectAnswer(i)}
            />
          ))}
        </div>

        {/* Keyed per question so Next never shows the following question's explanation. */}
        {locked && (
          <div key={`${s.currentIndex}-${q.id}`} class={`feedback feedback-${wasCorrect ? 'good' : 'again'}`} role="status">
            <p class="label-lg">
              {wasCorrect ? 'Correct' : 'Incorrect'} · {q.handbookSection}
            </p>
            <p class="body-md">{q.explanation}</p>
          </div>
        )}
      </div>

      {reveals ? (
        locked && (
          <button type="button" class="btn btn-navy btn-xl" onClick={() => exam.nextQuestion()}>
            {isLast ? 'View results' : 'Next question'}
          </button>
        )
      ) : (
        <div class="test-nav">
          <button type="button" class="btn btn-outline" disabled={s.currentIndex === 0} onClick={() => exam.previousQuestion()}>
            <Icon name="chevronLeft" />
            Back
          </button>
          <button type="button" class="btn btn-outline" aria-pressed={ex.isCurrentFlagged(s)} onClick={() => exam.toggleFlag()}>
            <Icon name="flag" filled={ex.isCurrentFlagged(s)} class={ex.isCurrentFlagged(s) ? 'hard' : 'navy'} />
            {ex.isCurrentFlagged(s) ? 'Unflag' : 'Flag'}
          </button>
          {isLast ? (
            <button type="button" class="btn btn-navy grow" onClick={() => setEndOpen(true)}>
              Submit
            </button>
          ) : (
            <button type="button" class="btn btn-navy grow" onClick={() => exam.nextQuestion()}>
              Next
              <Icon name="chevronRight" />
            </button>
          )}
        </div>
      )}

      <EndExamDialog
        open={endOpen}
        s={s}
        onClose={() => setEndOpen(false)}
        onSubmit={() => {
          setEndOpen(false);
          exam.submit();
        }}
        onAbandon={() => {
          setEndOpen(false);
          exam.abandon();
        }}
      />
    </div>
  );
}

function QuestionNavigator({ s }: { s: ExamState }) {
  const { exam } = useServices();
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const el = ref.current?.children[s.currentIndex] as HTMLElement | undefined;
    el?.scrollIntoView?.({ block: 'nearest', inline: 'center', behavior: 'smooth' });
  }, [s.currentIndex]);
  return (
    <div class="qnav" ref={ref} role="group" aria-label="Questions">
      {s.questions.map((q, i) => {
        const answered = s.answers[q.id] != null;
        const flagged = s.flagged.includes(q.id);
        const status = flagged ? 'flagged' : answered ? 'answered' : 'not answered';
        return (
          <button
            key={q.id}
            type="button"
            class={`qnav-item${i === s.currentIndex ? ' current' : ''}${answered ? ' answered' : ''}${flagged ? ' flagged' : ''}`}
            aria-label={`Question ${i + 1}, ${status}`}
            aria-current={i === s.currentIndex ? 'step' : undefined}
            onClick={() => exam.goToQuestion(i)}
          >
            {i + 1}
          </button>
        );
      })}
    </div>
  );
}

function AnswerOption({
  letter,
  text,
  selected,
  correct,
  reveal,
  disabled,
  onClick,
}: {
  letter: string;
  text: string;
  selected: boolean;
  correct: boolean;
  reveal: boolean;
  disabled: boolean;
  onClick: () => void;
}) {
  const tone = reveal && correct ? 'good' : reveal && selected ? 'again' : selected ? 'selected' : 'idle';
  return (
    <button
      type="button"
      role="radio"
      aria-checked={selected}
      aria-disabled={disabled}
      class={`option option-${tone}`}
      onClick={disabled ? undefined : onClick}
    >
      <span class="option-letter">{letter}.</span>
      <span class="body-md grow">{text}</span>
      {reveal && correct && <Icon name="check" class="good" aria-label="Correct answer" aria-hidden="false" role="img" />}
      {reveal && selected && !correct && (
        <Icon name="cross" class="again" aria-label="Your answer, incorrect" aria-hidden="false" role="img" />
      )}
    </button>
  );
}

function EndExamDialog({
  open,
  s,
  onClose,
  onSubmit,
  onAbandon,
}: {
  open: boolean;
  s: ExamState;
  onClose: () => void;
  onSubmit: () => void;
  onAbandon: () => void;
}) {
  const unanswered = ex.unansweredCount(s);
  const answered = ex.answeredCount(s);
  return (
    <Dialog
      open={open}
      onClose={onClose}
      labelledBy="end-exam-title"
      title={ex.revealsFeedback(s) ? 'End drill?' : 'Submit test?'}
      actions={
        <>
          <button type="button" class="btn btn-text danger" onClick={onAbandon}>
            Quit without saving
          </button>
          <button type="button" class="btn btn-text" onClick={onClose}>
            Keep going
          </button>
          <button type="button" class="btn btn-navy" onClick={onSubmit}>
            Submit
          </button>
        </>
      }
    >
      <div class="stack-8 body-md">
        <p>
          You answered {answered} of {plural(s.questions.length, '%d question', '%d questions')}.
        </p>
        {unanswered > 0 && (
          <p>{plural(unanswered, '%d unanswered question will count as wrong.', '%d unanswered questions will count as wrong.')}</p>
        )}
        {s.flagged.length > 0 && (
          <p>{plural(s.flagged.length, '%d question is still flagged for review.', '%d questions are still flagged for review.')}</p>
        )}
      </div>
    </Dialog>
  );
}

function ExamSummary({ s }: { s: ExamState }) {
  const services = useServices();
  const { exam, repo } = services;
  const passPercent = exam.passPercent;
  const passed = ex.passed(s, passPercent);
  const weakest = repo.bank.category(ex.weakestCategory(s));
  const missed = ex.missedQuestions(s);
  const list = s.showMissedOnlyInReview ? missed : s.questions;
  const headingRef = useRef<HTMLHeadingElement>(null);
  useEffect(() => {
    window.scrollTo?.({ top: 0 });
    headingRef.current?.focus();
  }, []);

  return (
    <div class="screen stack-16">
      <div class={`card result result-${passed ? 'good' : 'again'} pad-20 stack-8`}>
        <div class="row-8 wrap">
          <h1 class="title-md result-heading" tabIndex={-1} ref={headingRef}>
            {passed ? 'Passed practice target' : `Below practice target (${passPercent}%)`}
          </h1>
          {s.timeExpired && <span class="status-chip hard">Time expired</span>}
        </div>
        <p class="display-lg navy">
          {ex.correctCount(s)} / {s.questions.length} ({ex.scorePct(s)}%)
        </p>
        <p class="body-sm muted">
          {s.attemptSaved
            ? 'Saved to your history. Unanswered questions count as wrong.'
            : "No questions were answered, so this attempt wasn't saved."}
        </p>
        <div class="row-10 spaced-top">
          {weakest ? (
            <button type="button" class="btn btn-navy grow" onClick={() => exam.startWeakTopicDrill(weakest.id, s.timerEnabled)}>
              Drill {weakest.shortTitle}
            </button>
          ) : (
            <button type="button" class="btn btn-accent grow" onClick={() => exam.retake()}>
              Try again
            </button>
          )}
          <button type="button" class="btn btn-outline grow" onClick={() => exam.returnToLobby()}>
            Done
          </button>
        </div>
        {weakest && (
          <button type="button" class="btn btn-text self-start" onClick={() => openStudy(services, weakest)}>
            Study {weakest.shortTitle} flashcards
          </button>
        )}
      </div>

      <div class="row-between">
        <h2 class="title-md navy">Review answers</h2>
        <button type="button" class="filter-chip" aria-pressed={s.showMissedOnlyInReview} onClick={() => exam.toggleMissedFilter()}>
          {s.showMissedOnlyInReview && <Icon name="check" size={16} />}
          Missed ({missed.length})
        </button>
      </div>

      {list.map((q) => (
        <ReviewItem key={q.id} q={q} chosen={s.answers[q.id]} />
      ))}
    </div>
  );
}

function ReviewItem({ q, chosen }: { q: Question; chosen: number | undefined }) {
  const right = chosen === q.correctIndex;
  return (
    <Card class="pad-16 review-item">
      {q.signType && <RoadSign sign={q.signType} size={56} />}
      <div class="stack-6 grow">
        <p class={`label-mono ${right ? 'good' : 'again'}`}>
          {q.handbookSection} · {right ? 'Correct' : 'Missed'}
        </p>
        <p class="title-sm">{q.questionText}</p>
        {!right && <p class="body-sm again">You picked: {chosen != null ? q.options[chosen] : 'No answer'}</p>}
        <p class="body-sm good bold">Answer: {q.options[q.correctIndex]}</p>
        <p class="body-sm muted">{q.explanation}</p>
      </div>
    </Card>
  );
}
