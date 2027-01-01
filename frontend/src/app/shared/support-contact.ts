import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { AuthService } from '../core/auth/auth.service';
import { I18nService } from '../core/i18n/i18n.service';

/** "+21695117604" → "+216 95 117 604"; numbers from other countries are shown as configured. */
export function formatPhone(phone: string): string {
  const tn = /^\+216(\d{2})(\d{3})(\d{3})$/.exec(phone.replace(/\s/g, ''));
  return tn ? `+216 ${tn[1]} ${tn[2]} ${tn[3]}` : phone;
}

/** Support phone and email as links; renders nothing while neither is configured on the server. */
@Component({
  selector: 'dp-support-contact',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    p { display: flex; flex-wrap: wrap; gap: 4px 14px; margin: 0; }
    a { color: var(--primary); font-weight: 650; }
  `,
  template: `
    @if (phone() || email()) {
      <p>
        <span>{{ i18n.t('support.label') }}</span>
        @if (phone(); as p) {
          <a [href]="'tel:' + p"><bdi dir="ltr">{{ format(p) }}</bdi></a>
        }
        @if (email(); as e) {
          <a [href]="'mailto:' + e"><bdi dir="ltr">{{ e }}</bdi></a>
        }
      </p>
    }
  `,
})
export class SupportContact {
  protected readonly i18n = inject(I18nService);
  private readonly config = toSignal(inject(AuthService).config());
  protected readonly phone = computed(() => this.config()?.supportPhone?.replace(/\s/g, '') || null);
  protected readonly email = computed(() => this.config()?.supportEmail || null);
  protected readonly format = formatPhone;
}
