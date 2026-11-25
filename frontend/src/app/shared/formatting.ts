import { Pipe, PipeTransform, inject } from '@angular/core';
import { I18nService } from '../core/i18n/i18n.service';

/** "il y a 3 h" style relative time in the current UI language. */
@Pipe({ name: 'relativeTime', pure: false })
export class RelativeTimePipe implements PipeTransform {
  private readonly i18n = inject(I18nService);

  transform(iso: string | null | undefined): string {
    if (!iso) return '';
    const diffSec = Math.round((new Date(iso).getTime() - Date.now()) / 1000);
    const abs = Math.abs(diffSec);
    const rtf = new Intl.RelativeTimeFormat(this.i18n.locale(), { numeric: 'auto' });
    if (abs < 60) return rtf.format(diffSec, 'second');
    if (abs < 3600) return rtf.format(Math.round(diffSec / 60), 'minute');
    if (abs < 86400) return rtf.format(Math.round(diffSec / 3600), 'hour');
    if (abs < 86400 * 30) return rtf.format(Math.round(diffSec / 86400), 'day');
    return new Intl.DateTimeFormat(this.i18n.locale(), { dateStyle: 'medium' }).format(
      new Date(iso),
    );
  }
}

/** Short localized date. */
@Pipe({ name: 'shortDate', pure: false })
export class ShortDatePipe implements PipeTransform {
  private readonly i18n = inject(I18nService);
  transform(iso: string | null | undefined): string {
    if (!iso) return '';
    return new Intl.DateTimeFormat(this.i18n.locale(), { day: 'numeric', month: 'short' }).format(
      new Date(iso),
    );
  }
}

/**
 * Localized date (Intl, no Angular locale data needed): `{{ iso | dpDate }}` long date,
 * `{{ iso | dpDate: 'medium' }}`, `{{ iso | dpDate: 'datetime' }}`. Arabic keeps Western digits.
 */
@Pipe({ name: 'dpDate', pure: false })
export class DpDatePipe implements PipeTransform {
  private readonly i18n = inject(I18nService);
  transform(iso: string | null | undefined, style: 'long' | 'medium' | 'datetime' = 'long'): string {
    if (!iso) return '';
    const tag = this.i18n.locale() === 'ar' ? 'ar-TN-u-nu-latn' : this.i18n.locale();
    const opts: Intl.DateTimeFormatOptions =
      style === 'datetime'
        ? { dateStyle: 'medium', timeStyle: 'short' }
        : { dateStyle: style };
    return new Intl.DateTimeFormat(tag, opts).format(new Date(iso));
  }
}
