import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormControl } from '@angular/forms';
import { provideRouter } from '@angular/router';
import { CurriculumApi, ExerciseApi, ProgressApi, VocabularyApi } from '../core/api/apis';
import { toApiError } from '../core/api/api-error';
import type { AnswerPayload, Exercise } from '../core/api/models';
import { I18nService } from '../core/i18n/i18n.service';
import { Login, safeReturnUrl } from './auth/login';
import { Register, passwordPolicy } from './auth/register';
import { youTubeId, vimeoId } from './student/lesson/media-player';
import { ExercisePlayer } from './student/exercise/exercise-player';

function providers() {
  return [provideRouter([]), provideHttpClient(), provideHttpClientTesting()];
}

describe('API services', () => {
  beforeEach(() => TestBed.configureTestingModule({ providers: providers() }));
  afterEach(() => TestBed.inject(HttpTestingController).verify());

  it('call the documented endpoints with encoded ids', () => {
    const ctrl = TestBed.inject(HttpTestingController);
    TestBed.inject(CurriculumApi).lesson('a/b').subscribe();
    ctrl.expectOne('/api/lessons/a%2Fb').flush({});
    TestBed.inject(CurriculumApi).complete('L1').subscribe();
    expect(ctrl.expectOne('/api/lessons/L1/complete').request.method).toBe('POST');
    TestBed.inject(ExerciseApi)
      .submit('E1', { optionIds: ['o1'] })
      .subscribe();
    expect(ctrl.expectOne('/api/exercises/E1/submit').request.body).toEqual({
      answer: { optionIds: ['o1'] },
    });
    TestBed.inject(ProgressApi).dashboard().subscribe();
    ctrl.expectOne('/api/student/dashboard').flush({});
    TestBed.inject(VocabularyApi).review('i1', 'GOOD', 's1').subscribe();
    expect(ctrl.expectOne('/api/vocabulary/review').request.body).toEqual({
      itemId: 'i1',
      rating: 'GOOD',
      sessionId: 's1',
    });
  });

  it('normalizes problem+json errors', () => {
    const ctrl = TestBed.inject(HttpTestingController);
    let err: ReturnType<typeof toApiError> | null = null;
    TestBed.inject(CurriculumApi)
      .start('L2')
      .subscribe({ error: (e) => (err = toApiError(e)) });
    ctrl
      .expectOne('/api/lessons/L2/start')
      .flush(
        { code: 'LESSON_LOCKED', detail: 'Locked', errors: {} },
        { status: 403, statusText: 'Forbidden' },
      );
    expect(err).toEqual({ status: 403, code: 'LESSON_LOCKED', message: 'Locked', fieldErrors: {} });
  });
});

describe('auth forms', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ providers: providers() });
    TestBed.inject(I18nService).setLocale('fr');
  });

  it('safeReturnUrl only accepts same-app paths (no open redirect)', () => {
    expect(safeReturnUrl('/app/path')).toBe('/app/path');
    expect(safeReturnUrl('//evil.com')).toBe('/app');
    expect(safeReturnUrl('https://evil.com')).toBe('/app');
    expect(safeReturnUrl('/\\evil.com')).toBe('/app');
    expect(safeReturnUrl(undefined)).toBe('/app');
  });

  it('password policy mirrors the server rule', () => {
    expect(passwordPolicy(new FormControl('short1', { nonNullable: true }))).toEqual({
      passwordLength: true,
    });
    expect(passwordPolicy(new FormControl('onlyletters', { nonNullable: true }))).toEqual({
      passwordMix: true,
    });
    expect(passwordPolicy(new FormControl('Passwort123', { nonNullable: true }))).toBeNull();
  });

  it('login shows validation errors and does not call the API when invalid', () => {
    const fixture = TestBed.createComponent(Login);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    el.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    fixture.detectChanges();
    expect(el.textContent).toContain('Ce champ est obligatoire.');
    TestBed.inject(HttpTestingController).expectNone('/api/auth/login');
  });

  it('register maps EMAIL_TAKEN to the email field', () => {
    const fixture = TestBed.createComponent(Register);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const type = (sel: string, v: string) => {
      const input = el.querySelector<HTMLInputElement>(sel)!;
      input.value = v;
      input.dispatchEvent(new Event('input'));
    };
    type('input[autocomplete="given-name"]', 'Lina');
    type('input[type="email"]', 'lina@test.tn');
    type('input[autocomplete="new-password"]', 'Passwort123');
    el.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    TestBed.inject(HttpTestingController)
      .expectOne('/api/auth/register')
      .flush({ code: 'EMAIL_TAKEN' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(el.textContent).toContain('Un compte existe déjà avec cet e-mail.');
  });
});

describe('media-player id parsing', () => {
  it('accepts only well-formed YouTube / Vimeo ids', () => {
    expect(youTubeId('https://www.youtube.com/watch?v=dQw4w9WgXcQ')).toBe('dQw4w9WgXcQ');
    expect(youTubeId('https://youtu.be/dQw4w9WgXcQ')).toBe('dQw4w9WgXcQ');
    expect(youTubeId('https://www.youtube.com/watch?v=bad"onload=1')).toBeNull();
    expect(youTubeId('https://evil.com/watch?v=dQw4w9WgXcQ')).toBeNull();
    expect(vimeoId('https://vimeo.com/123456789')).toBe('123456789');
    expect(vimeoId('https://notvimeo.com/123456789')).toBeNull();
  });
});

describe('ExercisePlayer', () => {
  @Component({
    imports: [ExercisePlayer],
    template: `<dp-exercise-player
      [exercise]="exercise()"
      [attempt]="attempt()"
      (answerChange)="answer = $event"
    />`,
  })
  class Host {
    exercise = signal<Exercise>(ex('SENTENCE_ORDER'));
    attempt = signal(0);
    answer: AnswerPayload | null = null;
  }

  function ex(type: Exercise['type'], extra: Partial<Exercise> = {}): Exercise {
    return {
      id: 'e1',
      type,
      prompt: 'Prompt',
      instructions: null,
      skill: 'GRAMMAR',
      points: 1,
      position: 1,
      objectiveId: null,
      blankCount: null,
      lastAnswer: null,
      options: [
        { id: 'w1', label: 'Ich', side: null },
        { id: 'w2', label: 'komme', side: null },
      ],
      ...extra,
    };
  }

  beforeEach(() => TestBed.configureTestingModule({ providers: providers() }));

  it('emits an order only once every word is used', () => {
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const bank = () => [...el.querySelectorAll<HTMLButtonElement>('.ex-order__bank .ex-chip')];
    bank()[0].click();
    fixture.detectChanges();
    expect(fixture.componentInstance.answer).toBeNull();
    bank()[0].click();
    fixture.detectChanges();
    expect(fixture.componentInstance.answer).toEqual({ order: ['w1', 'w2'] });
  });

  it('fill-blank renders inline inputs and emits only when all are filled', () => {
    const fixture = TestBed.createComponent(Host);
    fixture.componentInstance.exercise.set(
      ex('FILL_BLANK', { prompt: 'Guten ___, Frau ___!', blankCount: 2, options: [] }),
    );
    fixture.detectChanges();
    const inputs = [
      ...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLInputElement>(
        'input.ex-blank',
      ),
    ];
    expect(inputs.length).toBe(2);
    inputs[0].value = 'Tag';
    inputs[0].dispatchEvent(new Event('input'));
    expect(fixture.componentInstance.answer).toBeNull();
    inputs[1].value = 'Weber';
    inputs[1].dispatchEvent(new Event('input'));
    expect(fixture.componentInstance.answer).toEqual({ blanks: ['Tag', 'Weber'] });
  });

  it('keeps the answer when the same exercise is refetched, resets on a new attempt', () => {
    const fixture = TestBed.createComponent(Host);
    fixture.componentInstance.exercise.set(ex('MULTIPLE_CHOICE'));
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    el.querySelector<HTMLButtonElement>('[role=radio]')!.click();
    fixture.detectChanges();
    expect(fixture.componentInstance.answer).toEqual({ optionIds: ['w1'] });

    fixture.componentInstance.exercise.set({ ...ex('MULTIPLE_CHOICE') }); // same id, new object
    fixture.detectChanges();
    expect(el.querySelector('[role=radio]')!.getAttribute('aria-checked')).toBe('true');

    fixture.componentInstance.attempt.set(1);
    fixture.detectChanges();
    expect(el.querySelector('[role=radio]')!.getAttribute('aria-checked')).toBe('false');
    expect(fixture.componentInstance.answer).toBeNull();
  });
});
