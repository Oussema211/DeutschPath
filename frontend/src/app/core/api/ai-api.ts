import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import type {
  AiStatus,
  ExplainLang,
  PlacementOverview,
  PlacementProgress,
  PlacementResult,
  PracticeAnswer,
  PracticeResult,
  PracticeSet,
  PracticeSkill,
  PracticeTopics,
  SpeakingFeedback,
  SpeakingTask,
  WritingSubmission,
  WritingSummary,
} from './ai-models';

const API = environment.apiBaseUrl;

/** AI learning features. Every AI call runs on the server; the browser never sees a provider key. */
@Injectable({ providedIn: 'root' })
export class AiApi {
  private readonly http = inject(HttpClient);

  status(): Observable<AiStatus> {
    return this.http.get<AiStatus>(`${API}/ai/status`);
  }

  correctWriting(body: { text: string; task?: string | null; explainIn?: ExplainLang | null }): Observable<WritingSubmission> {
    return this.http.post<WritingSubmission>(`${API}/ai/writing`, body);
  }

  writingHistory(): Observable<WritingSummary[]> {
    return this.http.get<WritingSummary[]>(`${API}/ai/writing`);
  }

  writingSubmission(id: string): Observable<WritingSubmission> {
    return this.http.get<WritingSubmission>(`${API}/ai/writing/${encodeURIComponent(id)}`);
  }

  deleteWriting(id: string): Observable<void> {
    return this.http.delete<void>(`${API}/ai/writing/${encodeURIComponent(id)}`);
  }

  speakingTasks(): Observable<SpeakingTask[]> {
    return this.http.get<SpeakingTask[]>(`${API}/ai/speaking/tasks`);
  }

  /** The recording is sent as a raw 16-bit PCM WAV body; the server analyses it and never stores it. */
  speakingFeedback(taskId: string, wav: Blob, explainIn?: ExplainLang | null): Observable<SpeakingFeedback> {
    const params: Record<string, string> = { taskId };
    if (explainIn) params['explainIn'] = explainIn;
    return this.http.post<SpeakingFeedback>(`${API}/ai/speaking/feedback`, wav, {
      params,
      headers: { 'Content-Type': 'audio/wav' },
    });
  }

  practiceTopics(): Observable<PracticeTopics> {
    return this.http.get<PracticeTopics>(`${API}/ai/practice/topics`);
  }

  practiceSet(body: { skill: PracticeSkill; topic?: string | null; explainIn?: ExplainLang | null }): Observable<PracticeSet> {
    return this.http.post<PracticeSet>(`${API}/ai/practice/sets`, body);
  }

  submitPractice(id: string, answers: PracticeAnswer[]): Observable<PracticeResult> {
    return this.http.post<PracticeResult>(`${API}/ai/practice/sets/${encodeURIComponent(id)}/submit`, { answers });
  }

  reportPractice(id: string): Observable<void> {
    return this.http.post<void>(`${API}/ai/practice/sets/${encodeURIComponent(id)}/report`, {});
  }
}

@Injectable({ providedIn: 'root' })
export class PlacementApi {
  private readonly http = inject(HttpClient);

  overview(): Observable<PlacementOverview> {
    return this.http.get<PlacementOverview>(`${API}/placement`);
  }

  start(): Observable<PlacementProgress> {
    return this.http.post<PlacementProgress>(`${API}/placement/start`, {});
  }

  /** `choice` null = "I don't know". */
  answer(itemId: string, choice: number | null): Observable<PlacementProgress> {
    return this.http.post<PlacementProgress>(`${API}/placement/answer`, { itemId, choice });
  }

  writing(text: string, explainIn?: ExplainLang | null): Observable<PlacementResult> {
    return this.http.post<PlacementResult>(`${API}/placement/writing`, { text, explainIn });
  }

  finish(): Observable<PlacementResult> {
    return this.http.post<PlacementResult>(`${API}/placement/finish`, {});
  }
}
