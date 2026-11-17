import { TestBed } from '@angular/core/testing';
import { I18nService } from './i18n.service';
import { ar } from './messages.ar';
import { en } from './messages.en';
import { fr } from './messages.fr';

describe('I18nService', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({});
  });

  it('defaults to French when nothing is stored and the browser is not fr/en/ar', () => {
    const spy = vi.spyOn(navigator, 'language', 'get').mockReturnValue('de-DE');
    const i18n = TestBed.inject(I18nService);
    expect(i18n.locale()).toBe('fr');
    spy.mockRestore();
  });

  it('interpolates parameters and leaves unknown placeholders intact', () => {
    const i18n = TestBed.inject(I18nService);
    i18n.setLocale('en');
    expect(i18n.t('stepper.step', { current: 2, total: 5 })).toBe('Step 2 of 5');
    expect(i18n.t('stepper.step', { current: 2 })).toBe('Step 2 of {total}');
  });

  it('switches to RTL for Arabic and syncs <html lang/dir>', () => {
    const i18n = TestBed.inject(I18nService);
    i18n.setLocale('ar');
    TestBed.tick();
    expect(i18n.dir()).toBe('rtl');
    expect(document.documentElement.dir).toBe('rtl');
    expect(document.documentElement.lang).toBe('ar');
    expect(localStorage.getItem('dp.locale')).toBe('ar');
  });

  it('every locale defines exactly the same keys with non-empty text', () => {
    const keys = Object.keys(fr).sort();
    for (const dict of [en, ar]) {
      expect(Object.keys(dict).sort()).toEqual(keys);
      for (const value of Object.values(dict)) expect(value.trim().length).toBeGreaterThan(0);
    }
  });
});
