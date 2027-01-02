import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import type { Cefr, ExplainLang, SpeakingFeedback, WritingFeedback } from './ai-models';

export type ExamSkill = 'LESEN' | 'HOEREN' | 'SCHREIBEN' | 'SPRECHEN';
export type SittingState = 'RUNNING' | 'GRADING' | 'DONE';

export interface ExamModuleSummary {
  skill: ExamSkill;
  minutes: number;
  parts: number;
  sittings: number;
  /** Empty fields are left out of every answer of the API. */
  best?: number;
  bestSelfAssessed: boolean;
  /** The open sitting, else the last one. */
  sittingId?: string;
  state?: SittingState;
}

export interface MockExamSummary {
  slug: string;
  cefr: Cefr;
  title: Record<'fr' | 'en' | 'ar', string>;
  modules: ExamModuleSummary[];
  passed: boolean;
}

export interface ExamOption {
  key: string;
  text: string;
}

export interface ExamBlock {
  title: string;
  /** Reading text; the transcript of a clip only after the sitting. */
  text?: string;
  audio?: string;
}

export interface ExamQuestion {
  question: string;
  block: number;
  options?: ExamOption[];
  /** Only after the sitting. */
  answer?: string;
  evidence?: string;
}

export interface ExamPart {
  title: string;
  instructions: string;
  options?: ExamOption[];
  blocks?: ExamBlock[];
  questions?: ExamQuestion[];
  plays?: number;
  points?: number;
  words?: number;
  seconds?: number;
  model?: string[];
}

export interface ExamEvaluation {
  by: 'AI' | 'SELF' | 'NONE';
  percent: number;
  scores?: number[];
  writing?: WritingFeedback;
  speaking?: SpeakingFeedback;
}

export interface ExamSitting {
  id: string;
  exam: string;
  cefr: Cefr;
  title: Record<'fr' | 'en' | 'ar', string>;
  skill: ExamSkill;
  state: SittingState;
  minutes: number;
  secondsLeft?: number;
  score?: number;
  passed: boolean;
  passPercent: number;
  selfAssessed: boolean;
  correct?: number;
  questions?: number;
  parts: ExamPart[];
  answers: Record<string, string>;
  evaluations: Record<string, ExamEvaluation>;
}

export interface ExamSpeakingResult {
  audioQuality: SpeakingFeedback['audioQuality'];
  comment?: string;
  sitting: ExamSitting;
}

const API = `${environment.apiBaseUrl}/mock-exams`;

@Injectable({ providedIn: 'root' })
export class MockExamApi {
  private readonly http = inject(HttpClient);

  list(): Observable<MockExamSummary[]> {
    return this.http.get<MockExamSummary[]>(API);
  }

  start(slug: string, skill: ExamSkill): Observable<ExamSitting> {
    return this.http.post<ExamSitting>(`${API}/${encodeURIComponent(slug)}/${skill}/start`, {});
  }

  get(id: string): Observable<ExamSitting> {
    return this.http.get<ExamSitting>(this.url(id));
  }

  save(id: string, answers: Record<string, string>): Observable<void> {
    return this.http.put<void>(`${this.url(id)}/answers`, { answers });
  }

  submit(id: string, answers: Record<string, string>): Observable<ExamSitting> {
    return this.http.post<ExamSitting>(`${this.url(id)}/submit`, { answers });
  }

  gradeWriting(id: string, part: number, explainIn: ExplainLang): Observable<ExamSitting> {
    return this.http.post<ExamSitting>(`${this.url(id)}/parts/${part}/writing`, {}, { params: { explainIn } });
  }

  /** The recording is analysed and never stored. */
  gradeSpeaking(id: string, part: number, wav: Blob, explainIn: ExplainLang): Observable<ExamSpeakingResult> {
    return this.http.post<ExamSpeakingResult>(`${this.url(id)}/parts/${part}/speaking`, wav, {
      params: { explainIn },
      headers: { 'Content-Type': 'audio/wav' },
    });
  }

  model(id: string, part: number): Observable<string[]> {
    return this.http.get<string[]>(`${this.url(id)}/parts/${part}/model`);
  }

  gradeMyself(id: string, part: number, scores: number[]): Observable<ExamSitting> {
    return this.http.post<ExamSitting>(`${this.url(id)}/parts/${part}/self`, { scores });
  }

  private url(id: string): string {
    return `${API}/sittings/${encodeURIComponent(id)}`;
  }
}
