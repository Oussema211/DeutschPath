import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import type { ExamPart, ExamSitting } from '../../core/api/mock-exam-api';
import { I18nService } from '../../core/i18n/i18n.service';
import { ExamsPage } from './exams';
import { SittingPage } from './sitting';

const title = { fr: 'Examen', en: 'Mock exam', ar: 'امتحان' };
const reading: ExamPart = {
  title: 'Teil 1', instructions: 'Richtig oder falsch?', options: [{ key: 'Richtig', text: '' }, { key: 'Falsch', text: '' }],
  blocks: [{ title: 'Blog', text: 'Ole war krank.' }], questions: [{ question: 'Ole war gesund.', block: 0 }, { question: 'Ole war krank.', block: 0 }],
};
const writing: ExamPart = { title: 'Aufgabe 1', instructions: 'Schreiben Sie.', points: 100, words: 80, model: ['Liebe Clara,'] };

function sitting(over: Partial<ExamSitting>): ExamSitting {
  return {
    id: 's1', exam: 'b1-1', cefr: 'B1', title, skill: 'LESEN', state: 'RUNNING', minutes: 65, secondsLeft: 600, passed: false,
    passPercent: 60, selfAssessed: false, parts: [reading], answers: {}, evaluations: {}, ...over,
  };
}

function button(el: HTMLElement, text: string): HTMLButtonElement {
  const b = [...el.querySelectorAll('button')].find((x) => x.textContent!.includes(text));
  if (!b) throw new Error(`no button "${text}" in: ${el.textContent}`);
  return b;
}

describe('mock exams', () => {
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    TestBed.inject(I18nService).setLocale('en');
    http = TestBed.inject(HttpTestingController);
    window.scrollTo = () => undefined;
  });
  afterEach(() => vi.useRealTimers());

  function open(s: ExamSitting, ai = true) {
    const f = TestBed.createComponent(SittingPage);
    f.componentRef.setInput('id', 's1');
    f.detectChanges();
    http.expectOne('/api/mock-exams/sittings/s1').flush(s);
    http.expectOne('/api/ai/status').flush({ available: ai, remaining: [], speakingSecondsLeft: 360, maxRecordingSeconds: 60, maxWritingChars: 2500 });
    f.detectChanges();
    return { f, el: f.nativeElement as HTMLElement };
  }

  it('warns that the clock starts before a module begins', () => {
    const f = TestBed.createComponent(ExamsPage);
    f.detectChanges();
    http.expectOne('/api/mock-exams').flush([
      { slug: 'b1-1', cefr: 'B1', title, passed: false, modules: [{ skill: 'LESEN', minutes: 65, parts: 5, sittings: 1, best: 70, bestSelfAssessed: false, sittingId: 'old', state: 'DONE' }] },
    ]);
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;
    expect(el.textContent).toContain('not official exams');
    expect(el.textContent).toContain('Best: 70%');
    button(el, 'Take again').click();
    f.detectChanges();
    expect(el.textContent).toContain('The clock starts right away: 65 min');
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    button(el, 'go').click();
    http.expectOne('/api/mock-exams/b1-1/LESEN/start').flush(sitting({}));
    expect(navigate).toHaveBeenCalledWith(['/app/exams', 's1']);
  });

  it('saves answers, asks before handing in gaps, then shows the correction', () => {
    vi.useFakeTimers();
    const { f, el } = open(sitting({}));
    expect(el.textContent).toContain('10:00');
    button(el, 'Falsch').click();
    f.detectChanges();
    expect(el.textContent).toContain('1 / 2 answered');
    vi.advanceTimersByTime(1600);
    const save = http.expectOne('/api/mock-exams/sittings/s1/answers');
    expect(save.request.body).toEqual({ answers: { '0-0': 'Falsch' } });
    save.flush(null);

    button(el, 'Hand in').click();
    f.detectChanges();
    expect(el.textContent).toContain('1 answer(s) missing');
    button(el, 'Hand in anyway').click();
    const graded: ExamPart = { ...reading, questions: reading.questions!.map((q, i) => ({ ...q, answer: i ? 'Richtig' : 'Falsch', evidence: 'Ole war krank.' })) };
    http.expectOne('/api/mock-exams/sittings/s1/submit').flush(
      sitting({ state: 'DONE', secondsLeft: undefined, score: 50, correct: 1, questions: 2, parts: [graded], answers: { '0-0': 'Falsch' } }),
    );
    f.detectChanges();
    expect(el.textContent).toContain('Right answers: 1 / 2');
    expect(el.textContent).toContain('Right answer: Richtig');
    expect(el.querySelectorAll('.mx-right')).toHaveLength(2);
  });

  it('hands in by itself when the time is over', () => {
    vi.useFakeTimers();
    open(sitting({ secondsLeft: 2, answers: { '0-1': 'Richtig' } }));
    vi.advanceTimersByTime(2600);
    expect(http.expectOne('/api/mock-exams/sittings/s1/submit').request.body).toEqual({ answers: { '0-1': 'Richtig' } });
  });

  it('counts the plays of a clip and keeps the transcript for the correction', () => {
    const clip: ExamPart = { ...reading, plays: 1, blocks: [{ title: 'Text 1', audio: '/audio/b1/x.mp3' }] };
    const { el } = open(sitting({ skill: 'HOEREN', parts: [clip], answers: { 'play-0-0': '1' } }));
    expect(el.textContent).toContain('No plays left');
    expect(button(el, 'Listen').disabled).toBe(true);
    expect(el.querySelector('dp-passage')).toBeNull();
  });

  it('keeps a graded speaking part, and asks again after an unusable recording', () => {
    const task: ExamPart = { title: 'Teil 1', instructions: 'Sprechen Sie.', points: 100, seconds: 90 };
    const { f, el } = open(sitting({ skill: 'SPRECHEN', secondsLeft: undefined, parts: [task] }));
    const page = f.componentInstance as unknown as { wav: { set(b: Blob): void }; gradeSpeaking(): void };
    const url = '/api/mock-exams/sittings/s1/parts/0/speaking';
    const post = (body: object) => {
      page.wav.set(new Blob(['x']));
      page.gradeSpeaking();
      http.expectOne((r) => r.url === url).flush(body);
      f.detectChanges();
    };
    post({ audioQuality: 'NOISY', comment: 'Too loud', sitting: sitting({ skill: 'SPRECHEN', parts: [task] }) });
    expect(el.querySelector('dp-part-feedback')).toBeNull();
    post({ audioQuality: 'GOOD', sitting: sitting({ skill: 'SPRECHEN', state: 'DONE', score: 80, passed: true, parts: [task], evaluations: { '0': { by: 'AI', percent: 80 } } }) });
    expect(el.textContent).toContain('80 / 100 points');
  });

  it('offers self-assessment with the model answer when the AI is off', () => {
    const { f, el } = open(
      sitting({ skill: 'SCHREIBEN', state: 'GRADING', secondsLeft: undefined, parts: [writing], answers: { 'text-0': 'Liebe Clara, wie geht es dir?' } }), false);
    expect(el.textContent).toContain('AI grading is not available now');
    expect(button(el, 'Grade with the AI').disabled).toBe(true);
    button(el, 'Assess myself').click();
    f.detectChanges();
    expect(el.textContent).toContain('Liebe Clara,');
    button(el, 'Save my assessment').click();
    const req = http.expectOne('/api/mock-exams/sittings/s1/parts/0/self');
    expect(req.request.body).toEqual({ scores: [3, 3, 3, 3] });
    req.flush(sitting({ skill: 'SCHREIBEN', state: 'DONE', secondsLeft: undefined, score: 60, passed: true, selfAssessed: true, parts: [writing], evaluations: { '0': { by: 'SELF', percent: 60, scores: [3, 3, 3, 3] } } }));
    f.detectChanges();
    expect(el.textContent).toContain('60 / 100 points');
    expect(el.textContent).toContain('Assessed by you');
  });
});
