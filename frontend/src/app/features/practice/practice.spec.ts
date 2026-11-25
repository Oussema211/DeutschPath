import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { I18nService } from '../../core/i18n/i18n.service';
import { encodeWav } from '../../core/voice/wav-recorder';
import { aiErrorMessage, topicLabel } from './ai-errors';
import { DrillPage } from './drill';
import { PlacementPage } from './placement';
import { PracticeHub } from './practice-hub';
import { WritingPage } from './writing';

const status = (available: boolean) => ({
  available,
  remaining: [
    { feature: 'WRITING', limit: 10, used: 2, remaining: 8 },
    { feature: 'SPEAKING', limit: 8, used: 0, remaining: 8 },
    { feature: 'GRADING', limit: 60, used: 0, remaining: 60 },
    { feature: 'PRACTICE', limit: 8, used: 1, remaining: 7 },
    { feature: 'PLACEMENT', limit: 2, used: 0, remaining: 2 },
  ],
  speakingSecondsLeft: 360,
  maxRecordingSeconds: 60,
  maxWritingChars: 2500,
});

function configure() {
  localStorage.clear();
  TestBed.configureTestingModule({
    providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
  });
  TestBed.inject(I18nService).setLocale('fr');
  return TestBed.inject(HttpTestingController);
}

function click(el: HTMLElement, text: string) {
  const btn = [...el.querySelectorAll<HTMLButtonElement>('button')].find((b) => b.textContent?.trim() === text);
  if (!btn) throw new Error('No button with text ' + text);
  btn.click();
}

describe('AI helpers', () => {
  it('maps API error codes to friendly messages and humanises unknown topics', () => {
    configure();
    const i18n = TestBed.inject(I18nService);
    const quota = new HttpErrorResponse({ status: 429, error: { code: 'AI_QUOTA_EXCEEDED' } });
    expect(aiErrorMessage(quota, i18n)).toContain('Limite du jour');
    const down = new HttpErrorResponse({ status: 503, error: { code: 'AI_UNAVAILABLE' } });
    expect(aiErrorMessage(down, i18n)).toContain('pas disponible');
    expect(topicLabel('case_dative', i18n)).toBe('Datif');
    expect(topicLabel('brand_new_topic', i18n)).toBe('brand new topic');
  });

  it('encodes 16-bit PCM mono WAV with a correct header', async () => {
    const wav = encodeWav(new Float32Array([0, 1, -1, 2]), 16000);
    const b = new DataView(await wav.arrayBuffer());
    const tag = (o: number) => String.fromCharCode(b.getUint8(o), b.getUint8(o + 1), b.getUint8(o + 2), b.getUint8(o + 3));
    expect(tag(0)).toBe('RIFF');
    expect(tag(8)).toBe('WAVE');
    expect(b.getUint16(20, true)).toBe(1); // PCM
    expect(b.getUint16(22, true)).toBe(1); // mono
    expect(b.getUint32(24, true)).toBe(16000);
    expect(b.getUint32(40, true)).toBe(8); // 4 samples * 2 bytes
    expect(b.getInt16(46, true)).toBe(0x7fff);
    expect(b.getInt16(48, true)).toBe(-0x8000);
    expect(b.getInt16(50, true)).toBe(0x7fff); // clamped
  });
});

describe('PracticeHub', () => {
  it('shows remaining requests, and says honestly when AI is not enabled', () => {
    const http = configure();
    const f = TestBed.createComponent(PracticeHub);
    f.detectChanges();
    http.expectOne('/api/ai/status').flush(status(false));
    http.expectOne('/api/placement').flush({ current: null, latest: null });
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;
    expect(el.textContent).toContain('pas encore activées');
    expect(el.textContent).toContain('Coach d’écriture');
    expect(el.textContent).toContain('Test de niveau');
  });
});

describe('WritingPage', () => {
  it('sends the text and renders score, corrections and the corrected version', async () => {
    const http = configure();
    const f = TestBed.createComponent(WritingPage);
    f.detectChanges();
    http.expectOne('/api/ai/status').flush(status(true));
    http.expectOne('/api/ai/writing').flush([]);
    f.detectChanges();
    await f.whenStable(); // ngModel registers its controls asynchronously
    const el = f.nativeElement as HTMLElement;
    const textarea = el.querySelector<HTMLTextAreaElement>('textarea')!;
    textarea.value = 'Ich habe gestern in Kino gegangen.';
    textarea.dispatchEvent(new Event('input'));
    f.detectChanges();
    click(el, 'Corriger mon texte');
    const req = http.expectOne((r) => r.method === 'POST' && r.url === '/api/ai/writing');
    expect(req.request.body).toEqual({ text: 'Ich habe gestern in Kino gegangen.', task: null, explainIn: 'fr' });
    req.flush({
      id: 'w1', task: null, text: 'Ich habe gestern in Kino gegangen.', cefr: 'A1', score: 75, createdAt: '2026-11-18T10:00:00Z',
      feedback: {
        isGerman: true, overallComment: 'Bon travail !', correctedText: 'Ich bin gestern ins Kino gegangen.',
        improvedVersion: 'Gestern bin ich ins Kino gegangen.',
        scores: { grammar: 3, vocabulary: 4, spelling: 4, structure: 4, taskCompletion: null },
        errors: [{ original: 'habe', correction: 'bin', category: 'GRAMMAR', errorTag: 'tense_perfekt', explanation: 'gehen → sein' }],
        suggestions: ['Révise le Perfekt avec sein.'], estimatedLevel: 'A2',
      },
    });
    http.expectOne('/api/ai/writing').flush([]);
    http.expectOne('/api/ai/status').flush(status(true));
    f.detectChanges();
    expect(el.textContent).toContain('75');
    expect(el.querySelector('.pr-del')!.textContent).toBe('habe');
    expect(el.querySelector('.pr-ins')!.textContent).toBe('bin');
    expect(el.textContent).toContain('Ich bin gestern ins Kino gegangen.');
    // No task was given: the task criterion is not shown among the scores.
    expect([...el.querySelectorAll('.pr-criterion')].map((c) => c.textContent)).not.toContain(expect.stringContaining('Consigne'));
  });
});

describe('DrillPage', () => {
  it('renders a set without answers, then shows the server grading with explanations', () => {
    const http = configure();
    const f = TestBed.createComponent(DrillPage);
    f.detectChanges();
    http.expectOne('/api/ai/practice/topics').flush({
      cefr: 'A1', topics: { GRAMMAR: ['negation'], VOCABULARY: ['family'], READING: ['family'], WRITING: ['family'] },
      recommendedGrammarTopic: 'negation',
    });
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Recommandé pour toi : Négation');
    click(el, 'Commencer');
    http.expectOne('/api/ai/practice/sets').flush({
      id: 's1', skill: 'GRAMMAR', cefr: 'A1', difficulty: 2, topic: 'negation', title: 'Negation', passage: null, reused: true, aiGenerated: true,
      items: [
        { index: 0, type: 'MULTIPLE_CHOICE', question: 'Ich habe ___ Auto.', options: ['kein', 'nicht'], guidance: null, minWords: null, maxWords: null },
        { index: 1, type: 'TRUE_FALSE', question: 'Stimmt das?', options: [], guidance: null, minWords: null, maxWords: null },
      ],
    });
    f.detectChanges();
    expect(el.textContent).toContain('Exercices créés par IA');
    click(el, 'kein');
    click(el, 'Faux');
    f.detectChanges();
    click(el, 'Corriger');
    const submit = http.expectOne('/api/ai/practice/sets/s1/submit');
    expect(submit.request.body).toEqual({ answers: [{ choice: 0 }, { value: false }] });
    submit.flush({
      setId: 's1', scorePercent: 50, correct: 1, graded: 2,
      items: [
        { index: 0, type: 'MULTIPLE_CHOICE', graded: true, correct: true, yourAnswer: 'kein', correctAnswer: 'kein', explanation: 'das Auto → kein' },
        { index: 1, type: 'TRUE_FALSE', graded: true, correct: false, yourAnswer: 'false', correctAnswer: 'true', explanation: 'Le texte le dit.' },
      ],
    });
    f.detectChanges();
    expect(el.textContent).toContain('1 / 2 justes');
    expect(el.textContent).toContain('Réponse : Vrai');
    expect(el.textContent).toContain('das Auto → kein');
    expect(el.querySelectorAll('.pr-question.is-wrong').length).toBe(1);
  });
});

describe('PlacementPage', () => {
  it('runs questions, offers the optional writing step and shows the result', () => {
    const http = configure();
    const f = TestBed.createComponent(PlacementPage);
    f.detectChanges();
    http.expectOne('/api/placement').flush({ current: null, latest: null });
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;
    click(el, 'Commencer le test');
    http.expectOne('/api/placement/start').flush({
      attemptId: 'a1', stage: 'QUESTIONS', writingPrompt: null, aiAvailable: false,
      question: { attemptId: 'a1', itemId: 'a1-g1', number: 1, maxQuestions: 24, skill: 'GRAMMAR', passage: null, audioText: null,
        question: 'Ich ___ aus Tunesien.', options: ['komme', 'kommst'] },
    });
    f.detectChanges();
    expect(el.textContent).toContain('Question 1');
    click(el, 'Je ne sais pas');
    const answer = http.expectOne('/api/placement/answer');
    expect(answer.request.body).toEqual({ itemId: 'a1-g1', choice: null });
    answer.flush({ attemptId: 'a1', stage: 'WRITING', question: null, writingPrompt: 'Schreib…', aiAvailable: false });
    f.detectChanges();
    expect(el.textContent).toContain('pas disponible');
    click(el, 'Passer et voir mon résultat');
    http.expectOne('/api/placement/finish').flush({
      attemptId: 'a1', overall: 'A0', correct: 0, answered: 4, skills: { GRAMMAR: 'A0' }, writing: null,
      applied: false, placedCefr: 'A0', placedLevelTitle: null, recommendedModules: [], completedAt: '2026-11-18T10:00:00Z',
    });
    http.expectOne('/api/placement').flush({ current: null, latest: null });
    f.detectChanges();
    expect(el.textContent).toContain('Ton niveau : A0');
    expect(el.textContent).toContain('0 bonnes réponses sur 4');
  });
});
