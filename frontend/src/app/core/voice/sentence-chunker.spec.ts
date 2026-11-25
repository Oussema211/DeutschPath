import { SentenceChunker } from './sentence-chunker';

describe('SentenceChunker', () => {
  it('emits complete sentences as the stream arrives and flushes the rest', () => {
    const c = new SentenceChunker(10);
    expect(c.push('في الصباح نقولو ⟦Guten')).toEqual([]);
    expect(c.push(' Morgen.⟧ وفي العشية؟ ')).toEqual(['في الصباح نقولو ⟦Guten Morgen.⟧ وفي العشية؟']);
    expect(c.push('جرّب إنت')).toEqual([]);
    expect(c.flush()).toEqual(['جرّب إنت']);
  });

  it('never cuts inside a German span', () => {
    const c = new SentenceChunker(5);
    const out = c.push('Say ⟦Ich bin müde. Und du?⟧ now. ');
    expect(out).toEqual(['Say ⟦Ich bin müde. Und du?⟧ now.']);
  });

  it('merges very short sentences', () => {
    const c = new SentenceChunker(20);
    expect(c.push('Mrigel! Bravo! ')).toEqual([]);
    expect(c.push('Hedhi jomla twila chwaya. ')).toEqual(['Mrigel! Bravo! Hedhi jomla twila chwaya.']);
  });
});
