import { Component, signal, type Type } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AppShell, type NavItem } from './app-shell/app-shell';
import { Button } from './button/button';
import { parseSegments } from './chat-message/chat-message';
import { Field, FieldInput } from './field/field';
import { LessonRow } from './lesson-row/lesson-row';
import { ProgressBar, ProgressRing } from './progress/progress';
import { Segmented } from './segmented/segmented';
import { Switch } from './switch/switch';

function render<T>(component: Type<T>) {
  TestBed.configureTestingModule({ providers: [provideRouter([])] });
  const fixture = TestBed.createComponent(component);
  fixture.detectChanges();
  return { fixture, el: fixture.nativeElement as HTMLElement };
}

describe('Button', () => {
  @Component({
    imports: [Button],
    template: `
      <button dpButton id="b1">Continuer</button>
      <button dpButton id="b2" icon="volume" [iconOnly]="true">Écouter</button>
      <button dpButton id="b3" [loading]="true">Envoyer</button>
      <a dpButton id="a1" href="/x" [disabled]="true">Lien</a>
    `,
  })
  class Host {}

  it('projects the label into the rendered button', () => {
    const { el } = render(Host);
    expect(el.querySelector('#b1')!.textContent).toContain('Continuer');
  });

  it('keeps icon-only labels for screen readers', () => {
    const { el } = render(Host);
    expect(el.querySelector('#b2 .dp-sr-only')!.textContent).toContain('Écouter');
  });

  it('disables and marks busy while loading', () => {
    const { el } = render(Host);
    const b = el.querySelector<HTMLButtonElement>('#b3')!;
    expect(b.disabled).toBe(true);
    expect(b.getAttribute('aria-busy')).toBe('true');
  });

  it('prevents navigation on a disabled link', () => {
    const { el } = render(Host);
    const a = el.querySelector<HTMLAnchorElement>('#a1')!;
    expect(a.getAttribute('aria-disabled')).toBe('true');
    const event = new MouseEvent('click', { cancelable: true, bubbles: true });
    a.dispatchEvent(event);
    expect(event.defaultPrevented).toBe(true);
  });
});

describe('Progress', () => {
  @Component({
    imports: [ProgressRing, ProgressBar],
    template: `
      <dp-progress-ring [value]="value()" label="Objectif" />
      <dp-progress-bar [value]="value()" [max]="max()" label="Module" />
    `,
  })
  class Host {
    value = signal(150);
    max = signal(0);
  }

  it('exposes ARIA progress values', () => {
    const { el } = render(Host);
    const ring = el.querySelector('dp-progress-ring')!;
    expect(ring.getAttribute('role')).toBe('progressbar');
    expect(ring.getAttribute('aria-label')).toBe('Objectif');
  });

  it('clamps out-of-range values and survives max = 0', () => {
    const { el } = render(Host);
    const ringBar = el.querySelector<SVGCircleElement>('.dp-ring__bar')!;
    expect(parseFloat(ringBar.style.strokeDashoffset)).toBeCloseTo(0, 5); // 150% → full ring
    const fill = el.querySelector<HTMLElement>('.dp-bar__fill')!;
    expect(fill.style.transform).toBe('scaleX(0)'); // max 0 → empty, not NaN
  });
});

describe('parseSegments (AI teacher bidi contract)', () => {
  it('splits German ⟦…⟧ spans from Derja text', () => {
    expect(parseSegments('الفعل ⟦aufstehen⟧ ينقسم', 'ar')).toEqual([
      { lang: 'ar', text: 'الفعل ' },
      { lang: 'de', text: 'aufstehen' },
      { lang: 'ar', text: ' ينقسم' },
    ]);
  });

  it('handles text without markers and adjacent markers', () => {
    expect(parseSegments('Bonjour', 'fr')).toEqual([{ lang: 'fr', text: 'Bonjour' }]);
    expect(parseSegments('⟦der⟧⟦Tisch⟧', 'ar')).toEqual([
      { lang: 'de', text: 'der' },
      { lang: 'de', text: 'Tisch' },
    ]);
  });
});

describe('LessonRow', () => {
  @Component({
    imports: [LessonRow],
    template: `
      <dp-lesson-row
        id="open"
        title="Uhrzeit"
        state="available"
        [durationMin]="16"
        route="/lesson/1"
      />
      <dp-lesson-row
        id="locked"
        title="Termine"
        state="locked"
        [durationMin]="22"
        route="/lesson/2"
      />
    `,
  })
  class Host {}

  it('renders a link for open lessons and no link for locked ones', () => {
    const { el } = render(Host);
    expect(el.querySelector('#open a')?.getAttribute('href')).toBe('/lesson/1');
    expect(el.querySelector('#locked a')).toBeNull();
    expect(el.querySelector('#locked [aria-disabled="true"]')).not.toBeNull();
  });
});

describe('Field', () => {
  @Component({
    imports: [Field, FieldInput],
    template: `
      <dp-field label="E-mail" hint="Ton adresse" [error]="error()">
        <input dpInput type="email" />
      </dp-field>
    `,
  })
  class Host {
    error = signal<string | null>(null);
  }

  it('links label, hint and error to the control', () => {
    const { fixture, el } = render(Host);
    const input = el.querySelector('input')!;
    const label = el.querySelector('label')!;
    expect(label.getAttribute('for')).toBe(input.id);
    expect(input.getAttribute('aria-describedby')).toBe(el.querySelector('.dp-field__hint')!.id);
    expect(input.getAttribute('aria-invalid')).toBeNull();

    fixture.componentInstance.error.set('Adresse invalide');
    fixture.detectChanges();
    const error = el.querySelector('.dp-field__error')!;
    expect(input.getAttribute('aria-invalid')).toBe('true');
    expect(input.getAttribute('aria-describedby')).toBe(error.id);
    expect(error.textContent).toContain('Adresse invalide');
  });
});

describe('Segmented & Switch', () => {
  @Component({
    imports: [Segmented, Switch],
    template: `
      <dp-segmented label="Vitesse" [options]="opts" [(value)]="speed" />
      <dp-switch [(checked)]="on">Rappel</dp-switch>
    `,
  })
  class Host {
    opts = [
      { value: 'slow', label: 'Lente' },
      { value: 'normal', label: 'Normale' },
    ];
    speed = signal('slow');
    on = signal(false);
  }

  it('moves selection with arrow keys (radiogroup pattern)', () => {
    const { fixture, el } = render(Host);
    const group = el.querySelector('dp-segmented')!;
    group.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true }));
    fixture.detectChanges();
    expect(fixture.componentInstance.speed()).toBe('normal');
    expect(el.querySelectorAll('[role="radio"]')[1].getAttribute('aria-checked')).toBe('true');
  });

  it('toggles the switch and exposes an accessible name', () => {
    const { fixture, el } = render(Host);
    const sw = el.querySelector<HTMLButtonElement>('[role="switch"]')!;
    const labelId = sw.getAttribute('aria-labelledby')!;
    expect(el.querySelector(`#${labelId}`)!.textContent).toContain('Rappel');
    sw.click();
    fixture.detectChanges();
    expect(fixture.componentInstance.on()).toBe(true);
    expect(sw.getAttribute('aria-checked')).toBe('true');
  });
});

describe('AppShell', () => {
  @Component({
    imports: [AppShell],
    template: `<dp-app-shell [navItems]="nav"><p id="content">Page</p></dp-app-shell>`,
  })
  class Host {
    nav: NavItem[] = [
      { route: '/a', labelKey: 'nav.today', icon: 'home' },
      { route: '/b', labelKey: 'nav.path', icon: 'map' },
    ];
  }

  it('renders every nav item as a real link in both sidebar and tab bar', () => {
    const { el } = render(Host);
    const sidebar = [...el.querySelectorAll('.dp-sidebar a.dp-navlink')].map((a) =>
      a.getAttribute('href'),
    );
    const tabs = [...el.querySelectorAll('.dp-tabbar a')].map((a) => a.getAttribute('href'));
    expect(sidebar).toEqual(['/a', '/b']);
    expect(tabs).toEqual(['/a', '/b']);
    expect(el.querySelector('#dp-main #content')).not.toBeNull();
    expect(el.querySelector('a.dp-skip')?.getAttribute('href')).toBe('#dp-main');
  });
});
