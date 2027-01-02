package com.deutschpath.exercise;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.curriculum.CurriculumQueryService;
import com.deutschpath.curriculum.CurriculumViews.CourseStructure;
import com.deutschpath.curriculum.CurriculumViews.ObjectiveView;
import com.deutschpath.exercise.ExerciseDtos.ExerciseView;
import com.deutschpath.exercise.ExerciseDtos.Feedback;
import com.deutschpath.exercise.ExerciseDtos.LastAnswer;
import com.deutschpath.exercise.ExerciseDtos.ObjectiveRef;
import com.deutschpath.exercise.ExerciseDtos.OptionView;
import com.deutschpath.exercise.ExerciseDtos.Review;
import com.deutschpath.progress.LearningRecorder;
import com.deutschpath.progress.LearningRecorder.AnswerSignal;
import com.deutschpath.progress.LearningRecorder.Outcome;
import com.deutschpath.progress.LessonAccessService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Practice exercises of a lesson: list (without answers) and submit (graded on the server). */
@Service
public class ExerciseService {
  private final ExerciseRepository exercises;
  private final StudentAnswerRepository answers;
  private final ExerciseGrader grader;
  private final LessonAccessService access;
  private final LearningRecorder recorder;
  private final CurriculumQueryService curriculum;
  private final Clock clock;

  public ExerciseService(
      ExerciseRepository exercises,
      StudentAnswerRepository answers,
      ExerciseGrader grader,
      LessonAccessService access,
      LearningRecorder recorder,
      CurriculumQueryService curriculum,
      Clock clock) {
    this.exercises = exercises;
    this.answers = answers;
    this.grader = grader;
    this.access = access;
    this.recorder = recorder;
    this.curriculum = curriculum;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<ExerciseView> practiceFor(UUID userId, UUID lessonId) {
    access.requireUnlocked(userId, lessonId);
    List<Exercise> list = exercises.findPracticeByLesson(lessonId);
    Map<UUID, StudentAnswer> last =
        list.isEmpty()
            ? Map.of()
            : answers.latestPerExercise(userId, list.stream().map(e -> e.id).toList()).stream()
                .collect(Collectors.toMap(a -> a.exerciseId, Function.identity()));
    return list.stream().map(e -> toView(e, last.get(e.id))).toList();
  }

  /** A round of mixed questions from completed lessons (see {@code findDueForReview}). */
  @Transactional(readOnly = true)
  public Review reviewFor(UUID userId, int limit) {
    access.requireAccess(userId);
    List<Object[]> rows = exercises.findDueForReview(userId, Instant.now(clock), Math.max(1, Math.min(limit, 30)));
    if (rows.isEmpty()) return new Review(0, List.of());
    List<UUID> ids = rows.stream().map(r -> UUID.fromString((String) r[0])).toList();
    Map<UUID, Exercise> byId =
        exercises.findWithDetails(ids).stream().collect(Collectors.toMap(e -> e.id, Function.identity()));
    // Questions on the same text follow each other, so it is read or heard once.
    Map<UUID, List<ExerciseView>> groups = new java.util.LinkedHashMap<>();
    for (UUID id : ids) {
      Exercise e = byId.get(id);
      groups.computeIfAbsent(e.passage == null ? id : e.passage.id, k -> new ArrayList<>()).add(toView(e, null));
    }
    return new Review(((Number) rows.get(0)[1]).intValue(), groups.values().stream().flatMap(List::stream).toList());
  }

  @Transactional
  public Feedback submitPractice(UUID userId, UUID exerciseId, Map<String, Object> answer) {
    Exercise ex = exercises.findById(exerciseId).orElseThrow(() -> ApiException.notFound("Exercise"));
    if (ex.lessonId == null) {
      throw ApiException.badRequest(
          "USE_ASSESSMENT_SUBMIT", "This question belongs to a lesson check; submit the whole check.");
    }
    CourseStructure course = access.requireUnlocked(userId, ex.lessonId);
    String cefr = course.lesson(ex.lessonId).module().level().cefr();
    ExerciseGrader.Grade grade = grader.grade(ex, answer, cefr, userId);
    save(userId, ex, null, answer, grade);
    recorder.record(userId, signal(ex, ex.lessonId, grade));
    return feedback(ex, grade, curriculum.objectivesOf(ex.lessonId));
  }

  // ---------------------------------------------------------------- shared helpers --------

  void save(UUID userId, Exercise ex, UUID attemptId, Map<String, Object> answer, ExerciseGrader.Grade grade) {
    answers.save(
        new StudentAnswer(
            userId, ex.id, attemptId, answer, grade.result(),
            BigDecimal.valueOf(grade.score()).setScale(3, RoundingMode.HALF_UP), Instant.now(clock)));
  }

  static AnswerSignal signal(Exercise ex, UUID lessonId, ExerciseGrader.Grade g) {
    Outcome o = switch (g.result()) {
      case CORRECT -> Outcome.CORRECT;
      case PARTIAL -> Outcome.PARTIAL;
      case INCORRECT -> Outcome.INCORRECT;
      case PENDING_REVIEW -> Outcome.PENDING;
    };
    return new AnswerSignal(lessonId, ex.id, ex.objectiveId, ex.skill, ex.errorTag, o, g.score());
  }

  static Feedback feedback(Exercise ex, ExerciseGrader.Grade g, Map<UUID, ObjectiveView> objectives) {
    ObjectiveView o = ex.objectiveId == null ? null : objectives.get(ex.objectiveId);
    return new Feedback(
        ex.id, g.result().name(), g.score(), g.result() == AnswerResult.CORRECT, g.correctAnswer(),
        ex.localized(ex.explanation, "explanation"), g.feedback(), o == null ? null : new ObjectiveRef(o.id(), o.description()));
  }

  /** Strips answer keys; shuffles order-revealing option lists. */
  static ExerciseView toView(Exercise e, StudentAnswer last) {
    List<OptionView> options;
    switch (e.type) {
      case SENTENCE_ORDER -> {
        List<OptionView> shuffled = new ArrayList<>(e.options.stream().map(o -> new OptionView(o.id, o.localizedLabel(), null)).toList());
        shuffleAvoidingSolution(shuffled);
        options = shuffled;
      }
      case MATCHING -> {
        List<OptionView> left = e.options.stream().filter(o -> "LEFT".equals(o.side))
            .sorted(Comparator.comparing(o -> o.position)).map(o -> new OptionView(o.id, o.localizedLabel(), "LEFT")).toList();
        List<OptionView> right = new ArrayList<>(e.options.stream().filter(o -> "RIGHT".equals(o.side))
            .map(o -> new OptionView(o.id, o.localizedLabel(), "RIGHT")).toList());
        shuffleAvoidingSolution(right);
        options = new ArrayList<>(left);
        options.addAll(right);
      }
      case MULTIPLE_CHOICE, TRUE_FALSE -> options = e.options.stream().map(o -> new OptionView(o.id, o.localizedLabel(), null)).toList();
      default -> options = List.of();
    }
    Integer blankCount = null;
    if (e.type == ExerciseType.FILL_BLANK && e.config.get("blanks") instanceof List<?> b) blankCount = b.size();
    return new ExerciseView(
        e.id, e.type.name(), e.localized(e.prompt, "prompt"), e.localized(e.instructions, "instructions"), e.skill.name(), e.points, e.position, e.objectiveId,
        options, blankCount, last == null ? null : new LastAnswer(last.result.name(), last.createdAt), passage(e));
  }

  private static ExerciseDtos.PassageView passage(Exercise e) {
    Passage p = e.passage;
    if (p == null) return null;
    boolean hideTranscript = e.assessmentId != null && "LISTENING".equals(p.kind);
    return new ExerciseDtos.PassageView(
        p.id, p.kind, com.deutschpath.common.i18n.ContentLang.pick(p.title, p.translations, "title"),
        hideTranscript ? null : p.german, p.audioUrl);
  }

  private static void shuffleAvoidingSolution(List<OptionView> list) {
    if (list.size() < 2) return;
    List<OptionView> original = List.copyOf(list);
    for (int i = 0; i < 5 && list.equals(original); i++) Collections.shuffle(list);
    if (list.equals(original)) Collections.reverse(list);
  }
}
