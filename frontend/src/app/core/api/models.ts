/** TypeScript mirrors of the backend DTOs (see /api/docs for the OpenAPI contract). */

export type Role = 'STUDENT' | 'TEACHER' | 'ADMIN';
export type LessonState = 'LOCKED' | 'AVAILABLE' | 'IN_PROGRESS' | 'COMPLETED';
export type Cefr = 'A0' | 'A1' | 'A2' | 'B1' | 'B2';

export interface SessionUser {
  id: string;
  email: string;
  displayName: string;
  roles: Role[];
  onboardingCompleted: boolean;
  emailVerified: boolean;
  /** False for Google-only accounts until a password is set. */
  hasPassword: boolean;
  googleLinked: boolean;
  /** Account language (interface, lessons, AI teacher, emails). */
  uiLocale?: 'fr' | 'ar' | 'en';
}

/** Public sign-in options served by GET /api/auth/config. */
export interface AuthConfig {
  googleClientId: string | null;
  emailDelivery: boolean;
  /** Contact address for the legal pages, when configured. */
  supportEmail?: string | null;
  supportPhone?: string | null;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: 'Bearer';
  expiresAt: string;
  user: SessionUser;
}

export interface Profile {
  id: string;
  email: string;
  displayName: string;
  uiLocale: 'fr' | 'ar' | 'en';
  derjaScript: 'ARABIC' | 'LATIN';
  learningGoal: string | null;
  dailyMinutes: number | null;
  targetLevel: string | null;
  targetDate: string | null;
  currentCourseId: string | null;
  currentLevelId: string | null;
  onboardingCompleted: boolean;
  roles: Role[];
}

export interface StudyTime {
  todaySeconds: number;
  /** 0 when the student has no daily goal. */
  goalMinutes: number;
  weekSeconds: number;
  totalSeconds: number;
  /** Last 7 days, oldest first. */
  week: { date: string; seconds: number }[];
}

export interface SearchResults {
  lessons: {
    id: string;
    title: string;
    moduleTitle: string;
    cefr: Cefr;
    estimatedMinutes: number;
    state: LessonState;
  }[];
  words: {
    id: string;
    german: string;
    article?: 'der' | 'die' | 'das';
    translationFr?: string;
    translationAr?: string;
    translationEn?: string;
    cefr: Cefr;
    lessonId: string;
    lessonLocked: boolean;
  }[];
}

export interface Counts {
  completed: number;
  total: number;
}

export interface LevelItem {
  id: string;
  cefr: Cefr;
  title: string;
  description: string | null;
  position: number;
  lessons: Counts;
}

export interface ModuleItem {
  id: string;
  slug: string;
  title: string;
  description: string | null;
  position: number;
  level: { id: string; cefr: Cefr; title: string };
  lessons: Counts;
  state: LessonState;
  estimatedMinutes: number;
}

export interface CourseItem {
  id: string;
  slug: string;
  title: string;
  description: string | null;
  sample: boolean;
  levels: LevelItem[];
  lessons: Counts;
}

export interface CourseDetail extends CourseItem {
  modules: ModuleItem[];
  nextLessonId: string | null;
}

export interface LessonItem {
  id: string;
  slug: string;
  title: string;
  summary: string | null;
  estimatedMinutes: number;
  position: number;
  state: LessonState;
  bestScore: number | null;
  next: boolean;
  sample: boolean;
  kind?: 'LESSON' | 'EXAM';
}

export interface ModuleLessons {
  courseId: string;
  module: ModuleItem;
  lessons: LessonItem[];
}

export interface Objective {
  id: string;
  code: string;
  description: string;
  skill: string;
}

export interface Resource {
  id: string;
  type: 'VIDEO' | 'AUDIO' | 'IMAGE' | 'DOCUMENT' | 'LINK';
  title: string;
  url: string;
  provider: string | null;
  durationSeconds: number | null;
  transcript: string | null;
}

export interface Example {
  german: string;
  translationFr: string | null;
  translationAr: string | null;
  translationEn?: string | null;
  note: string | null;
}

export interface AssessmentSummary {
  id: string;
  title: string;
  passingScore: number;
  questionCount: number;
  maxAttempts: number | null;
  attemptsUsed: number;
  bestScore: number | null;
  passed: boolean;
}

export interface ActivitySummary {
  practiceExerciseCount: number;
  practiceExercisesAttempted: number;
  assessment: AssessmentSummary | null;
}

export interface Neighbor {
  id: string;
  title: string;
  state: LessonState;
}

export interface LessonDetail {
  id: string;
  slug: string;
  title: string;
  summary: string | null;
  estimatedMinutes: number;
  state: LessonState;
  locked: boolean;
  sample: boolean;
  completionRule: 'ASSESSMENT_PASSED' | 'EXERCISES_ATTEMPTED' | 'MANUAL';
  courseId: string;
  courseTitle: string;
  module: ModuleItem;
  prerequisites: { id: string; title: string; completed: boolean }[];
  explanation?: string;
  objectives?: Objective[];
  examples?: Example[];
  resources?: Resource[];
  activities?: ActivitySummary;
  previous?: Neighbor;
  next?: Neighbor;
  /** Trial over and no active payment: content withheld until the subscription is renewed. */
  subscriptionRequired?: boolean;
  kind?: 'LESSON' | 'EXAM';
}

export type ExerciseType =
  | 'MULTIPLE_CHOICE'
  | 'TRUE_FALSE'
  | 'FILL_BLANK'
  | 'SENTENCE_ORDER'
  | 'MATCHING'
  | 'TRANSLATION'
  | 'SHORT_ANSWER';

export interface ExerciseOption {
  id: string;
  label: string;
  side: 'LEFT' | 'RIGHT' | null;
}

/** Listening clip or reading text shared by several questions. */
export interface Passage {
  id: string;
  kind: 'LISTENING' | 'READING';
  title: string;
  /** Null for a listening clip inside a check (no transcript before submitting). */
  text: string | null;
  audioUrl: string | null;
}

/** A word taught by a lesson. */
export interface LessonWord {
  id: string;
  german: string;
  article: 'der' | 'die' | 'das' | null;
  plural: string | null;
  partOfSpeech: string;
  translationFr: string;
  translationAr: string | null;
  translationEn: string | null;
  exampleDe: string | null;
  exampleTranslation: string | null;
}

export interface Exercise {
  id: string;
  type: ExerciseType;
  prompt: string;
  instructions: string | null;
  skill: string;
  points: number;
  position: number;
  objectiveId: string | null;
  options: ExerciseOption[];
  blankCount: number | null;
  lastAnswer: { result: AnswerResult; answeredAt: string } | null;
  passage?: Passage | null;
}

export type AnswerResult = 'CORRECT' | 'INCORRECT' | 'PARTIAL' | 'PENDING_REVIEW';

export interface AnswerPayload {
  optionIds?: string[];
  blanks?: string[];
  text?: string;
  order?: string[];
  pairs?: { left: string; right: string }[];
}

export interface Feedback {
  exerciseId: string;
  result: AnswerResult;
  score: number;
  correct: boolean;
  correctAnswer: string | null;
  explanation: string | null;
  evaluatorFeedback: string | null;
  objective: { id: string; description: string } | null;
}

export interface AssessmentView {
  id: string;
  lessonId: string;
  title: string;
  passingScore: number;
  maxAttempts: number | null;
  attemptsUsed: number;
  bestScore: number | null;
  passed: boolean;
  canAttempt: boolean;
  exercises: Exercise[];
}

export interface AssessmentResult {
  attemptId: string;
  scorePercent: number;
  passingScore: number;
  passed: boolean;
  pendingReview: boolean;
  lessonCompleted: boolean;
  attemptsUsed: number;
  maxAttempts: number | null;
  feedback: Feedback[];
}

export interface LessonProgressResponse {
  lessonId: string;
  status: 'IN_PROGRESS' | 'COMPLETED';
  bestScore: number | null;
  startedAt: string;
  completedAt: string | null;
}

export interface SkillScore {
  skill: string;
  score: number;
  attempts: number;
  correct: number;
}

export interface VocabStats {
  total: number;
  due: number;
  learned: number;
  nextDueAt: string | null;
}

export interface WeakArea {
  tag: string;
  label: string;
  occurrences: number;
  lastSeenAt: string;
  objective: string | null;
  lessonId: string | null;
  lessonTitle: string | null;
}

export interface ActivityItem {
  type: string;
  title: string;
  at: string;
  score: number | null;
  lessonId: string | null;
}

export interface Achievement {
  code: string;
  title: string;
  unlockedAt: string;
}

export interface Dashboard {
  displayName: string;
  onboardingCompleted: boolean;
  course: { id: string; title: string; sample: boolean } | null;
  currentLevel: { id: string; cefr: Cefr; title: string } | null;
  overall: { completed: number; total: number; percent: number };
  nextLesson: {
    id: string;
    title: string;
    summary: string | null;
    estimatedMinutes: number;
    state: LessonState;
    moduleTitle: string;
    cefr: Cefr;
    reason: 'START' | 'IN_PROGRESS' | 'NEXT_IN_PATH';
  } | null;
  currentModule: { id: string; title: string; cefr: Cefr; completed: number; total: number } | null;
  weakAreas: WeakArea[];
  skills: SkillScore[];
  vocabulary: VocabStats;
  recentActivity: ActivityItem[];
  streakDays: number;
  dailyGoalMinutes: number;
  achievements: Achievement[];
  unreadNotifications: number;
}

export interface ProgressView {
  course: { id: string; title: string; sample: boolean } | null;
  overall: { completed: number; total: number; percent: number };
  levels: { cefr: Cefr; title: string; completed: number; total: number }[];
  completedLessons: {
    id: string;
    title: string;
    cefr: Cefr;
    bestScore: number | null;
    completedAt: string;
  }[];
  skills: SkillScore[];
  objectives: { mastered: number; total: number };
  weakAreas: WeakArea[];
  assessments: ActivityItem[];
  vocabulary: VocabStats;
  activeDays: string[];
  streakDays: number;
  achievements: Achievement[];
}

export interface RevisionSession {
  id: string;
  type: string;
  startedAt: string;
  completedAt: string | null;
  itemsReviewed: number;
  itemsCorrect: number;
}

export interface RevisionView {
  vocabulary: VocabStats;
  weakAreas: WeakArea[];
  lessonsToReview: {
    id: string;
    title: string;
    bestScore: number | null;
    reason: 'LOW_SCORE' | 'NOT_SEEN_RECENTLY';
  }[];
  recentSessions: RevisionSession[];
}

export interface VocabCard {
  itemId: string;
  german: string;
  article: 'der' | 'die' | 'das' | null;
  plural: string | null;
  partOfSpeech: string;
  translationFr: string;
  translationAr: string | null;
  translationEn?: string | null;
  exampleDe: string | null;
  exampleTranslation: string | null;
  audioUrl: string | null;
  cefrLevel: string;
  sample: boolean;
  dueAt: string;
  intervalDays: number;
  reviewCount: number;
  learned: boolean;
}

export interface Deck {
  items: VocabCard[];
  stats: VocabStats;
}

export type Rating = 'AGAIN' | 'HARD' | 'GOOD' | 'EASY';

export interface NotificationItem {
  id: string;
  type: string;
  title: string;
  body: string | null;
  link: string | null;
  createdAt: string;
  read: boolean;
}

export interface TutorStatus {
  available: boolean;
  model: string | null;
  dailyMessageLimit: number;
  messagesUsedToday: number;
  remainingToday: number;
  /** How replies are spoken: a server voice provider, or the browser's built-in voices. */
  voice?: 'gemini' | 'elevenlabs' | 'openai' | 'browser';
  /** Real-time voice calls (Gemini Live). */
  live?: LiveStatus;
}

export interface LiveStatus {
  available: boolean;
  model: string;
  dailySeconds: number;
  secondsLeftToday: number;
  maxSessionSeconds: number;
}

export interface LiveEnded {
  usedSeconds: number;
  secondsLeftToday: number;
  savedTurns: number;
}

/** One line of the NDJSON reply stream. */
export type TutorStreamEvent =
  | { type: 'delta'; text: string }
  | { type: 'done'; exchange: TutorExchange }
  | { type: 'error'; code: string };

export interface TutorConversation {
  id: string;
  title: string;
  lessonId: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface TutorMessage {
  id: string;
  role: 'STUDENT' | 'TUTOR';
  content: string;
  createdAt: string;
}

export interface TutorExchange {
  student: TutorMessage;
  tutor: TutorMessage;
  truncated: boolean;
  remainingToday: number;
}

export interface ExerciseReview {
  due: number;
  exercises: Exercise[];
}
