import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { TutorApi } from '../../core/api/apis';
import { I18nService } from '../../core/i18n/i18n.service';
import { TutorPage } from './tutor';

const profile = { derjaScript: 'ARABIC' };
const conv = {
  id: 'c1',
  title: 'Saluer',
  lessonId: 'L1',
  createdAt: '2026-11-17T10:00:00Z',
  updatedAt: '2026-11-17T10:00:00Z',
};

function setup(available: boolean) {
  localStorage.clear();
  TestBed.configureTestingModule({
    providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
  });
  TestBed.inject(I18nService).setLocale('fr');
  const fixture = TestBed.createComponent(TutorPage);
  fixture.componentRef.setInput('c', 'c1');
  fixture.detectChanges();
  const http = TestBed.inject(HttpTestingController);
  http.expectOne('/api/tutor/status').flush({
    available,
    model: null,
    dailyMessageLimit: 30,
    messagesUsedToday: 0,
    remainingToday: 30,
  });
  http.expectOne('/api/tutor/conversations').flush([conv]);
  http.expectOne('/api/student/profile').flush(profile);
  http.expectOne('/api/tutor/conversations/c1/messages').flush([]);
  fixture.detectChanges();
  return { fixture, http, el: fixture.nativeElement as HTMLElement };
}

describe('TutorPage', () => {
  it('says honestly when the AI teacher is not configured and disables the composer', () => {
    const { el } = setup(false);
    expect(el.textContent).toContain('Le professeur IA n’est pas encore activé');
    expect(el.querySelector<HTMLTextAreaElement>('#tu-input')!.disabled).toBe(true);
  });

  it('streams the reply live, then renders both turns with German highlighted', () => {
    const { fixture, el } = setup(true);
    const exchange = {
      student: { id: 'm1', role: 'STUDENT', content: 'Kifech nsallem?', createdAt: '2026-11-17T10:00:01Z' },
      tutor: { id: 'm2', role: 'TUTOR', content: 'نقولو ⟦Guten Morgen⟧', createdAt: '2026-11-17T10:00:02Z' },
      truncated: false,
      remainingToday: 29,
    } as const;
    const spy = vi.spyOn(TestBed.inject(TutorApi), 'stream').mockReturnValue(
      of(
        { type: 'delta', text: 'نقولو ' } as const,
        { type: 'delta', text: '⟦Guten Morgen⟧' } as const,
        { type: 'done', exchange } as never,
      ),
    );
    const input = el.querySelector<HTMLTextAreaElement>('#tu-input')!;
    input.value = 'Kifech nsallem?';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    el.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    fixture.detectChanges();
    expect(spy).toHaveBeenCalledWith('c1', 'Kifech nsallem?', false, null);
    expect(el.querySelectorAll('dp-chat-message').length).toBe(2);
    expect(el.querySelector('.cm__de')!.textContent!.trim()).toBe('Guten Morgen');
    expect(el.textContent).toContain('29 / 30 messages');
    expect(el.querySelector('.tu-listen')).toBeTruthy();
  });

  it('lays out a French reply left-to-right even when Derja is read in Arabic letters', () => {
    const { fixture, el } = setup(true);
    const exchange = {
      student: { id: 'm1', role: 'STUDENT', content: 'Comment dire merci ?', createdAt: '2026-11-17T10:00:01Z' },
      tutor: { id: 'm2', role: 'TUTOR', content: 'On dit ⟦Danke⟧. À toi !', createdAt: '2026-11-17T10:00:02Z' },
      truncated: false,
      remainingToday: 29,
    } as const;
    vi.spyOn(TestBed.inject(TutorApi), 'stream').mockReturnValue(
      of({ type: 'delta', text: 'On dit ⟦Danke⟧. À toi !' } as const, { type: 'done', exchange } as never),
    );
    const input = el.querySelector<HTMLTextAreaElement>('#tu-input')!;
    input.value = 'Comment dire merci ?';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    el.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    fixture.detectChanges();
    const bubbles = [...el.querySelectorAll('.cm__bubble')].map((b) => b.getAttribute('dir'));
    expect(bubbles).toEqual(['ltr', 'ltr']);
  });

  it('keeps the draft when sending fails', () => {
    const { fixture, el } = setup(true);
    vi.spyOn(TestBed.inject(TutorApi), 'stream').mockReturnValue(
      throwError(() => ({ status: 503, code: 'TUTOR_FAILED' })),
    );
    const input = el.querySelector<HTMLTextAreaElement>('#tu-input')!;
    input.value = 'Hallo';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    el.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    fixture.detectChanges();
    expect(el.querySelector<HTMLTextAreaElement>('#tu-input')!.value).toBe('Hallo');
  });
});
