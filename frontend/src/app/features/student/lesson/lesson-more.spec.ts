import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { I18nService } from '../../../core/i18n/i18n.service';
import { LessonPage } from './lesson-page';

describe('lesson "go further" box', () => {
  function render(extra: object): HTMLElement {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    TestBed.inject(I18nService).setLocale('en');
    const f = TestBed.createComponent(LessonPage);
    f.componentRef.setInput('id', 'L1');
    f.detectChanges();
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/lessons/L1').flush({
      id: 'L1', slug: 's', title: 'The passive', summary: null, estimatedMinutes: 20, state: 'COMPLETED',
      locked: false, sample: false, completionRule: 'MANUAL', courseId: 'c', courseTitle: 'C',
      module: { id: 'm', title: 'M', level: { id: 'v', cefr: 'B1', title: 'B1' } },
      prerequisites: [], objectives: [], examples: [], kind: 'LESSON', resources: [], ...extra,
    });
    f.detectChanges();
    return f.nativeElement as HTMLElement;
  }

  it('shows topic links with their source, and the library at the lesson level', () => {
    const el = render({
      resources: [{ id: 'r', type: 'LINK', title: 'Rules: the passive', url: 'https://deutsch.lingolia.com/en/x', provider: 'Lingolia', durationSeconds: null, transcript: null }],
    });
    const a = el.querySelector<HTMLAnchorElement>('.lp-more a')!;
    expect(a.href).toBe('https://deutsch.lingolia.com/en/x');
    expect(a.rel).toContain('noopener');
    expect(el.querySelector('.lp-more')!.textContent).toContain('Lingolia');
    expect(el.querySelector('a[href="/app/library?level=B1"]')).toBeTruthy();
    expect(el.querySelector('.lp-novideo')).toBeTruthy();
  });

  it('does not announce a missing video on exams', () => {
    expect(render({ kind: 'EXAM' }).querySelector('.lp-novideo')).toBeNull();
  });
});
