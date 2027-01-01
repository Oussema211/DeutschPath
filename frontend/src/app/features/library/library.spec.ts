import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { I18nService } from '../../core/i18n/i18n.service';
import { QuickSearch } from '../search/quick-search';
import { LibraryPage } from './library';
import { SOURCES, fitsLevel, fold } from './sources';

describe('source library', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    TestBed.inject(I18nService).setLocale('en');
  });

  it('has unique, https, fully translated sources for every level', () => {
    expect(new Set(SOURCES.map((s) => s.id)).size).toBe(SOURCES.length);
    for (const s of SOURCES) {
      expect(new URL(s.url).protocol).toBe('https:');
      for (const l of ['fr', 'en', 'ar'] as const) expect(s.text[l], `${s.id} ${l}`).toBeTruthy();
    }
    for (const l of ['A0', 'A1', 'A2', 'B1', 'B2'] as const) {
      expect(SOURCES.filter((s) => fitsLevel(s, l)).length).toBeGreaterThan(3);
    }
  });

  it('folds accents like the server', () => {
    expect(fold(' GRÖßE ')).toBe('grosse');
    expect(fold('أداء')).toBe('اداء');
  });

  it('filters and remembers saved sources', () => {
    const f = TestBed.createComponent(LibraryPage);
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;
    const chip = (t: string) => [...el.querySelectorAll<HTMLElement>('.lb-chip')].find((b) => b.textContent?.trim() === t)!;
    expect(el.querySelectorAll('article').length).toBe(SOURCES.length);
    chip('Exams').click();
    f.detectChanges();
    expect(el.querySelectorAll('article').length).toBe(SOURCES.filter((s) => s.kind === 'exam').length);
    el.querySelector<HTMLElement>('.lb-save')!.click();
    chip('Saved').click();
    f.detectChanges();
    expect(el.querySelectorAll('article').length).toBe(1);

    const again = TestBed.createComponent(LibraryPage);
    again.detectChanges();
    expect(again.nativeElement.querySelectorAll('.lb-save[aria-pressed="true"]').length).toBe(1);
  });

  it('opens filtered on the level given by a lesson', () => {
    const snapshot = { queryParamMap: convertToParamMap({ level: 'A0' }) };
    TestBed.resetTestingModule().configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), { provide: ActivatedRoute, useValue: { snapshot } }],
    });
    const f = TestBed.createComponent(LibraryPage);
    f.detectChanges();
    expect(f.nativeElement.querySelectorAll('article').length).toBe(SOURCES.filter((s) => fitsLevel(s, 'A0')).length);
  });

  it('quick search waits for typing to settle, then shows lessons, words and sources', async () => {
    const http = TestBed.inject(HttpTestingController);
    const f = TestBed.createComponent(QuickSearch);
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;
    const box = el.querySelector('input')!;
    for (const v of ['ta', 'tages']) {
      box.value = v;
      box.dispatchEvent(new Event('input'));
      f.detectChanges();
    }
    await new Promise((r) => setTimeout(r, 300));
    http.expectOne('/api/student/search?q=tages').flush({
      lessons: [{ id: 'l1', title: 'Mein Tagesablauf', moduleTitle: 'M', cefr: 'A1', estimatedMinutes: 15, state: 'LOCKED' }],
      words: [{ id: 'w1', german: 'Tageszeitung', article: 'die', translationFr: 'quotidien', translationEn: 'daily newspaper', cefr: 'A2', lessonId: 'l1', lessonLocked: true }],
    });
    f.detectChanges();
    expect(el.textContent).toContain('Mein Tagesablauf');
    expect(el.textContent).toContain('die Tageszeitung');
    expect(el.textContent).toContain('daily newspaper');
    expect(el.textContent).toContain('tagesschau.de');
    http.verify();
  });
});
