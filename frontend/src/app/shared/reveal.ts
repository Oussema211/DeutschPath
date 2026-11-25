import { DOCUMENT } from '@angular/common';
import { Directive, ElementRef, OnDestroy, OnInit, inject, input } from '@angular/core';

/**
 * Scroll-reveal: the element fades/slides in the first time it enters the viewport.
 *
 *   <section dpReveal>…</section>
 *   <li dpReveal [dpRevealDelay]="i * 80">…</li>
 *   <div dpReveal="scale">…</div>      (variants: '' | 'scale' | 'left' | 'right')
 *
 * Content is only hidden once JS runs and IntersectionObserver exists, so nothing stays invisible
 * if either is missing. Reduced-motion users see the content immediately (no transform).
 */
@Directive({
  selector: '[dpReveal]',
  host: { class: 'dp-reveal' },
})
export class Reveal implements OnInit, OnDestroy {
  readonly dpReveal = input<'' | 'scale' | 'left' | 'right'>('');
  readonly dpRevealDelay = input<number>(0);

  private readonly el = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
  private readonly doc = inject(DOCUMENT);
  private observer?: IntersectionObserver;

  ngOnInit(): void {
    const win = this.doc.defaultView;
    const reduced = win?.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false;
    if (!win || typeof win.IntersectionObserver !== 'function' || reduced) {
      this.el.classList.add('is-visible');
      return;
    }
    if (this.dpReveal()) this.el.classList.add(`dp-reveal--${this.dpReveal()}`);
    const delay = this.dpRevealDelay();
    if (delay) this.el.style.setProperty('--reveal-delay', `${delay}ms`);
    this.el.classList.add('is-armed');

    this.observer = new win.IntersectionObserver(
      (entries) => {
        for (const e of entries) {
          if (e.isIntersecting) {
            this.el.classList.add('is-visible');
            this.observer?.disconnect();
          }
        }
      },
      { rootMargin: '0px 0px -8% 0px', threshold: 0.12 },
    );
    this.observer.observe(this.el);
  }

  ngOnDestroy(): void {
    this.observer?.disconnect();
  }
}
