import { DOCUMENT } from '@angular/common';
import { ChangeDetectionStrategy, Component, ElementRef, inject, viewChild } from '@angular/core';
import { Router } from '@angular/router';
import { PlanService } from '../../core/api/billing-api';
import { I18nService } from '../../core/i18n/i18n.service';
import { Button } from '../../design-system/button/button';
import { Icon } from '../../design-system/icon/icon';

/**
 * Full-screen offer shown when a visitor clicks "Start your free trial": states plainly that the
 * trial lasts N days and that the subscription then costs the monthly price, before sign-up.
 */
@Component({
  selector: 'dp-trial-offer',
  imports: [Button, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dialog
      #dlg
      class="to"
      aria-labelledby="to-title"
      aria-describedby="to-price"
      (close)="unlockScroll()"
      (click)="onBackdrop($event)"
    >
      <div class="to__panel">
        <button type="button" class="to__close" (click)="close()" [attr.aria-label]="i18n.t('offer.close')">
          <dp-icon name="x" [size]="20" />
        </button>

        <p class="dp-eyebrow to__eyebrow">{{ i18n.t('offer.eyebrow') }}</p>
        <h2 id="to-title" class="to__title">{{ i18n.t('offer.title', p()) }}</h2>

        <div id="to-price" class="to__price">
          <span class="to__amount" dir="ltr">{{ p().price }}</span>
          <span class="to__per">{{ i18n.t('offer.perMonth') }}</span>
          <span class="to__after">{{ i18n.t('offer.afterTrial', p()) }}</span>
        </div>

        <ol class="to__steps">
          <li>
            <span class="to__dot to__dot--free"><dp-icon name="sparkles" [size]="18" /></span>
            <div>
              <strong>{{ i18n.t('offer.step1.title') }}</strong>
              <p>{{ i18n.t('offer.step1.body', p()) }}</p>
            </div>
          </li>
          <li>
            <span class="to__dot"><dp-icon name="bell" [size]="18" /></span>
            <div>
              <strong>{{ i18n.t('offer.step2.title') }}</strong>
              <p>{{ i18n.t('offer.step2.body', p()) }}</p>
            </div>
          </li>
          <li>
            <span class="to__dot to__dot--pay"><dp-icon name="key" [size]="18" /></span>
            <div>
              <strong>{{ i18n.t('offer.step3.title', p()) }}</strong>
              <p>{{ i18n.t('offer.step3.body', p()) }}</p>
            </div>
          </li>
        </ol>

        <div class="to__actions">
          <button dpButton size="lg" variant="accent" [block]="true" trailingIcon="arrow-right" (click)="accept()">
            {{ i18n.t('offer.accept', p()) }}
          </button>
          <button type="button" class="to__later" (click)="close()">{{ i18n.t('offer.later') }}</button>
        </div>
      </div>
    </dialog>
  `,
  styles: `
    .to {
      /* The global reset zeroes margins: restore the native centring of a modal dialog. */
      position: fixed;
      inset: 0;
      margin: auto;
      height: fit-content;
      width: min(640px, calc(100% - 32px));
      max-width: none;
      max-height: calc(100dvh - 32px);
      padding: 0;
      border: none;
      border-radius: 28px;
      background: var(--surface);
      color: var(--ink);
      box-shadow: 0 40px 120px rgb(0 0 0 / 0.35);
      overflow: auto;
    }
    .to[open] {
      animation: to-in 260ms var(--ease-luxury, ease-out);
    }
    .to::backdrop {
      background: rgb(10 8 30 / 0.65);
      backdrop-filter: blur(6px);
    }
    @keyframes to-in {
      from { opacity: 0; transform: translateY(16px) scale(0.98); }
    }
    @media (prefers-reduced-motion: reduce) {
      .to[open] { animation: none; }
    }
    .to__panel {
      position: relative;
      padding: 40px 40px 32px;
    }
    .to__close {
      position: absolute;
      inset-block-start: 16px;
      inset-inline-end: 16px;
      display: grid;
      place-items: center;
      width: 40px;
      height: 40px;
      border: none;
      border-radius: 999px;
      background: var(--surface-2);
      color: var(--muted);
      cursor: pointer;
    }
    .to__close:hover { color: var(--ink); }
    .to__eyebrow { margin: 0 0 8px; }
    .to__title {
      margin: 0 0 24px;
      padding-inline-end: 40px;
      font-size: clamp(1.6rem, 4vw, 2.2rem);
      line-height: 1.15;
      font-weight: 800;
      letter-spacing: -0.02em;
    }
    .to__price {
      display: flex;
      flex-wrap: wrap;
      align-items: baseline;
      gap: 4px 10px;
      margin-bottom: 28px;
      padding: 20px 24px;
      border-radius: 20px;
      background: var(--primary-soft);
      border: 1px solid color-mix(in srgb, var(--primary) 30%, transparent);
    }
    .to__amount {
      font-size: clamp(2.6rem, 9vw, 3.6rem);
      line-height: 1;
      font-weight: 800;
      color: var(--primary);
      letter-spacing: -0.03em;
    }
    .to__per {
      font-size: 1.15rem;
      font-weight: 700;
    }
    .to__after {
      flex-basis: 100%;
      color: var(--muted);
      font-size: var(--text-small);
    }
    .to__steps {
      display: grid;
      gap: 18px;
      margin: 0 0 32px;
      padding: 0;
      list-style: none;
    }
    .to__steps li {
      display: flex;
      gap: 14px;
      align-items: flex-start;
    }
    .to__steps strong { display: block; margin-bottom: 2px; }
    .to__steps p {
      margin: 0;
      color: var(--muted);
      font-size: var(--text-small);
      line-height: 1.5;
    }
    .to__dot {
      flex: none;
      display: grid;
      place-items: center;
      width: 36px;
      height: 36px;
      border-radius: 999px;
      background: var(--surface-2);
      color: var(--ink);
    }
    .to__dot--free { background: var(--olive-soft); color: var(--olive); }
    .to__dot--pay { background: var(--primary-soft); color: var(--primary); }
    .to__actions {
      display: grid;
      gap: 12px;
      justify-items: center;
    }
    .to__actions [dpButton] {
      height: auto;
      min-height: 56px;
      padding-block: 12px;
      white-space: normal;
      text-align: center;
      line-height: 1.3;
    }
    .to__later {
      border: none;
      background: none;
      padding: 8px 12px;
      color: var(--muted);
      font: inherit;
      font-weight: 600;
      cursor: pointer;
    }
    .to__later:hover { color: var(--ink); }
    @media (max-width: 560px) {
      .to {
        width: 100%;
        max-height: 100dvh;
        height: 100dvh;
        border-radius: 0;
      }
      .to__panel { padding: 56px 20px 24px; }
    }
  `,
})
export class TrialOffer {
  protected readonly i18n = inject(I18nService);
  protected readonly p = inject(PlanService).params;
  private readonly router = inject(Router);
  private readonly doc = inject(DOCUMENT);
  private readonly dlg = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');

  open(): void {
    const d = this.dlg().nativeElement;
    if (d.open) return;
    this.doc.body.style.overflow = 'hidden';
    d.showModal();
  }

  close(): void {
    this.dlg().nativeElement.close();
  }

  protected accept(): void {
    this.close();
    void this.router.navigateByUrl('/register');
  }

  /** A click on the dimmed area (the dialog element itself, outside the panel) closes it. */
  protected onBackdrop(e: MouseEvent): void {
    if (e.target === this.dlg().nativeElement) this.close();
  }

  protected unlockScroll(): void {
    this.doc.body.style.overflow = '';
  }
}
