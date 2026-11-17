import { TestBed } from '@angular/core/testing';
import { ThemeService } from './theme.service';

function mockSystemDark(dark: boolean) {
  vi.stubGlobal(
    'matchMedia',
    vi.fn().mockImplementation((query: string) => ({
      matches: dark && query.includes('dark'),
      media: query,
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
    })),
  );
  window.matchMedia = globalThis.matchMedia;
}

describe('ThemeService', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({});
  });
  afterEach(() => vi.unstubAllGlobals());

  it('follows the system preference by default', () => {
    mockSystemDark(true);
    const theme = TestBed.inject(ThemeService);
    TestBed.tick();
    expect(theme.preference()).toBe('system');
    expect(theme.resolved()).toBe('dark');
    expect(document.documentElement.dataset['theme']).toBe('dark');
  });

  it('persists an explicit choice and forgets it when returning to system', () => {
    mockSystemDark(false);
    const theme = TestBed.inject(ThemeService);
    theme.toggle();
    expect(theme.resolved()).toBe('dark');
    expect(localStorage.getItem('dp.theme')).toBe('dark');
    theme.setPreference('system');
    expect(localStorage.getItem('dp.theme')).toBeNull();
    expect(theme.resolved()).toBe('light');
  });

  it('ignores a corrupted stored value', () => {
    mockSystemDark(false);
    localStorage.setItem('dp.theme', 'purple');
    expect(TestBed.inject(ThemeService).preference()).toBe('system');
  });
});
