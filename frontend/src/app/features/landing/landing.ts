import { DOCUMENT } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  inject,
  signal,
} from '@angular/core';
import { RouterLink } from '@angular/router';
import { PlanService } from '../../core/api/billing-api';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService, LOCALES, type Locale } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { ThemeService } from '../../core/theme/theme.service';
import { LevelBadge, type CefrLevel } from '../../design-system/badge/badge';
import { Logo } from '../../design-system/brand/logo';
import { Button } from '../../design-system/button/button';
import { ChatMessage } from '../../design-system/chat-message/chat-message';
import { Icon } from '../../design-system/icon/icon';
import type { IconName } from '../../design-system/icon/icon.registry';
import { Reveal } from '../../shared/reveal';
import { SupportContact } from '../../shared/support-contact';
import { TrialOffer } from './trial-offer';

type Gender = 'der' | 'die' | 'das';

/**
 * Public landing page: photographic hero, live product previews, the method, the CEFR path,
 * goals, FAQ and a final call to action. Every claim on this page is a product fact.
 */
@Component({
  selector: 'dp-landing',
  imports: [RouterLink, Logo, Button, Icon, ChatMessage, LevelBadge, Reveal, SupportContact, TrialOffer],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './landing.html',
  styleUrl: './landing.css',
  host: { '(window:scroll)': 'onScroll()' },
})
export class Landing {
  protected readonly i18n = inject(I18nService);
  protected readonly theme = inject(ThemeService);
  protected readonly auth = inject(AuthService);
  protected readonly plan = inject(PlanService);
  private readonly doc = inject(DOCUMENT);

  protected readonly locales = LOCALES;
  protected readonly year = new Date().getFullYear();
  protected readonly signedIn = computed(() => this.auth.isAuthenticated());
  protected readonly scrolled = signal(false);
  protected readonly menuOpen = signal(false);
  protected readonly openFaq = signal<number | null>(0);

  protected readonly nav: { href: string; label: MessageKey }[] = [
    { href: '#method', label: 'landing.nav.method' },
    { href: '#path', label: 'landing.nav.path' },
    { href: '#tutor', label: 'landing.nav.tutor' },
    { href: '#faq', label: 'landing.nav.faq' },
  ];

  protected readonly facts: { value: string; label: MessageKey; icon: IconName }[] = [
    { value: '5', label: 'landing.facts.levels', icon: 'graduation-cap' },
    { value: '10–20', label: 'landing.facts.minutes', icon: 'clock' },
    { value: '7', label: 'landing.facts.types', icon: 'check-check' },
    { value: '3', label: 'landing.facts.languages', icon: 'languages' },
  ];

  /** Real A0–B2 vocabulary, coloured by grammatical gender like in the lessons. */
  protected readonly words: { g: Gender; de: string }[] = [
    { g: 'die', de: 'Wohnung' },
    { g: 'der', de: 'Bahnhof' },
    { g: 'das', de: 'Visum' },
    { g: 'die', de: 'Ausbildung' },
    { g: 'der', de: 'Termin' },
    { g: 'das', de: 'Krankenhaus' },
    { g: 'die', de: 'Bewerbung' },
    { g: 'der', de: 'Arbeitsvertrag' },
    { g: 'das', de: 'Frühstück' },
    { g: 'die', de: 'Universität' },
    { g: 'der', de: 'Ausweis' },
    { g: 'das', de: 'Gespräch' },
  ];

  protected readonly steps: { icon: IconName; title: MessageKey; body: MessageKey }[] = [
    { icon: 'map', title: 'landing.step1.title', body: 'landing.step1.body' },
    { icon: 'check-check', title: 'landing.step2.title', body: 'landing.step2.body' },
    { icon: 'rotate-ccw', title: 'landing.step3.title', body: 'landing.step3.body' },
  ];

  protected readonly levels: CefrLevel[] = ['A0', 'A1', 'A2', 'B1', 'B2'];

  protected readonly goals: { key: MessageKey; hint: MessageKey; icon: IconName }[] = [
    { key: 'goal.AUSBILDUNG', hint: 'goal.AUSBILDUNG.hint', icon: 'settings' },
    { key: 'goal.STUDIUM', hint: 'goal.STUDIUM.hint', icon: 'graduation-cap' },
    { key: 'goal.PFLEGE', hint: 'goal.PFLEGE.hint', icon: 'users' },
    { key: 'goal.FAMILY', hint: 'goal.FAMILY.hint', icon: 'home' },
    { key: 'goal.EXAM', hint: 'goal.EXAM.hint', icon: 'trophy' },
    { key: 'goal.WORK', hint: 'goal.WORK.hint', icon: 'target' },
  ];

  protected readonly faqs: { q: MessageKey; a: MessageKey }[] = [
    { q: 'landing.faq.q1', a: 'landing.faq.a1' },
    { q: 'landing.faq.q2', a: 'landing.faq.a2' },
    { q: 'landing.faq.q3', a: 'landing.faq.a3' },
    { q: 'landing.faq.q4', a: 'landing.faq.a4' },
    { q: 'landing.faq.q5', a: 'landing.faq.a5' },
    { q: 'landing.faq.q6', a: 'landing.faq.a6' },
  ];

  constructor() {
    // Know whether to show "Open my space" instead of sign-up buttons.
    void this.auth.ensureRestored();
    this.onScroll();

    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') this.menuOpen.set(false);
    };
    this.doc.addEventListener('keydown', onKey);
    inject(DestroyRef).onDestroy(() => this.doc.removeEventListener('keydown', onKey));
  }

  protected levelTitle(l: CefrLevel): MessageKey {
    return `landing.path.${l}.title` as MessageKey;
  }

  protected levelBody(l: CefrLevel): MessageKey {
    return `landing.path.${l}.body` as MessageKey;
  }

  protected onScroll(): void {
    const y = this.doc.defaultView?.scrollY ?? 0;
    this.scrolled.set(y > 24);
  }

  protected toggleFaq(index: number): void {
    this.openFaq.update((curr) => (curr === index ? null : index));
  }

  protected setLocale(code: string): void {
    this.i18n.setLocale(code as Locale);
  }
}
