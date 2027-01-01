import { toApiError } from '../../core/api/api-error';
import type { I18nService } from '../../core/i18n/i18n.service';
import type { MessageKey } from '../../core/i18n/messages.fr';

const BY_CODE: Record<string, MessageKey> = {
  AI_UNAVAILABLE: 'ai.error.unavailable',
  AI_QUOTA_EXCEEDED: 'ai.error.quota',
  AI_AUDIO_QUOTA_EXCEEDED: 'ai.error.audioQuota',
  AI_DAY_FULL: 'ai.error.dayFull',
  AI_BUDGET_EXHAUSTED: 'ai.error.budget',
  AI_FAILED: 'ai.error.failed',
  AI_INVALID_OUTPUT: 'ai.error.invalid',
  TEXT_TOO_SHORT: 'ai.error.tooShort',
  TEXT_TOO_LONG: 'ai.error.tooLong',
  EMPTY_TEXT: 'ai.error.tooShort',
  INVALID_AUDIO: 'ai.error.audio',
  EMPTY_AUDIO: 'ai.error.audio',
  AUDIO_TOO_LARGE: 'ai.error.audioLong',
  AUDIO_TOO_LONG: 'ai.error.audioLong',
  AUDIO_TOO_SHORT: 'ai.error.audioShort',
  INVALID_ANSWER: 'drill.answerAll',
};

/** Student-friendly message for an AI feature error (quota, outage, validation…). */
export function aiErrorMessage(err: unknown, i18n: I18nService): string {
  const e = toApiError(err);
  const key = BY_CODE[e.code];
  if (key) return i18n.t(key);
  if (e.status === 0) return i18n.t('error.offlineBody');
  return i18n.t('error.genericBody');
}

/** Topic ids come from the server; unknown ids are shown humanised instead of as raw keys. */
export function topicLabel(topic: string, i18n: I18nService): string {
  const key = ('topic.' + topic) as MessageKey;
  const label = i18n.t(key);
  return label === key ? topic.replace(/_/g, ' ') : label;
}
