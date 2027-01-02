import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';
import type { LiveSession, LiveTurn } from '../voice/live-call';
import type {
  AnswerPayload,
  AssessmentResult,
  AssessmentView,
  CourseDetail,
  CourseItem,
  Dashboard,
  Deck,
  Exercise,
  ExerciseReview,
  Feedback,
  LessonDetail,
  LessonProgressResponse,
  LessonWord,
  ModuleLessons,
  NotificationItem,
  Profile,
  ProgressView,
  Rating,
  RevisionSession,
  RevisionView,
  SearchResults,
  StudyTime,
  TutorConversation,
  TutorExchange,
  TutorMessage,
  TutorStatus,
  LiveEnded,
  TutorStreamEvent,
  VocabStats,
} from './models';

const API = environment.apiBaseUrl;

export interface OnboardingRequest {
  learningGoal: string;
  dailyMinutes: number;
  startLevel: 'A0' | 'A1';
  targetLevel?: string | null;
  targetDate?: string | null;
}

export interface UpdateProfileRequest {
  displayName: string;
  uiLocale: 'fr' | 'ar' | 'en';
  derjaScript: 'ARABIC' | 'LATIN';
  learningGoal: string | null;
  dailyMinutes: number | null;
  targetLevel: string | null;
  targetDate: string | null;
}

@Injectable({ providedIn: 'root' })
export class ProfileApi {
  private readonly http = inject(HttpClient);
  get(): Observable<Profile> {
    return this.http.get<Profile>(`${API}/student/profile`);
  }
  update(body: UpdateProfileRequest): Observable<Profile> {
    return this.http.put<Profile>(`${API}/student/profile`, body);
  }
  /** All my personal data, as a JSON file. */
  exportData(): Observable<Blob> {
    return this.http.get(`${API}/student/export`, { responseType: 'blob' });
  }
  /** Password accounts confirm with the password, Google-only accounts with their email. */
  deleteAccount(confirm: { password?: string; email?: string }): Observable<void> {
    return this.http.post<void>(`${API}/auth/delete-account`, confirm);
  }
  onboarding(body: OnboardingRequest): Observable<Profile> {
    return this.http.post<Profile>(`${API}/student/onboarding`, body);
  }
}

@Injectable({ providedIn: 'root' })
export class CurriculumApi {
  private readonly http = inject(HttpClient);
  courses(): Observable<CourseItem[]> {
    return this.http.get<CourseItem[]>(`${API}/courses`);
  }
  course(id: string): Observable<CourseDetail> {
    return this.http.get<CourseDetail>(`${API}/courses/${encodeURIComponent(id)}`);
  }
  moduleLessons(id: string): Observable<ModuleLessons> {
    return this.http.get<ModuleLessons>(`${API}/modules/${encodeURIComponent(id)}/lessons`);
  }
  lesson(id: string): Observable<LessonDetail> {
    return this.http.get<LessonDetail>(`${API}/lessons/${encodeURIComponent(id)}`);
  }
  start(id: string): Observable<LessonProgressResponse> {
    return this.http.post<LessonProgressResponse>(
      `${API}/lessons/${encodeURIComponent(id)}/start`,
      {},
    );
  }
  complete(id: string): Observable<LessonProgressResponse> {
    return this.http.post<LessonProgressResponse>(
      `${API}/lessons/${encodeURIComponent(id)}/complete`,
      {},
    );
  }
}

@Injectable({ providedIn: 'root' })
export class ExerciseApi {
  private readonly http = inject(HttpClient);
  practice(lessonId: string): Observable<Exercise[]> {
    return this.http.get<Exercise[]>(`${API}/lessons/${encodeURIComponent(lessonId)}/exercises`);
  }
  /** Due questions from completed lessons, mixed. */
  review(limit = 15): Observable<ExerciseReview> {
    return this.http.get<ExerciseReview>(`${API}/exercises/review`, { params: { limit } });
  }
  submit(exerciseId: string, answer: AnswerPayload): Observable<Feedback> {
    return this.http.post<Feedback>(`${API}/exercises/${encodeURIComponent(exerciseId)}/submit`, {
      answer,
    });
  }
  assessment(id: string): Observable<AssessmentView> {
    return this.http.get<AssessmentView>(`${API}/assessments/${encodeURIComponent(id)}`);
  }
  submitAssessment(
    id: string,
    answers: { exerciseId: string; answer: AnswerPayload }[],
  ): Observable<AssessmentResult> {
    return this.http.post<AssessmentResult>(`${API}/assessments/${encodeURIComponent(id)}/submit`, {
      answers,
    });
  }
}

@Injectable({ providedIn: 'root' })
export class ProgressApi {
  private readonly http = inject(HttpClient);
  dashboard(): Observable<Dashboard> {
    return this.http.get<Dashboard>(`${API}/student/dashboard`);
  }
  progress(): Observable<ProgressView> {
    return this.http.get<ProgressView>(`${API}/student/progress`);
  }
  revision(): Observable<RevisionView> {
    return this.http.get<RevisionView>(`${API}/student/revision`);
  }
  studyTime(): Observable<StudyTime> {
    return this.http.get<StudyTime>(`${API}/student/study-time`);
  }
  recordStudyTime(seconds: number): Observable<StudyTime> {
    return this.http.post<StudyTime>(`${API}/student/study-time`, { seconds });
  }
  search(q: string): Observable<SearchResults> {
    return this.http.get<SearchResults>(`${API}/student/search`, { params: { q } });
  }
}

@Injectable({ providedIn: 'root' })
export class VocabularyApi {
  private readonly http = inject(HttpClient);
  deck(): Observable<Deck> {
    return this.http.get<Deck>(`${API}/vocabulary`);
  }
  lessonWords(lessonId: string): Observable<LessonWord[]> {
    return this.http.get<LessonWord[]>(`${API}/vocabulary/lessons/${encodeURIComponent(lessonId)}`);
  }
  due(limit = 20): Observable<Deck> {
    return this.http.get<Deck>(`${API}/vocabulary/due`, { params: { limit } });
  }
  review(
    itemId: string,
    rating: Rating,
    sessionId?: string,
  ): Observable<{ itemId: string; nextDueAt: string; intervalDays: number; stats: VocabStats }> {
    return this.http.post<{
      itemId: string;
      nextDueAt: string;
      intervalDays: number;
      stats: VocabStats;
    }>(`${API}/vocabulary/review`, { itemId, rating, sessionId });
  }
  startSession(): Observable<RevisionSession> {
    return this.http.post<RevisionSession>(`${API}/vocabulary/sessions`, {});
  }
  finishSession(id: string): Observable<RevisionSession> {
    return this.http.post<RevisionSession>(
      `${API}/vocabulary/sessions/${encodeURIComponent(id)}/finish`,
      {},
    );
  }
}

@Injectable({ providedIn: 'root' })
export class NotificationApi {
  private readonly http = inject(HttpClient);
  list(): Observable<{ items: NotificationItem[]; unread: number }> {
    return this.http.get<{ items: NotificationItem[]; unread: number }>(`${API}/notifications`);
  }
  read(id: string): Observable<void> {
    return this.http.post<void>(`${API}/notifications/${encodeURIComponent(id)}/read`, {});
  }
  readAll(): Observable<void> {
    return this.http.post<void>(`${API}/notifications/read-all`, {});
  }
}

@Injectable({ providedIn: 'root' })
export class TutorApi {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);

  /**
   * Streams the teacher's reply (NDJSON over fetch, since HttpClient buffers). Emits text deltas,
   * then the saved exchange. Non-2xx responses error with `{ status, code }` like ApiError; a 401
   * refreshes the session once. Unsubscribing aborts the request.
   */
  stream(
    id: string,
    content: string,
    voice = false,
    voiceLang: 'ar-TN' | 'fr-FR' | 'de-DE' | null = null,
  ): Observable<TutorStreamEvent> {
    return new Observable<TutorStreamEvent>((sub) => {
      const ctrl = new AbortController();
      const url = `${API}/tutor/conversations/${encodeURIComponent(id)}/messages/stream`;
      const call = (token: string | null) =>
        fetch(url, {
          method: 'POST',
          signal: ctrl.signal,
          credentials: 'same-origin',
          headers: {
            'Content-Type': 'application/json',
            Accept: 'application/x-ndjson',
            ...(token ? { Authorization: `Bearer ${token}` } : {}),
          },
          body: JSON.stringify({ content, voice, voiceLang: voice ? voiceLang : null }),
        });
      (async () => {
        let res = await call(this.auth.accessToken());
        if (res.status === 401) {
          const token = await new Promise<string | null>((resolve) =>
            this.auth.refresh().subscribe({ next: resolve, error: () => resolve(null) }),
          );
          if (!token) throw { status: 401, code: 'UNAUTHORIZED' };
          res = await call(token);
        }
        if (!res.ok || !res.body) {
          const problem = await res.json().catch(() => ({}));
          throw { status: res.status, code: problem?.code ?? 'HTTP_' + res.status, error: problem };
        }
        const reader = res.body.pipeThrough(new TextDecoderStream()).getReader();
        let buffer = '';
        for (;;) {
          const { value, done } = await reader.read();
          if (done) break;
          buffer += value;
          let nl: number;
          while ((nl = buffer.indexOf('\n')) >= 0) {
            const line = buffer.slice(0, nl).trim();
            buffer = buffer.slice(nl + 1);
            if (line) sub.next(JSON.parse(line) as TutorStreamEvent);
          }
        }
        if (buffer.trim()) sub.next(JSON.parse(buffer) as TutorStreamEvent);
        sub.complete();
      })().catch((e: unknown) => {
        if (!ctrl.signal.aborted) sub.error(e instanceof TypeError ? { status: 0, code: 'NETWORK' } : e);
      });
      return () => ctrl.abort();
    });
  }

  /** MP3 of a teacher sentence spoken by the server voice (only when status.voice is a provider). */
  speech(text: string): Observable<Blob> {
    return this.http.post(`${API}/tutor/speech`, { text }, { responseType: 'blob' });
  }

  status(): Observable<TutorStatus> {
    return this.http.get<TutorStatus>(`${API}/tutor/status`);
  }

  /** Starts a real-time voice call: a single-use token for the Gemini Live WebSocket. */
  startLive(body: {
    conversationId?: string | null;
    lessonId?: string | null;
    voiceLang?: string | null;
  }): Observable<LiveSession> {
    return this.http.post<LiveSession>(`${API}/tutor/live/sessions`, body);
  }

  /** Ends a call: settles the time used and saves the transcript into the conversation. */
  endLive(sessionId: string, body: { seconds: number; turns: LiveTurn[] }): Observable<LiveEnded> {
    return this.http.post<LiveEnded>(
      `${API}/tutor/live/sessions/${encodeURIComponent(sessionId)}/end`,
      body,
    );
  }
  conversations(): Observable<TutorConversation[]> {
    return this.http.get<TutorConversation[]>(`${API}/tutor/conversations`);
  }
  create(lessonId?: string | null): Observable<TutorConversation> {
    return this.http.post<TutorConversation>(
      `${API}/tutor/conversations`,
      lessonId ? { lessonId } : {},
    );
  }
  messages(id: string): Observable<TutorMessage[]> {
    return this.http.get<TutorMessage[]>(
      `${API}/tutor/conversations/${encodeURIComponent(id)}/messages`,
    );
  }
  send(id: string, content: string): Observable<TutorExchange> {
    return this.http.post<TutorExchange>(
      `${API}/tutor/conversations/${encodeURIComponent(id)}/messages`,
      { content },
    );
  }
  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${API}/tutor/conversations/${encodeURIComponent(id)}`);
  }
}

// ------------------------------------------------------------------ admin (staff only) -----
export type ContentStatus = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED';

export interface AdminLessonRef {
  id: string;
  title: string;
  position: number;
  status: ContentStatus;
  sample: boolean;
}
export interface AdminModuleRef {
  id: string;
  title: string;
  position: number;
  status: ContentStatus;
  lessons: AdminLessonRef[];
}
export interface AdminLevelRef {
  id: string;
  cefr: string;
  title: string;
  position: number;
  status: ContentStatus;
  modules: AdminModuleRef[];
}
export interface AdminCourseTree {
  id: string;
  slug: string;
  title: string;
  description: string | null;
  status: ContentStatus;
  sample: boolean;
  levels: AdminLevelRef[];
}
export interface AdminLessonEditor {
  id: string;
  moduleId: string;
  moduleTitle: string;
  cefr: string;
  slug: string;
  title: string;
  summary: string | null;
  explanation: string | null;
  estimatedMinutes: number;
  status: ContentStatus;
  completionRule: 'ASSESSMENT_PASSED' | 'EXERCISES_ATTEMPTED' | 'MANUAL';
  sample: boolean;
  prerequisiteIds: string[];
  objectives: { id: string; code: string; description: string; skill: string }[];
  examples: {
    german: string;
    translationFr: string | null;
    translationAr: string | null;
    note: string | null;
  }[];
  resources: {
    id: string;
    type: string;
    title: string;
    url: string;
    provider: string | null;
    durationSeconds: number | null;
    transcript: string | null;
  }[];
}
export interface AdminOption {
  id?: string;
  label: string;
  correct: boolean;
  side?: 'LEFT' | 'RIGHT' | null;
  matchKey?: string | null;
}
export interface AdminExercise {
  id: string;
  target: 'PRACTICE' | 'ASSESSMENT';
  type: string;
  prompt: string;
  instructions: string | null;
  skill: string;
  objectiveId: string | null;
  errorTag: string | null;
  explanation: string | null;
  points: number;
  position: number;
  options: AdminOption[];
  config: Record<string, unknown>;
  hasAnswers: boolean;
}
export interface AdminLessonExercises {
  practice: AdminExercise[];
  assessment: {
    id: string;
    title: string;
    passingScore: number;
    maxAttempts: number | null;
  } | null;
  assessmentExercises: AdminExercise[];
}
export interface AdminStudentRow {
  id: string;
  email: string;
  displayName: string;
  createdAt: string;
  lastLoginAt: string | null;
  enabled: boolean;
}

@Injectable({ providedIn: 'root' })
export class AdminApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${API}/admin`;

  tree(): Observable<AdminCourseTree[]> {
    return this.http.get<AdminCourseTree[]>(`${this.base}/courses`);
  }
  createCourse(body: {
    slug: string;
    title: string;
    description?: string;
  }): Observable<{ id: string }> {
    return this.http.post<{ id: string }>(`${this.base}/courses`, body);
  }
  updateNode(
    kind: 'courses' | 'levels' | 'modules',
    id: string,
    body: { title: string; description?: string | null; status: ContentStatus },
  ): Observable<void> {
    return this.http.put<void>(`${this.base}/${kind}/${encodeURIComponent(id)}`, body);
  }
  createLevel(courseId: string, body: { cefr: string; title: string }): Observable<{ id: string }> {
    return this.http.post<{ id: string }>(
      `${this.base}/courses/${encodeURIComponent(courseId)}/levels`,
      body,
    );
  }
  createModule(levelId: string, body: { title: string }): Observable<{ id: string }> {
    return this.http.post<{ id: string }>(
      `${this.base}/levels/${encodeURIComponent(levelId)}/modules`,
      body,
    );
  }
  createLesson(
    moduleId: string,
    body: { title: string; estimatedMinutes: number },
  ): Observable<{ id: string }> {
    return this.http.post<{ id: string }>(
      `${this.base}/modules/${encodeURIComponent(moduleId)}/lessons`,
      body,
    );
  }
  lesson(id: string): Observable<AdminLessonEditor> {
    return this.http.get<AdminLessonEditor>(`${this.base}/lessons/${encodeURIComponent(id)}`);
  }
  updateLesson(id: string, body: unknown): Observable<AdminLessonEditor> {
    return this.http.put<AdminLessonEditor>(`${this.base}/lessons/${encodeURIComponent(id)}`, body);
  }
  replace(
    id: string,
    part: 'objectives' | 'examples' | 'resources',
    items: unknown[],
  ): Observable<AdminLessonEditor> {
    return this.http.put<AdminLessonEditor>(
      `${this.base}/lessons/${encodeURIComponent(id)}/${part}`,
      { items },
    );
  }
  exercises(lessonId: string): Observable<AdminLessonExercises> {
    return this.http.get<AdminLessonExercises>(
      `${this.base}/lessons/${encodeURIComponent(lessonId)}/exercises`,
    );
  }
  createExercise(lessonId: string, body: unknown): Observable<AdminExercise> {
    return this.http.post<AdminExercise>(
      `${this.base}/lessons/${encodeURIComponent(lessonId)}/exercises`,
      body,
    );
  }
  /** Draft content only: the server answers 409 CONTENT_IN_USE otherwise (archive instead). */
  deleteNode(kind: 'courses' | 'levels' | 'modules' | 'lessons', id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${kind}/${encodeURIComponent(id)}`);
  }
  deleteExercise(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/exercises/${encodeURIComponent(id)}`);
  }
  saveAssessment(
    lessonId: string,
    body: { title: string; passingScore: number; maxAttempts: number | null },
  ): Observable<unknown> {
    return this.http.put(`${this.base}/lessons/${encodeURIComponent(lessonId)}/assessment`, body);
  }
  students(
    q: string,
    page = 0,
  ): Observable<{ items: AdminStudentRow[]; total: number; page: number; size: number }> {
    return this.http.get<{ items: AdminStudentRow[]; total: number; page: number; size: number }>(
      `${this.base}/students`,
      { params: { q, page } },
    );
  }
  student(
    id: string,
  ): Observable<{
    id: string;
    email: string;
    displayName: string;
    onboardingCompleted: boolean;
    progress: ProgressView;
  }> {
    return this.http.get<{
      id: string;
      email: string;
      displayName: string;
      onboardingCompleted: boolean;
      progress: ProgressView;
    }>(`${this.base}/students/${encodeURIComponent(id)}`);
  }
}
