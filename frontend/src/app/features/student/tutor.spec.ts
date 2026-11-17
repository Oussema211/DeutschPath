import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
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
  http
    .expectOne('/api/tutor/status')
    .flush({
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

  it('sends a message and renders both turns with German highlighted', () => {
    const { fixture, http, el } = setup(true);
    const input = el.querySelector<HTMLTextAreaElement>('#tu-input')!;
    input.value = 'Kifech nsallem?';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    el.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    const req = http.expectOne('/api/tutor/conversations/c1/messages');
    expect(req.request.body).toEqual({ content: 'Kifech nsallem?' });
    req.flush({
      student: {
        id: 'm1',
        role: 'STUDENT',
        content: 'Kifech nsallem?',
        createdAt: '2026-11-17T10:00:01Z',
      },
      tutor: {
        id: 'm2',
        role: 'TUTOR',
        content: 'نقولو ⟦Guten Morgen⟧',
        createdAt: '2026-11-17T10:00:02Z',
      },
      truncated: false,
      remainingToday: 29,
    });
    fixture.detectChanges();
    expect(el.querySelectorAll('dp-chat-message').length).toBe(2);
    expect(el.querySelector('.cm__de')!.textContent).toBe('Guten Morgen');
    expect(el.textContent).toContain('29 / 30 messages');
  });

  it('keeps the draft when sending fails', () => {
    const { fixture, http, el } = setup(true);
    const input = el.querySelector<HTMLTextAreaElement>('#tu-input')!;
    input.value = 'Hallo';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    el.querySelector<HTMLButtonElement>('button[type=submit]')!.click();
    http
      .expectOne('/api/tutor/conversations/c1/messages')
      .flush({ code: 'TUTOR_FAILED' }, { status: 503, statusText: 'x' });
    fixture.detectChanges();
    expect(el.querySelector<HTMLTextAreaElement>('#tu-input')!.value).toBe('Hallo');
  });
});
