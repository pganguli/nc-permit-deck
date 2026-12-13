import { mkdirSync, writeFileSync } from 'node:fs';
import { unzipSync } from 'fflate';
import initSqlJs from 'sql.js';
import { describe, expect, it } from 'vitest';
import { buildAnkiPackage, deckName, rootDeckId } from '../src/data/ankiPackage';
import { NC, NC_QUESTIONS } from './helpers';

describe('Anki export', () => {
  it('writes a valid schema 11 collection with one note per flashcard', async () => {
    const SQL = await initSqlJs();
    const apkg = await buildAnkiPackage(SQL, NC, NC_QUESTIONS, 1_765_000_000_000);

    // Keep a copy for manual verification in real Anki.
    mkdirSync('test-artifacts', { recursive: true });
    writeFileSync('test-artifacts/NC Permit Deck.apkg', apkg);

    const zip = unzipSync(apkg);
    expect(new Set(Object.keys(zip))).toEqual(new Set(['collection.anki2', 'media']));
    expect(new TextDecoder().decode(zip.media)).toBe('{}');

    const db = new SQL.Database(zip['collection.anki2']);
    try {
      const [col] = db.exec('SELECT ver, decks, models FROM col');
      const [ver, decks, models] = col!.values[0]!;
      expect(ver).toBe(11);
      const deckNames = new Set(Object.values(JSON.parse(decks as string)).map((d) => (d as { name: string }).name));
      for (const cat of NC.categories) expect(deckNames.has(deckName(NC, cat))).toBe(true);
      expect(Object.keys(JSON.parse(models as string))).toHaveLength(1);

      const one = (sql: string, params: (string | number)[] = []) => {
        const stmt = db.prepare(sql);
        stmt.bind(params);
        stmt.step();
        const row = stmt.get();
        stmt.free();
        return row;
      };
      expect(one('SELECT COUNT(*), COUNT(DISTINCT guid) FROM notes')).toEqual([NC_QUESTIONS.length, NC_QUESTIONS.length]);
      expect(one('SELECT COUNT(*) FROM cards WHERE type = 0 AND queue = 0')).toEqual([NC_QUESTIONS.length]);
      expect(one("SELECT COUNT(*) FROM notes WHERE typeof(id) != 'integer' OR typeof(csum) != 'integer'")).toEqual([0]);

      const first = NC_QUESTIONS[0]!;
      const [flds, tags] = one('SELECT flds, tags FROM notes WHERE guid = ?', [`ncpermitdeck-${first.id}`]) as string[];
      const fields = flds!.split('\u001f');
      expect(fields).toHaveLength(2);
      expect(fields[1]).toContain(first.flashcardAnswer.slice(0, 10));
      expect(tags).toContain(` ${first.category} `);
      expect(tags, "Tags carry the bank's own id").toContain(` ${first.id.split('/')[1]} `);

      // Each card lives in its topic's subdeck; ids match the Android exporter's.
      expect(one('SELECT COUNT(DISTINCT did) FROM cards')).toEqual([NC.categories.length]);
      expect(one('SELECT MIN(did) FROM cards')).toEqual([rootDeckId(NC) + 1]);
    } finally {
      db.close();
    }
  });
});
