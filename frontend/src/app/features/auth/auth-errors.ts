import { toApiError } from '../../core/api/api-error';
import type { I18nService } from '../../core/i18n/i18n.service';

/** Maps an auth API failure to a translated, user-facing message. */
export function authErrorMessage(e: unknown, i18n: I18nService): string {
  const err = toApiError(e);
  switch (err.code) {
    case 'INVALID_CREDENTIALS':
      return i18n.t('auth.error.credentials');
    case 'TOO_MANY_ATTEMPTS':
      return i18n.t('auth.error.tooMany');
    case 'INVALID_OR_EXPIRED_CODE':
      return i18n.t('auth.error.badCode');
    case 'GOOGLE_TOKEN_INVALID':
    case 'GOOGLE_DISABLED':
      return i18n.t('auth.error.google');
    case 'ACCOUNT_DISABLED':
      return i18n.t('auth.error.disabled');
    case 'WRONG_PASSWORD':
      return i18n.t('auth.error.wrongPassword');
    case 'WRONG_EMAIL':
      return i18n.t('auth.error.wrongEmail');
    case 'STAFF_ACCOUNT':
      return i18n.t('auth.error.staff');
    default:
      return err.status === 0 ? i18n.t('error.offlineBody') : i18n.t('error.genericBody');
  }
}
