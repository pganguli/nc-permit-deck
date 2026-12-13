import { describe, expect, it } from 'vitest';
import { SIGN_INFO, SIGN_TYPES } from '../src/domain/signs';
import { byId, NC, NC_QUESTIONS } from './helpers';

const correct = (id: string) => {
  const q = byId(id);
  return q.options[q.correctIndex]!;
};

describe('NC bank authoring rules', () => {
  it('covers all categories with page citations and well-formed questions', () => {
    const all = NC_QUESTIONS;
    expect(new Set(all.map((q) => q.id)).size).toBe(all.length);
    expect(all.length).toBeGreaterThanOrEqual(80);

    const pageRegex = /\(pp?\.\s*\d+(?:[–-]\d+)?(?:,\s*\d+(?:[–-]\d+)?)*\)/;
    for (const cat of NC.categories) {
      expect(all.filter((q) => q.category === cat.id).length, `Category ${cat.id}`).toBeGreaterThanOrEqual(10);
    }
    for (const q of all) {
      expect(q.correctIndex).toBeGreaterThanOrEqual(0);
      expect(q.correctIndex).toBeLessThanOrEqual(3);
      expect(new Set(q.options).size, `${q.id} options`).toBe(4);
      expect(q.explanation.trim()).not.toBe('');
      expect(q.flashcardPrompt.trim()).not.toBe('');
      expect(q.flashcardAnswer.trim()).not.toBe('');
      expect(pageRegex.test(q.handbookSection), `${q.id} '${q.handbookSection}' must cite page numbers`).toBe(true);
      expect(q.explanation, `${q.id} should not hard-code the handbook edition`).not.toContain('Dec 2026');
    }

    expect(NC.signTexts.length, 'Every drawable sign has an NC meaning').toBe(SIGN_TYPES.length);
    for (const [sign, text] of NC.signTexts) {
      expect(text.meaning.includes('Ch.') && text.meaning.includes('p'), `${sign} cites chapter & page`).toBe(true);
    }
  });

  it("doesn't let answer length give the answer away", () => {
    const longest = NC_QUESTIONS.filter((q) => {
      const len = q.options[q.correctIndex]!.length;
      return q.options.every((o, i) => i === q.correctIndex || o.length < len);
    }).length;
    // Random chance is 25%; allow a little slack.
    expect(longest * 100).toBeLessThanOrEqual(NC_QUESTIONS.length * 30);
  });

  it("sign questions don't describe the sign in the question text", () => {
    const giveaways = ['octagon', 'triangle', 'pentagon', 'pennant', '8-sided', 'five-sided', 'red circle'];
    for (const q of NC_QUESTIONS.filter((x) => x.signType != null)) {
      for (const word of giveaways) {
        expect(q.questionText.toLowerCase(), `${q.id} gives away '${word}'`).not.toContain(word);
      }
    }
  });

  it('keeps the facts verified against the Dec 2026 handbook', () => {
    expect(byId('us-nc/lic_04').flashcardAnswer).toContain('9 months');
    expect(byId('us-nc/lic_04').flashcardAnswer).toContain('60 hours');

    expect(byId('us-nc/lic_08').handbookSection).toContain('15');
    expect(correct('us-nc/lic_08')).toContain('10 consecutive days');
    expect(byId('us-nc/lic_08').explanation).not.toContain('drops out');

    expect(correct('us-nc/dwi_01')).toContain('0.08');
    expect(correct('us-nc/dwi_03')).toContain('0.04');
    expect(correct('us-nc/dwi_07')).toContain('Time');
    expect(byId('us-nc/dwi_07').explanation).not.toContain('one standard drink per hour');

    expect(correct('us-nc/pts_02').toLowerCase()).toContain('school bus');
    expect(byId('us-nc/pts_05').explanation).not.toContain('schedule a conference');
    expect(byId('us-nc/pts_05').explanation).toContain('assigned to a driver improvement clinic');
    expect(byId('us-nc/pts_05').flashcardAnswer).toContain('$83.50');
    expect(byId('us-nc/pts_07').explanation).not.toContain('80 mph');

    expect(byId('us-nc/rul_01').handbookSection).toContain('63');
    expect(byId('us-nc/rul_01').explanation).toContain('63');
    expect(byId('us-nc/rul_04').questionText).not.toContain('4-way stop');
    expect(correct('us-nc/rul_04').toLowerCase()).toContain('right');
    expect(byId('us-nc/rul_07').handbookSection).toContain('p. 56');
    expect(correct('us-nc/rul_07')).toContain('15 feet');
    expect(correct('us-nc/rul_09')).toContain('500 feet');

    expect(byId('us-nc/sgn_03').questionText).not.toContain('fluorescent yellow-green');
    expect(byId('us-nc/sgn_03').signType).toBe('SCHOOL_PENTAGON');
    expect(byId('us-nc/sgn_08').handbookSection).not.toContain('88');
    expect(byId('us-nc/sgn_08').explanation).not.toContain('88');
    expect(byId('us-nc/sgn_09').signType).toBe('RAILROAD_CROSSBUCK');

    expect(/2-lane|two-lane/.test(byId('us-nc/shr_01').explanation)).toBe(true);
    expect(correct('us-nc/shr_02')).toContain('Only traffic following');
    expect(correct('us-nc/shr_05')).toContain('Change lanes');
    expect(byId('us-nc/shr_05').explanation).not.toContain('4 feet');

    expect(byId('us-nc/emg_02').flashcardAnswer).toContain('30 mph');
    expect(byId('us-nc/emg_02').flashcardAnswer).toContain('1/8 inch');
    expect(correct('us-nc/emg_05')).toContain('low gear');
    expect(byId('us-nc/emg_05').explanation).toContain('low-range');
    expect(byId('us-nc/emg_05').explanation.toLowerCase()).not.toContain('pump');
    expect(byId('us-nc/emg_04').flashcardAnswer).not.toContain('ditches/trees');
    expect(correct('us-nc/emg_06')).toContain('away from the tracks');
    expect(byId('us-nc/emg_06').flashcardAnswer).toContain('ENS');
    expect(byId('us-nc/emg_06').flashcardAnswer).not.toContain('(if a train approaches');

    expect(NC.signs.GUIDE_GREEN!.meaning).toContain('p. 85');
    expect(NC.signs.GUIDE_GREEN!.meaning).not.toContain('84');
    expect(SIGN_INFO.WARNING_CURVE.label).toContain('Curve Right');

    expect(correct('us-nc/emg_07')).toContain('200 feet');
    expect(byId('us-nc/emg_07').explanation).not.toContain('20-181');
    expect(byId('us-nc/emg_07').questionText).toContain('see a person');
    expect(correct('us-nc/veh_01')).toContain('1/16');
    expect(byId('us-nc/veh_01').explanation).not.toContain('Lincoln');
    expect(correct('us-nc/veh_03')).toContain('Under age 8 and under 80 pounds');

    // The handbook's insurance limits are out of date (raised for policies after July 1, 2025).
    expect(NC_QUESTIONS.some((q) => q.explanation.includes('$30,000') || q.flashcardAnswer.includes('$30,000'))).toBe(
      false,
    );

    expect(byId('us-nc/lic_10').flashcardAnswer).toContain('emergency');
    expect(correct('us-nc/lic_10')).toContain('emergency');
    expect(NC.category('alcohol_dwi')!.summary.toLowerCase()).not.toContain('zero tolerance');

    expect(byId('us-nc/sgn_02').flashcardAnswer).toContain('traffic on the intersecting street');
    expect(NC.signs.YIELD_TRIANGLE!.meaning).toContain('traffic on the intersecting street');

    expect(correct('us-nc/shr_02')).not.toContain('proceed with caution');
    expect(byId('us-nc/shr_03').explanation.toLowerCase()).not.toContain('unable to move over');
    expect(byId('us-nc/shr_04').explanation).toContain('special consideration');
    expect(byId('us-nc/shr_10').explanation.toLowerCase()).not.toContain('on the left');
  });
});
