import { useEffect, useRef, useState } from 'preact/hooks';
import { formatPreview } from '../../domain/fsrs';
import { type Category, RATINGS, type Rating } from '../../domain/models';
import { NEW_CARDS_PER_DAY } from '../../domain/progressRules';
import { currentCard } from '../../state/study';
import { Card, ProgressBar, plural } from '../components';
import { useHotkeys, useServices, useSubscription } from '../hooks';
import { Icon } from '../icons';
import { RoadSign } from '../RoadSign';

const RATING_LABEL: Record<Rating, string> = { again: 'Again', hard: 'Hard', good: 'Good', easy: 'Easy' };

export function StudyScreen() {
  const { study } = useServices();
  useSubscription(study);
  const s = study.state;
  const card = currentCard(s);
  const showCard = !s.isSessionComplete && card != null;

  useHotkeys(
    (e) => {
      if (!showCard) return;
      if (!s.isFlipped && (e.key === ' ' || e.key === 'Enter')) {
        study.flipCard();
        return true;
      }
      const n = Number(e.key);
      if (s.isFlipped && n >= 1 && n <= 4) {
        study.rateCard(RATINGS[n - 1]!);
        return true;
      }
    },
    [s, showCard],
  );

  // Each new card starts scrolled to the top.
  const scrollRef = useRef<HTMLDivElement>(null);
  useEffect(() => {
    scrollRef.current?.scrollTo?.({ top: 0 });
  }, [s.currentIndex, card?.question.id]);

  return (
    <div class="screen screen-fill stack-10">
      <div class="row-between">
        <TopicSelector categories={study.categories} selected={s.selectedCategory} onSelect={(c) => study.selectCategory(c)} />
        {showCard && (
          <span class="label-lg muted" aria-label={`Card ${s.currentIndex + 1} of ${s.queue.length}`}>
            {s.currentIndex + 1} / {s.queue.length}
          </span>
        )}
      </div>

      {!showCard ? (
        <SessionComplete
          reviewed={s.reviewedInSession}
          heldBack={s.newCardsHeldBack}
          category={s.selectedCategory}
          onStudyAhead={() => study.studyAllAhead()}
          onLearnMore={() => study.learnMoreNewCards()}
          onResetFilter={() => study.selectCategory(null)}
        />
      ) : (
        <>
          <ProgressBar value={s.currentIndex / Math.max(1, s.queue.length)} label="Session progress" />
          {s.includeAheadMode && (
            <p class="body-sm muted">Practice mode: early reviews won't push cards further out than you've earned.</p>
          )}
          <div
            ref={scrollRef}
            class="flashcard"
            role="button"
            tabIndex={0}
            aria-label={s.isFlipped ? 'Flashcard, answer shown' : 'Flashcard. Activate to show the answer'}
            onClick={() => study.flipCard()}
            onKeyDown={(e) => {
              if (e.key === 'Enter' || e.key === ' ') {
                e.preventDefault();
                study.flipCard();
              }
            }}
          >
            <span class="label-md accent">{card.question.handbookSection}</span>
            {card.question.signType && (
              <div class="center">
                <RoadSign sign={card.question.signType} size={120} />
              </div>
            )}
            <p class="headline-sm">{card.question.flashcardPrompt}</p>
            {/* Keyed per card and never animated out, so the next card's answer can't flash. */}
            {s.isFlipped && (
              <div key={`${s.currentIndex}-${card.question.id}`} class="answer stack-14" aria-live="polite">
                <hr />
                <p class="answer-box title-md">{card.question.flashcardAnswer}</p>
                <p class="body-md muted">{card.question.explanation}</p>
              </div>
            )}
          </div>

          {!s.isFlipped ? (
            <button type="button" class="btn btn-navy btn-xl" onClick={() => study.flipCard()}>
              Show answer
              <kbd class="kbd-hint">Space</kbd>
            </button>
          ) : (
            <div class="rating-row" role="group" aria-label="How well did you know it?">
              {RATINGS.map((r, i) => {
                const interval = s.intervalPreviews[r];
                return (
                  <button
                    key={r}
                    type="button"
                    class={`rating rating-${r}`}
                    onClick={() => study.rateCard(r)}
                    aria-keyshortcuts={String(i + 1)}
                  >
                    <span class="label-lg bold">{RATING_LABEL[r]}</span>
                    <span class="label-mono">{interval ? formatPreview(interval) : ''}</span>
                  </button>
                );
              })}
            </div>
          )}
        </>
      )}
    </div>
  );
}

function TopicSelector({
  categories,
  selected,
  onSelect,
}: {
  categories: Category[];
  selected: Category | null;
  onSelect: (c: Category | null) => void;
}) {
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!open) return;
    const onDown = (e: Event) => {
      if (!ref.current?.contains(e.target as Node)) setOpen(false);
    };
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && setOpen(false);
    document.addEventListener('pointerdown', onDown);
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('pointerdown', onDown);
      document.removeEventListener('keydown', onKey);
    };
  }, [open]);

  const choose = (c: Category | null) => {
    setOpen(false);
    onSelect(c);
  };

  return (
    <div class="menu-anchor" ref={ref}>
      <button
        type="button"
        class="chip-btn"
        aria-haspopup="listbox"
        aria-expanded={open}
        aria-label={`Topic: ${selected?.title ?? 'All topics'}. Choose topic`}
        onClick={() => setOpen(!open)}
      >
        {selected?.shortTitle ?? 'All topics'}
        <Icon name="chevronDown" size={18} />
      </button>
      {open && (
        <ul class="menu" role="listbox" aria-label="Topics">
          {[null, ...categories].map((c) => (
            <li key={c?.id ?? 'all'}>
              <button
                type="button"
                role="option"
                aria-selected={(selected?.id ?? null) === (c?.id ?? null)}
                class="menu-item"
                onClick={() => choose(c)}
              >
                {c?.title ?? 'All topics'}
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

function SessionComplete({
  reviewed,
  heldBack,
  category,
  onStudyAhead,
  onLearnMore,
  onResetFilter,
}: {
  reviewed: number;
  heldBack: number;
  category: Category | null;
  onStudyAhead: () => void;
  onLearnMore: () => void;
  onResetFilter: () => void;
}) {
  const batch = Math.min(heldBack, NEW_CARDS_PER_DAY);
  return (
    <div class="center-fill">
      <Card class="pad-28 stack-12 center-text session-complete">
        <span class="good">
          <Icon name="check" size={52} />
        </span>
        <h1 class="headline-md navy">{reviewed > 0 ? 'Session complete' : 'All caught up'}</h1>
        <p class="body-md muted">
          {reviewed > 0
            ? plural(reviewed, 'You reviewed %d card this session.', 'You reviewed %d cards this session.')
            : `Nothing due in ${category?.title ?? 'your deck'} right now.`}
        </p>
        {heldBack > 0 && (
          <p class="body-sm muted">
            You've started today's {NEW_CARDS_PER_DAY} new cards.{' '}
            {heldBack === 1
              ? '1 more card unlocks tomorrow, or study ahead now.'
              : `${heldBack} more cards unlock over the coming days, or study ahead now.`}
          </p>
        )}
        <div class="stack-10 spaced-top">
          {heldBack > 0 && (
            <button type="button" class="btn btn-accent" onClick={onLearnMore}>
              {plural(batch, 'Study ahead: learn %d more new card', 'Study ahead: learn %d more new cards')}
            </button>
          )}
          {/* "Learn more" is the main action when new cards are waiting; cramming every card is secondary then. */}
          <button type="button" class={heldBack > 0 ? 'btn btn-outline' : 'btn btn-accent'} onClick={onStudyAhead}>
            <Icon name="refresh" size={18} />
            Practice all cards
          </button>
          {category && (
            <button type="button" class="btn btn-outline" onClick={onResetFilter}>
              Back to all topics
            </button>
          )}
        </div>
      </Card>
    </div>
  );
}
