import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { I18nService, LOCALES, type Locale } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';
import { ThemeService } from '../../core/theme/theme.service';
import { Logo } from '../../design-system/brand/logo';
import { Button } from '../../design-system/button/button';
import { Icon } from '../../design-system/icon/icon';
import type { IconName } from '../../design-system/icon/icon.registry';
import { ChatMessage } from '../../design-system/chat-message/chat-message';
import { IllusHeroJourney } from '../../design-system/illustrations/hero-journey';

@Component({
  selector: 'dp-landing',
  imports: [RouterLink, Logo, Button, Icon, ChatMessage, IllusHeroJourney],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './landing.html',
  styleUrl: './landing.css',
})
export class Landing {
  protected readonly i18n = inject(I18nService);
  protected readonly theme = inject(ThemeService);
  protected readonly auth = inject(AuthService);
  protected readonly locales = LOCALES;
  protected readonly year = new Date().getFullYear();
  protected readonly signedIn = computed(() => this.auth.isAuthenticated());

  protected readonly steps: { icon: IconName; title: MessageKey; body: MessageKey }[] = [
    { icon: 'map', title: 'landing.step1.title', body: 'landing.step1.body' },
    { icon: 'check-check', title: 'landing.step2.title', body: 'landing.step2.body' },
    { icon: 'rotate-ccw', title: 'landing.step3.title', body: 'landing.step3.body' },
  ];

  protected readonly features: { icon: IconName; title: MessageKey; body: MessageKey }[] = [
    { icon: 'target', title: 'landing.f.lessons.title', body: 'landing.f.lessons.body' },
    { icon: 'circle-check', title: 'landing.f.feedback.title', body: 'landing.f.feedback.body' },
    { icon: 'layers', title: 'landing.f.srs.title', body: 'landing.f.srs.body' },
    { icon: 'bot', title: 'landing.f.tutor.title', body: 'landing.f.tutor.body' },
  ];

  protected readonly goals: MessageKey[] = [
    'goal.AUSBILDUNG',
    'goal.STUDIUM',
    'goal.PFLEGE',
    'goal.FAMILY',
    'goal.EXAM',
    'goal.WORK',
  ];

  protected setLocale(code: string): void {
    this.i18n.setLocale(code as Locale);
  }

  constructor() {
    // Know whether to show "Open my space" instead of sign-up buttons.
    void this.auth.ensureRestored();
  }
}
