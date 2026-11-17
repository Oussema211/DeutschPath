import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import type {
  AnswerPayload,
  AssessmentResult,
  AssessmentView,
  CourseDetail,
  CourseItem,
  Dashboard,
  Deck,
  Exercise,
  Feedback,
  LessonDetail,
  LessonProgressResponse,
  ModuleLessons,
  NotificationItem,
  Profile,
  ProgressView,
  Rating,
  RevisionSession,
  RevisionView,
  TutorConversation,
  TutorExchange,
  TutorMessage,
  TutorStatus,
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
}

@Injectable({ providedIn: 'root' })
export class VocabularyApi {
  private readonly http = inject(HttpClient);
  deck(): Observable<Deck> {
    return this.http.get<Deck>(`${API}/vocabulary`);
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
  status(): Observable<TutorStatus> {
    return this.http.get<TutorStatus>(`${API}/tutor/status`);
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
