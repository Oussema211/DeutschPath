import { NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { AdminApi, type ContentStatus } from '../../core/api/apis';
import { toApiError } from '../../core/api/api-error';
import { I18nService } from '../../core/i18n/i18n.service';
import { Badge } from '../../design-system/badge/badge';
import { Button } from '../../design-system/button/button';
import { Icon } from '../../design-system/icon/icon';
import { ToastService } from '../../design-system/toast/toast';
import { createLoader } from '../../shared/loader';
import { PageState } from '../../shared/page-state';

type Adding =
  | { kind: 'course' }
  | { kind: 'level'; parent: string }
  | { kind: 'module'; parent: string }
  | { kind: 'lesson'; parent: string };

@Component({
  selector: 'dp-admin-curriculum',
  imports: [NgTemplateOutlet, RouterLink, Badge, Button, Icon, PageState],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../student/student.css', './admin.css'],
  templateUrl: './admin-curriculum.html',
})
export class AdminCurriculum {
  protected readonly i18n = inject(I18nService);
  private readonly api = inject(AdminApi);
  private readonly toast = inject(ToastService);

  protected readonly tree = createLoader(() => this.api.tree());
  protected readonly adding = signal<Adding | null>(null);
  protected readonly name = signal('');
  protected readonly extra = signal('');
  protected readonly busy = signal(false);
  protected readonly statuses: ContentStatus[] = ['DRAFT', 'PUBLISHED', 'ARCHIVED'];

  protected start(a: Adding): void {
    this.adding.set(a);
    this.name.set('');
    this.extra.set(a.kind === 'level' ? 'A2' : a.kind === 'lesson' ? '15' : '');
  }

  protected isAdding(kind: string, parent?: string): boolean {
    const a = this.adding();
    return !!a && a.kind === kind && (!parent || ('parent' in a && a.parent === parent));
  }

  protected save(): void {
    const a = this.adding();
    const title = this.name().trim();
    if (!a || !title || this.busy()) return;
    let call: Observable<unknown>;
    switch (a.kind) {
      case 'course':
        call = this.api.createCourse({ slug: this.extra().trim(), title });
        break;
      case 'level':
        call = this.api.createLevel(a.parent, { cefr: this.extra(), title });
        break;
      case 'module':
        call = this.api.createModule(a.parent, { title });
        break;
      case 'lesson':
        call = this.api.createLesson(a.parent, {
          title,
          estimatedMinutes: Number(this.extra()) || 15,
        });
        break;
    }
    this.busy.set(true);
    call.subscribe({
      next: () => {
        this.busy.set(false);
        this.adding.set(null);
        this.toast.success(this.i18n.t('admin.saved'));
        this.tree.reload();
      },
      error: (e: unknown) => this.fail(e),
    });
  }

  protected setStatus(
    kind: 'courses' | 'levels' | 'modules',
    id: string,
    title: string,
    status: string,
  ): void {
    this.api.updateNode(kind, id, { title, status: status as ContentStatus }).subscribe({
      next: () => {
        this.toast.success(this.i18n.t('admin.saved'));
        this.tree.reload();
      },
      error: (e: unknown) => this.fail(e),
    });
  }

  protected remove(kind: 'courses' | 'levels' | 'modules' | 'lessons', id: string): void {
    if (!confirm(this.i18n.t('admin.confirmDelete'))) return;
    this.api.deleteNode(kind, id).subscribe({
      next: () => {
        this.toast.success(this.i18n.t('admin.deleted'));
        this.tree.reload();
      },
      error: (e: unknown) => this.fail(e),
    });
  }

  protected tone(s: ContentStatus): 'success' | 'warning' | 'neutral' {
    return s === 'PUBLISHED' ? 'success' : s === 'DRAFT' ? 'warning' : 'neutral';
  }

  private fail(e: unknown): void {
    this.busy.set(false);
    const err = toApiError(e);
    this.toast.error(
      err.code === 'VALIDATION_FAILED' || err.status === 409
        ? err.message
        : this.i18n.t('error.genericBody'),
    );
  }
}
