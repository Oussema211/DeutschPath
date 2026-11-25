import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

const API = environment.apiBaseUrl;

export type SubscriptionState = 'TRIAL' | 'ACTIVE' | 'EXPIRED' | 'STAFF';
export type PaymentMethodCode = 'FLOUCI' | 'D17';
export type PaymentStatus = 'PENDING' | 'APPROVED' | 'REJECTED';

export interface PaymentMethod {
  code: PaymentMethodCode;
  account: string;
  holder: string | null;
}

export interface PaymentView {
  id: string;
  method: PaymentMethodCode;
  amountMillimes: number;
  months: number;
  reference: string | null;
  status: PaymentStatus;
  adminNote: string | null;
  createdAt: string;
  reviewedAt: string | null;
}

export interface BillingStatus {
  state: SubscriptionState;
  hasAccess: boolean;
  trialEndsAt: string;
  paidUntil: string | null;
  accessUntil: string;
  daysLeft: number;
  priceMillimes: number;
  methods: PaymentMethod[];
  pending: PaymentView | null;
}

export interface AdminPaymentRequest {
  id: string;
  userId: string;
  email: string;
  displayName: string | null;
  method: PaymentMethodCode;
  amountMillimes: number;
  months: number;
  reference: string | null;
  status: PaymentStatus;
  adminNote: string | null;
  createdAt: string;
  reviewedAt: string | null;
  trialEndsAt: string | null;
  paidUntil: string | null;
}

export interface Certificate {
  id: string;
  cefr: string;
  holderName: string;
  scorePercent: number;
  code: string;
  issuedAt: string;
  courseTitle: string;
}

export interface CertificateVerification {
  valid: boolean;
  cefr: string | null;
  holderName: string | null;
  scorePercent: number;
  issuedAt: string | null;
}

/** 49000 millimes → "49 TND" (Western digits, standard in Tunisia). */
export function formatTnd(millimes: number): string {
  const tnd = millimes / 1000;
  return `${Number.isInteger(tnd) ? tnd : tnd.toFixed(3)} TND`;
}

/**
 * The public offer (trial length + monthly price), shown before and right after sign-up.
 * Starts from the default offer so the text renders immediately, then follows the server config.
 */
@Injectable({ providedIn: 'root' })
export class PlanService {
  private readonly plan = signal({ trialDays: 7, priceMillimes: 49000 });
  /** Ready-made i18n params: `{days}` and `{price}`. */
  readonly params = computed(() => ({
    days: this.plan().trialDays,
    price: formatTnd(this.plan().priceMillimes),
  }));

  constructor() {
    inject(HttpClient)
      .get<{ trialDays: number; priceMillimes: number }>(`${API}/public/plan`)
      .subscribe({ next: (p) => this.plan.set(p), error: () => undefined });
  }
}

@Injectable({ providedIn: 'root' })
export class BillingApi {
  private readonly http = inject(HttpClient);

  status(): Observable<BillingStatus> {
    return this.http.get<BillingStatus>(`${API}/billing/status`);
  }

  payments(): Observable<PaymentView[]> {
    return this.http.get<PaymentView[]>(`${API}/billing/payments`);
  }

  /** Sends the screenshot as the raw request body (JPEG / PNG / WebP, ≤ 5 MB). */
  submit(method: PaymentMethodCode, months: number, reference: string, file: File): Observable<PaymentView> {
    const params: Record<string, string> = { method, months: String(months) };
    if (reference.trim()) params['reference'] = reference.trim();
    return this.http.post<PaymentView>(`${API}/billing/payments`, file, {
      params,
      headers: { 'Content-Type': file.type },
    });
  }
}

@Injectable({ providedIn: 'root' })
export class CertificateApi {
  private readonly http = inject(HttpClient);

  mine(): Observable<Certificate[]> {
    return this.http.get<Certificate[]>(`${API}/certificates`);
  }

  one(id: string): Observable<Certificate> {
    return this.http.get<Certificate>(`${API}/certificates/${id}`);
  }

  verify(code: string): Observable<CertificateVerification> {
    return this.http.get<CertificateVerification>(`${API}/public/certificates/${encodeURIComponent(code)}`);
  }
}

@Injectable({ providedIn: 'root' })
export class AdminBillingApi {
  private readonly http = inject(HttpClient);

  requests(status: PaymentStatus | 'ALL' = 'PENDING'): Observable<AdminPaymentRequest[]> {
    return this.http.get<AdminPaymentRequest[]>(`${API}/admin/billing/requests`, { params: { status } });
  }

  proof(id: string): Observable<Blob> {
    return this.http.get(`${API}/admin/billing/requests/${id}/proof`, { responseType: 'blob' });
  }

  approve(id: string, months: number, note: string): Observable<AdminPaymentRequest> {
    return this.http.post<AdminPaymentRequest>(`${API}/admin/billing/requests/${id}/approve`, {
      months,
      note: note.trim() || null,
    });
  }

  reject(id: string, note: string): Observable<AdminPaymentRequest> {
    return this.http.post<AdminPaymentRequest>(`${API}/admin/billing/requests/${id}/reject`, { note });
  }

  grant(userId: string, days: number): Observable<BillingStatus> {
    return this.http.post<BillingStatus>(`${API}/admin/billing/students/${userId}/grant`, { days });
  }

  student(userId: string): Observable<BillingStatus> {
    return this.http.get<BillingStatus>(`${API}/admin/billing/students/${userId}`);
  }
}
