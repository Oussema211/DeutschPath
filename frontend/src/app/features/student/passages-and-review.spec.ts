import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import type { Passage } from '../../core/api/models';
import { I18nService } from '../../core/i18n/i18n.service';
import { LessonWords } from './lesson/lesson-words';
import { PassageView } from './lesson/passage-view';
import { MixedReview } from './mixed-review';

const clip: Passage = { id: 'p', kind: 'LISTENING', title: 'At the station', text: 'Der Zug kommt um acht.', audioUrl: '/audio/a0/x.mp3' };

function setup(): void {
  TestBed.configureTestingModule({
    providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
  });
  TestBed.inject(I18nService).setLocale('en');
}

function button(el: HTMLElement, text: string): HTMLButtonElement {
  const b = [...el.querySelectorAll('button')].find((x) => x.textContent!.includes(text));
  if (!b) throw new Error(`no button "${text}" in: ${el.textContent}`);
  return b;
}

describe('passage', () => {
  function render(p: Passage) {
    setup();
    const f = TestBed.createComponent(PassageView);
    f.componentRef.setInput('passage', p);
    f.detectChanges();
    return { f, el: f.nativeElement as HTMLElement };
  }

  it('keeps the transcript closed until the student opens it', () => {
    const { f, el } = render(clip);
    expect(el.querySelector('audio')!.getAttribute('src')).toBe('/audio/a0/x.mp3');
    expect(el.textContent).not.toContain('Der Zug');
    button(el, 'Show the text').click();
    f.detectChanges();
    expect(el.textContent).toContain('Der Zug kommt um acht.');
  });

  it('plays slower on request', () => {
    const { f, el } = render(clip);
    button(el, 'Slower').click();
    f.detectChanges();
    expect(el.querySelector('audio')!.playbackRate).toBeLessThan(1);
  });

  it('offers no transcript in an exam and says when the sound fails', () => {
    const { f, el } = render({ ...clip, text: null });
    expect(el.textContent).not.toContain('Show the text');
    el.querySelector('audio')!.dispatchEvent(new Event('error'));
    f.detectChanges();
    expect(el.querySelector('[role=alert]')).toBeTruthy();
  });

  it('shows a reading text directly', () => {
    const { el } = render({ ...clip, kind: 'READING', audioUrl: null });
    expect(el.querySelector('audio')).toBeNull();
    expect(el.textContent).toContain('Der Zug kommt um acht.');
  });
});

describe('words of a lesson', () => {
  it('lists words with article, meaning in the chosen language and example', () => {
    setup();
    const f = TestBed.createComponent(LessonWords);
    f.componentRef.setInput('lessonId', 'L1');
    f.detectChanges();
    TestBed.inject(HttpTestingController).expectOne('/api/vocabulary/lessons/L1').flush([
      { id: 'w', german: 'Zug', article: 'der', plural: 'Züge', partOfSpeech: 'NOUN', translationFr: 'train', translationAr: 'تران', translationEn: 'train (EN)', exampleDe: 'Der Zug ist da.', exampleTranslation: null },
    ]);
    f.detectChanges();
    const text = (f.nativeElement as HTMLElement).textContent!;
    expect(text).toContain('der Zug');
    expect(text).toContain('die Züge');
    expect(text).toContain('train (EN)');
    expect(text).toContain('Der Zug ist da.');
  });
});

describe('mixed review', () => {
  const tf = (id: string) => ({
    id, type: 'TRUE_FALSE', prompt: `Question ${id}`, instructions: null, skill: 'GRAMMAR', points: 1, position: 1, objectiveId: null,
    options: [{ id: 'yes', label: 'True', side: null }, { id: 'no', label: 'False', side: null }], blankCount: null, lastAnswer: null, passage: null,
  });

  it('asks a missed question again at the end and counts first tries only', () => {
    setup();
    const f = TestBed.createComponent(MixedReview);
    const http = TestBed.inject(HttpTestingController);
    const el = f.nativeElement as HTMLElement;
    f.detectChanges();
    http.expectOne((r) => r.url === '/api/exercises/review').flush({ due: 2, exercises: [tf('a'), tf('b')] });
    f.detectChanges();

    const answer = (id: string, correct: boolean) => {
      expect(el.textContent).toContain(`Question ${id}`);
      button(el, 'True').click();
      f.detectChanges();
      button(el, 'Check').click();
      http.expectOne(`/api/exercises/${id}/submit`).flush({
        exerciseId: id, result: correct ? 'CORRECT' : 'INCORRECT', score: correct ? 1 : 0, correct,
        correctAnswer: 'True', explanation: null, evaluatorFeedback: null, objective: null,
      });
      f.detectChanges();
    };
    answer('a', false);
    expect(el.textContent).toContain('come back at the end');
    button(el, 'Next').click();
    f.detectChanges();
    answer('b', true);
    button(el, 'Next').click();
    f.detectChanges();
    answer('a', true);
    button(el, 'Next').click();
    f.detectChanges();
    expect(el.textContent).toContain('1 right on the first try out of 2');
  });

  it('says so when nothing is due', () => {
    setup();
    const f = TestBed.createComponent(MixedReview);
    f.detectChanges();
    TestBed.inject(HttpTestingController).expectOne((r) => r.url === '/api/exercises/review').flush({ due: 0, exercises: [] });
    f.detectChanges();
    expect((f.nativeElement as HTMLElement).textContent).toContain('Nothing to review');
  });
});
