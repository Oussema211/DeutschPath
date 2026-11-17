import { HttpErrorResponse } from '@angular/common/http';

/** Normalized API error (the backend returns RFC 9457 problem+json with a stable `code`). */
export interface ApiError {
  status: number;
  code: string;
  message: string;
  fieldErrors: Record<string, string>;
}

export function toApiError(err: unknown): ApiError {
  if (err instanceof HttpErrorResponse) {
    if (err.status === 0) {
      return { status: 0, code: 'NETWORK', message: 'Network error', fieldErrors: {} };
    }
    const body = (err.error ?? {}) as {
      code?: string;
      detail?: string;
      errors?: Record<string, string>;
    };
    return {
      status: err.status,
      code: body.code ?? `HTTP_${err.status}`,
      message: body.detail ?? err.message,
      fieldErrors: body.errors ?? {},
    };
  }
  return { status: -1, code: 'UNKNOWN', message: String(err), fieldErrors: {} };
}
