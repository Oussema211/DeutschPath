import type { CefrLevel } from '../../design-system/badge/badge';

/** The level badge covers A0–B2; higher AI estimates (C1) are shown as the top badge. */
export function badgeLevel(cefr: string | null | undefined): CefrLevel {
  switch (cefr) {
    case 'A0':
    case 'A1':
    case 'A2':
    case 'B1':
    case 'B2':
      return cefr;
    case 'C1':
    case 'C2':
      return 'B2';
    default:
      return 'A0';
  }
}

/** UI language → default explanation language for AI feedback. */
export function defaultExplainLang(locale: string): 'fr' | 'en' | 'ar' {
  return locale === 'en' ? 'en' : locale === 'ar' ? 'ar' : 'fr';
}
