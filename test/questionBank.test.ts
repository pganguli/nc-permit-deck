import { readdirSync, readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { type BankFile, parseBank, validateBank } from '../src/domain/bank';
import { SIGN_TYPES } from '../src/domain/signs';
import { NC, NC_FILE } from './helpers';

const BANK_DIR = new URL('../src/banks/', import.meta.url);

describe('question banks', () => {
  it('every bundled bank parses, validates, and matches its file name', () => {
    const files = readdirSync(BANK_DIR).filter((f) => f.endsWith('.json'));
    expect(files.length).toBeGreaterThan(0);
    for (const file of files) {
      const bank = parseBank(readFileSync(new URL(file, BANK_DIR), 'utf8')); // throws listing every problem
      expect(bank.id, `${file} declares a different id`).toBe(file.replace(/\.json$/, ''));
    }
  });

  it('namespaces stored ids by bank', () => {
    expect(NC.questions.every((q) => q.id.startsWith('us-nc/') && q.bankId === 'us-nc')).toBe(true);
    expect(NC.storedId('lic_01')).toBe('us-nc/lic_01');
  });

  it('reports each problem', () => {
    const q = NC_FILE.questions[0]!;
    const broken: BankFile = {
      ...NC_FILE,
      id: 'Bad Id',
      signs: { ...NC_FILE.signs, NOT_A_SIGN: Object.values(NC_FILE.signs!)[0]! },
      questions: [
        q,
        q, // duplicate id
        { ...q, id: 'x1', category: 'nope' },
        { ...q, id: 'x2', answer: 4 },
        { ...q, id: 'x3', options: q.options.slice(0, 3) },
        { ...q, id: 'x4', options: ['same', 'same', 'same', 'same'] },
        { ...q, id: 'x5', explanation: ' ' },
        { ...q, id: 'x 6' },
      ],
    };
    const problems = validateBank(broken);
    for (const expected of [
      'Bank id "Bad Id"',
      `Duplicate question id "${q.id}"`,
      '"x1": unknown category',
      '"x2": answer index 4',
      '"x3": needs exactly 4 options',
      '"x4": options must be distinct',
      '"x5": has an empty field',
      '"x 6": id must be',
      'Unknown sign "NOT_A_SIGN"',
      'has no questions', // most categories lost their questions
    ]) {
      expect(
        problems.some((p) => p.includes(expected)),
        `Missing "${expected}" in:\n${problems.join('\n')}`,
      ).toBe(true);
    }
  });

  it('rejects invalid banks and tolerates unknown keys', () => {
    const text = readFileSync(new URL('us-nc.json', BANK_DIR), 'utf8');
    // Forward compatibility: extra keys (like "$schema") are ignored.
    expect(() => parseBank(text.replace('{', '{"futureField": 1,'))).not.toThrow();
    expect(() => parseBank(text.replace('"formatVersion": 1', '"formatVersion": 99'))).toThrow(/formatVersion 99/);
  });

  it('JSON Schema lists exactly the signs the app can draw', () => {
    const schema = JSON.parse(readFileSync(new URL('../docs/question-bank.schema.json', import.meta.url), 'utf8'));
    expect(schema.$defs.signType.enum).toEqual(SIGN_TYPES);
  });

  it('signs test rules require a real category', () => {
    const bank: BankFile = {
      ...NC_FILE,
      exam: { ...NC_FILE.exam, signsTest: { ...NC_FILE.exam.signsTest!, category: 'missing' } },
    };
    expect(validateBank(bank).some((p) => p.includes('signsTest.category'))).toBe(true);
  });
});
