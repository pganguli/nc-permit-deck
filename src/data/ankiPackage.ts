import { zipSync } from 'fflate';
import type { SqlJsStatic } from 'sql.js';
import { ID_SEPARATOR, type QuestionBank } from '../domain/bank';
import type { Category, Question } from '../domain/models';

/**
 * Writes the flashcards as an Anki package (.apkg): a zip containing a legacy (schema 11) Anki
 * collection — the format Anki and AnkiDroid import — and an empty media manifest.
 *
 * Cards are exported as new (unscheduled) Basic notes in one subdeck per handbook topic. Note GUIDs
 * are derived from question ids, so re-importing an updated export updates notes in place instead
 * of creating duplicates. Ids match the Android app's exporter, so decks from either version merge.
 */
export async function buildAnkiPackage(
  SQL: SqlJsStatic,
  bank: QuestionBank,
  questions: readonly Question[],
  nowMillis: number,
): Promise<Uint8Array> {
  const db = new SQL.Database();
  try {
    db.run('BEGIN');
    for (const sql of SCHEMA) db.run(sql);
    writeCollection(db, bank, nowMillis);
    await writeNotes(db, bank, questions, nowMillis);
    db.run('COMMIT');
    const collection = db.export();
    return zipSync({
      'collection.anki2': collection,
      media: new TextEncoder().encode('{}'),
    });
  } finally {
    db.close();
  }
}

type Db = InstanceType<SqlJsStatic['Database']>;

const FIELD_SEPARATOR = '\u001f';
// Fixed ids keep the deck and note type stable across exports, so re-imports merge cleanly.
const MODEL_ID = 1_733_900_000_001;
const ROOT_DECK_ID_BASE = 1_733_900_000_100;
const ID_BASE = 1_733_900_100_000;
/** Deck ids reserved per bank: the root deck plus one per category. */
const DECK_ID_BLOCK = 1_000;

export const rootDeckName = (bank: QuestionBank) => `${bank.name} Permit Deck`;

export const deckName = (bank: QuestionBank, category: Category) => `${rootDeckName(bank)}::${category.title}`;

/** Java's String.hashCode, so deck ids match the ones the Android app exported. */
function javaHashCode(s: string): number {
  let h = 0;
  for (let i = 0; i < s.length; i++) h = (Math.imul(31, h) + s.charCodeAt(i)) | 0;
  return h;
}

const floorMod = (a: number, n: number) => ((a % n) + n) % n;

export const rootDeckId = (bank: QuestionBank) =>
  ROOT_DECK_ID_BASE + floorMod(javaHashCode(bank.id), 1_000_000) * DECK_ID_BLOCK;

export const deckId = (bank: QuestionBank, category: Category) =>
  rootDeckId(bank) + 1 + bank.categories.indexOf(category);

function writeCollection(db: Db, bank: QuestionBank, now: number) {
  const nowSec = Math.floor(now / 1000);
  const rootId = rootDeckId(bank);
  const decks: Record<string, unknown> = {
    '1': deckJson(1, 'Default', nowSec, ''),
    [rootId]: deckJson(rootId, rootDeckName(bank), nowSec, rootDeckDescription(bank)),
  };
  for (const cat of bank.categories) {
    const id = deckId(bank, cat);
    decks[id] = deckJson(id, deckName(bank, cat), nowSec, '');
  }
  const conf = {
    activeDecks: [1],
    curDeck: 1,
    newSpread: 0,
    collapseTime: 1200,
    timeLim: 0,
    estTimes: true,
    dueCounts: true,
    curModel: String(MODEL_ID),
    nextPos: 1,
    sortType: 'noteFld',
    sortBackwards: false,
    addToCur: true,
  };
  db.run(
    `INSERT INTO col (id, crt, mod, scm, ver, dty, usn, ls, conf, models, decks, dconf, tags)
     VALUES (1, ?, ?, ?, 11, 0, 0, 0, ?, ?, ?, ?, '{}')`,
    [
      nowSec - (nowSec % 86_400),
      now,
      now,
      JSON.stringify(conf),
      JSON.stringify({ [MODEL_ID]: modelJson(bank, nowSec) }),
      JSON.stringify(decks),
      JSON.stringify({ '1': deckConfigJson() }),
    ],
  );
}

async function writeNotes(db: Db, bank: QuestionBank, questions: readonly Question[], now: number) {
  const nowSec = Math.floor(now / 1000);
  const noteStmt = db.prepare(
    `INSERT INTO notes (id, guid, mid, mod, usn, tags, flds, sfld, csum, flags, data)
     VALUES (?, ?, ?, ?, -1, ?, ?, ?, ?, 0, '')`,
  );
  const cardStmt = db.prepare(
    `INSERT INTO cards (id, nid, did, ord, mod, usn, type, queue, due, ivl, factor, reps, lapses,
       left, odue, odid, flags, data)
     VALUES (?, ?, ?, 0, ?, -1, 0, 0, ?, 0, 0, 0, 0, 0, 0, 0, 0, '')`,
  );
  try {
    for (const [index, q] of questions.entries()) {
      const id = ID_BASE + index;
      const front = escapeHtml(q.flashcardPrompt);
      const sortField = stripHtml(front);
      const localId = q.id.slice(q.id.indexOf(ID_SEPARATOR) + 1);
      const category = bank.category(q.category);
      noteStmt.run([
        id,
        // Question ids already include the bank id, so GUIDs are unique across banks.
        `ncpermitdeck-${q.id}`,
        MODEL_ID,
        nowSec,
        ` ${bank.id} ${q.category} ${localId} `,
        front + FIELD_SEPARATOR + buildBack(bank, q),
        sortField,
        await checksum(sortField),
      ]);
      cardStmt.run([id, id, category ? deckId(bank, category) : rootDeckId(bank), nowSec, index + 1]);
    }
  } finally {
    noteStmt.free();
    cardStmt.free();
  }
}

function buildBack(bank: QuestionBank, q: Question): string {
  return (
    `<div class=answer>${escapeHtml(q.flashcardAnswer)}</div>` +
    `<div class=explanation>${escapeHtml(q.explanation)}</div>` +
    `<div class=source>${escapeHtml(bank.source.title)} · ${escapeHtml(q.handbookSection)}</div>`
  );
}

function rootDeckDescription(bank: QuestionBank): string {
  const edition = bank.source.edition ? ` (${bank.source.edition})` : '';
  return escapeHtml(`Flashcards from the Permit Deck app, grounded in the ${bank.source.title}${edition}.`);
}

function deckJson(id: number, name: string, modSec: number, desc: string) {
  return {
    id,
    name,
    mod: modSec,
    usn: -1,
    lrnToday: [0, 0],
    revToday: [0, 0],
    newToday: [0, 0],
    timeToday: [0, 0],
    collapsed: false,
    browserCollapsed: false,
    desc,
    dyn: 0,
    conf: 1,
    extendNew: 0,
    extendRev: 0,
  };
}

function modelJson(bank: QuestionBank, modSec: number) {
  const field = (name: string, ord: number) => ({
    name,
    ord,
    sticky: false,
    rtl: false,
    font: 'Arial',
    size: 20,
    media: [],
  });
  return {
    id: MODEL_ID,
    name: 'Permit Deck (Basic)',
    type: 0,
    mod: modSec,
    usn: -1,
    sortf: 0,
    did: rootDeckId(bank),
    tmpls: [
      {
        name: 'Card 1',
        ord: 0,
        qfmt: '{{Front}}',
        afmt: '{{FrontSide}}<hr id=answer>{{Back}}',
        did: null,
        bqfmt: '',
        bafmt: '',
      },
    ],
    flds: [field('Front', 0), field('Back', 1)],
    css: CARD_CSS,
    latexPre: LATEX_PRE,
    latexPost: '\\end{document}',
    latexsvg: false,
    tags: [],
    vers: [],
    req: [[0, 'any', [0]]],
  };
}

function deckConfigJson() {
  return {
    id: 1,
    name: 'Default',
    mod: 0,
    usn: 0,
    maxTaken: 60,
    autoplay: true,
    timer: 0,
    replayq: true,
    dyn: false,
    new: { delays: [1, 10], ints: [1, 4, 0], initialFactor: 2500, order: 1, perDay: 20, bury: false },
    rev: { perDay: 200, ease4: 1.3, ivlFct: 1, maxIvl: 36_500, bury: false, hardFactor: 1.2 },
    lapse: { delays: [10], mult: 0, minInt: 1, leechFails: 8, leechAction: 1 },
  };
}

const escapeHtml = (s: string) => s.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;');

const stripHtml = (s: string) =>
  s.replace(/<[^>]*>/g, '').replaceAll('&lt;', '<').replaceAll('&gt;', '>').replaceAll('&amp;', '&');

/** Anki's duplicate-check checksum: first 8 hex digits of SHA-1 of the stripped sort field. */
async function checksum(s: string): Promise<number> {
  const digest = new Uint8Array(await crypto.subtle.digest('SHA-1', new TextEncoder().encode(s)));
  return ((digest[0]! << 24) >>> 0) + (digest[1]! << 16) + (digest[2]! << 8) + digest[3]!;
}

const CARD_CSS =
  '.card { font-family: sans-serif; font-size: 20px; text-align: left; color: #0f172a; ' +
  'background: #ffffff; line-height: 1.4; }\n' +
  '.nightMode .card, .night_mode .card { color: #f1f5f9; background: #132238; }\n' +
  '.answer { font-weight: 600; margin-bottom: 12px; }\n' +
  '.explanation { font-size: 16px; opacity: 0.85; }\n' +
  '.source { font-size: 13px; opacity: 0.7; margin-top: 12px; }';

const LATEX_PRE =
  '\\documentclass[12pt]{article}\n\\special{papersize=3in,5in}\n\\usepackage[utf8]{inputenc}\n' +
  '\\usepackage{amssymb,amsmath}\n\\pagestyle{empty}\n\\setlength{\\parindent}{0in}\n' +
  '\\begin{document}\n';

const SCHEMA = [
  `CREATE TABLE col (id integer primary key, crt integer not null, mod integer not null,
    scm integer not null, ver integer not null, dty integer not null, usn integer not null,
    ls integer not null, conf text not null, models text not null, decks text not null,
    dconf text not null, tags text not null)`,
  `CREATE TABLE notes (id integer primary key, guid text not null, mid integer not null,
    mod integer not null, usn integer not null, tags text not null, flds text not null,
    sfld integer not null, csum integer not null, flags integer not null, data text not null)`,
  `CREATE TABLE cards (id integer primary key, nid integer not null, did integer not null,
    ord integer not null, mod integer not null, usn integer not null, type integer not null,
    queue integer not null, due integer not null, ivl integer not null, factor integer not null,
    reps integer not null, lapses integer not null, left integer not null, odue integer not null,
    odid integer not null, flags integer not null, data text not null)`,
  `CREATE TABLE revlog (id integer primary key, cid integer not null, usn integer not null,
    ease integer not null, ivl integer not null, lastIvl integer not null,
    factor integer not null, time integer not null, type integer not null)`,
  'CREATE TABLE graves (usn integer not null, oid integer not null, type integer not null)',
  'CREATE INDEX ix_notes_usn on notes (usn)',
  'CREATE INDEX ix_cards_usn on cards (usn)',
  'CREATE INDEX ix_revlog_usn on revlog (usn)',
  'CREATE INDEX ix_cards_nid on cards (nid)',
  'CREATE INDEX ix_cards_sched on cards (did, queue, due)',
  'CREATE INDEX ix_revlog_cid on revlog (cid)',
  'CREATE INDEX ix_notes_csum on notes (csum)',
];
