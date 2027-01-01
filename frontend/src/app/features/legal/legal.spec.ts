import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { I18nService } from '../../core/i18n/i18n.service';
import { ProfilePage } from '../student/profile';
import { LegalPage } from './legal';
import { LEGAL } from './legal-text';

describe('legal pages and personal data', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    TestBed.inject(I18nService).setLocale('en');
  });

  it('say the same things in every language', () => {
    for (const doc of ['privacy', 'terms'] as const) {
      const shape = (l: 'fr' | 'en' | 'ar') => LEGAL[doc][l].sections.map((s) => s.items.length);
      expect(shape('en')).toEqual(shape('fr'));
      expect(shape('ar')).toEqual(shape('fr'));
    }
  });

  it('show the contact address only when it is configured', () => {
    const f = TestBed.createComponent(LegalPage);
    f.componentRef.setInput('doc', 'privacy');
    f.detectChanges();
    expect(f.nativeElement.querySelector('a[href^="mailto:"]')).toBeNull();
    TestBed.inject(HttpTestingController)
      .expectOne('/api/auth/config')
      .flush({ googleClientId: null, emailDelivery: false, supportEmail: 'help@example.com', supportPhone: '+21612345678' });
    f.detectChanges();
    expect(f.nativeElement.querySelector('a[href="mailto:help@example.com"]')).not.toBeNull();
    expect(f.nativeElement.querySelector('a[href="tel:+21612345678"]').textContent).toBe('+216 12 345 678');
  });

  it('account deletion asks for the password and shows a wrong one', () => {
    const http = TestBed.inject(HttpTestingController);
    const f = TestBed.createComponent(ProfilePage);
    f.detectChanges();
    http.expectOne('/api/student/profile').flush({ displayName: 'Amira', email: 'a@test.tn', uiLocale: 'en', derjaScript: 'ARABIC', roles: [] });
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;
    const button = (t: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.includes(t))!;
    button('Delete my account').click();
    f.detectChanges();
    button('Delete permanently').click();
    f.detectChanges();
    http.expectNone('/api/auth/delete-account');

    el.querySelector<HTMLInputElement>('.pf-danger input')!.value = 'nope';
    button('Delete permanently').click();
    const req = http.expectOne('/api/auth/delete-account');
    expect(req.request.body).toEqual({ password: 'nope' });
    req.flush({ code: 'WRONG_PASSWORD' }, { status: 400, statusText: 'Bad Request' });
    f.detectChanges();
    expect(el.querySelector('.pf-danger')!.textContent).toContain('The current password is incorrect.');
  });
});
