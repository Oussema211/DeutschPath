// Models of the AI learning features (writing, speaking, generated practice) and the placement test.

export type AiFeature = 'WRITING' | 'SPEAKING' | 'GRADING' | 'PRACTICE' | 'PLACEMENT';
export type ExplainLang = 'fr' | 'en' | 'ar' | 'de';
export type Cefr = 'A0' | 'A1' | 'A2' | 'B1' | 'B2' | 'C1';

export interface AiStatus {
  available: boolean;
  remaining: { feature: AiFeature; limit: number; used: number; remaining: number }[];
  speakingSecondsLeft: number;
  maxRecordingSeconds: number;
  maxWritingChars: number;
}

export interface WritingCorrection {
  original: string;
  correction: string;
  category: 'GRAMMAR' | 'VOCABULARY' | 'SPELLING' | 'STRUCTURE' | 'PUNCTUATION';
  errorTag: string | null;
  explanation: string;
}

export interface WritingScores {
  grammar: number;
  vocabulary: number;
  spelling: number;
  structure: number;
  taskCompletion: number | null;
}

export interface WritingFeedback {
  isGerman: boolean;
  overallComment: string;
  correctedText: string;
  improvedVersion: string;
  scores: WritingScores;
  errors: WritingCorrection[];
  suggestions: string[];
  estimatedLevel: Cefr;
}

export interface WritingSubmission {
  id: string | null;
  task: string | null;
  text: string;
  cefr: Cefr;
  score: number;
  feedback: WritingFeedback;
  createdAt: string;
}

export interface WritingSummary {
  id: string;
  task: string | null;
  excerpt: string;
  score: number;
  createdAt: string;
}

export interface SpeakingTask {
  id: string;
  level: Cefr;
  mode: 'READ' | 'ANSWER';
  prompt: string;
  targetText: string | null;
  hint: Record<'fr' | 'en' | 'ar', string>;
}

export interface SpeakingFeedback {
  audioQuality: 'GOOD' | 'NOISY' | 'TOO_QUIET' | 'NO_SPEECH' | 'NOT_GERMAN';
  transcript: string;
  pronunciationScore: number | null;
  pronunciationIssues: { word: string; problem: string; tip: string; errorTag: string | null }[];
  fluencyScore: number | null;
  fluencyComment: string;
  grammarScore: number | null;
  grammarErrors: { original: string; correction: string; explanation: string; errorTag: string | null }[];
  taskCompletion: number | null;
  overallComment: string;
  nextStep: string;
  score: number | null;
  seconds: number;
  aiEstimate: boolean;
}

export type PracticeSkill = 'GRAMMAR' | 'VOCABULARY' | 'READING' | 'WRITING';
export type PracticeItemType = 'MULTIPLE_CHOICE' | 'FILL_BLANK' | 'TRUE_FALSE' | 'WRITING_PROMPT';

export interface PracticeTopics {
  cefr: Cefr;
  topics: Record<PracticeSkill, string[]>;
  recommendedGrammarTopic: string | null;
}

export interface PracticeItem {
  index: number;
  type: PracticeItemType;
  question: string;
  options: string[];
  guidance: string | null;
  minWords: number | null;
  maxWords: number | null;
}

export interface PracticeSet {
  id: string;
  skill: PracticeSkill;
  cefr: Cefr;
  difficulty: number;
  topic: string;
  title: string;
  passage: string | null;
  items: PracticeItem[];
  reused: boolean;
  aiGenerated: boolean;
}

export interface PracticeAnswer {
  choice?: number | null;
  text?: string | null;
  value?: boolean | null;
}

export interface PracticeItemResult {
  index: number;
  type: PracticeItemType;
  graded: boolean;
  correct: boolean;
  yourAnswer: string | null;
  correctAnswer: string | null;
  explanation: string;
}

export interface PracticeResult {
  setId: string;
  scorePercent: number;
  correct: number;
  graded: number;
  items: PracticeItemResult[];
}

export type PlacementSkill = 'GRAMMAR' | 'VOCABULARY' | 'READING' | 'LISTENING' | 'WRITING';

export interface PlacementQuestion {
  attemptId: string;
  itemId: string;
  number: number;
  maxQuestions: number;
  skill: PlacementSkill;
  passage: string | null;
  audioText: string | null;
  question: string;
  options: string[];
}

export interface PlacementProgress {
  attemptId: string;
  stage: 'QUESTIONS' | 'WRITING' | 'DONE';
  question: PlacementQuestion | null;
  writingPrompt: string | null;
  aiAvailable: boolean;
}

export interface PlacementWriting {
  estimatedLevel: Cefr | null;
  confidence: number;
  comment: string;
  strengths: string[];
  weaknesses: string[];
}

export interface PlacementResult {
  attemptId: string;
  overall: Cefr;
  correct: number;
  answered: number;
  skills: Partial<Record<PlacementSkill, Cefr>>;
  writing: PlacementWriting | null;
  applied: boolean;
  placedCefr: string | null;
  placedLevelTitle: string | null;
  recommendedModules: { id: string; title: string; cefr: string }[];
  completedAt: string;
}

export interface PlacementOverview {
  current: PlacementProgress | null;
  latest: PlacementResult | null;
}
