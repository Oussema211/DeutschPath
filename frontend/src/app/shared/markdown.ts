import { Pipe, PipeTransform } from '@angular/core';
import { Marked } from 'marked';

const md = new Marked({ gfm: true, breaks: false, async: false });

/**
 * Renders teacher-authored lesson Markdown. The resulting HTML is bound with [innerHTML], which
 * Angular sanitizes (scripts, event handlers and javascript: URLs are stripped).
 */
@Pipe({ name: 'markdown' })
export class MarkdownPipe implements PipeTransform {
  transform(value: string | null | undefined): string {
    if (!value) return '';
    return md.parse(value) as string;
  }
}
