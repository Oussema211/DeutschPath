import { type GameWord, meaning, sameWord, shuffle, withArticle } from './game-kit';

const word = (over: Partial<GameWord> = {}): GameWord => ({
  id: '1',
  german: 'Schule',
  article: 'die',
  plural: 'Schulen',
  partOfSpeech: 'NOUN',
  translationFr: 'école',
  translationAr: 'مكتب',
  translationEn: null,
  exampleDe: null,
  cefrLevel: 'A1',
  mine: false,
  ...over,
});

describe('game kit', () => {
  it('accepts typed answers regardless of case, spaces or a leading article', () => {
    const w = word();
    expect(sameWord('Schule', w)).toBe(true);
    expect(sameWord('  schule ', w)).toBe(true);
    expect(sameWord('die Schule', w)).toBe(true);
    expect(sameWord('Der  Schule', w)).toBe(true);
    expect(sameWord('Schul', w)).toBe(false);
    expect(sameWord('Schüle', w)).toBe(false);
  });

  it('shows the meaning in the interface language, falling back to French', () => {
    const w = word();
    expect(meaning(w, 'fr')).toBe('école');
    expect(meaning(w, 'ar')).toBe('مكتب');
    expect(meaning(w, 'en')).toBe('école'); // no English translation
  });

  it('prefixes nouns with their article only', () => {
    expect(withArticle(word())).toBe('die Schule');
    expect(withArticle(word({ german: 'schnell', article: null }))).toBe('schnell');
  });

  it('shuffles without losing or duplicating items, and leaves the input untouched', () => {
    const input = [1, 2, 3, 4, 5, 6];
    const out = shuffle(input);
    expect([...out].sort()).toEqual(input);
    expect(input).toEqual([1, 2, 3, 4, 5, 6]);
  });
});
