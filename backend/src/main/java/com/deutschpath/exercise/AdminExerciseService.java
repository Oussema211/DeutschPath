package com.deutschpath.exercise;

import com.deutschpath.common.domain.Skill;
import com.deutschpath.common.error.ApiException;
import com.deutschpath.curriculum.AdminCurriculumService;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Exercise and assessment authoring, with per-type validation of the answer key. */
@Service
@Transactional
public class AdminExerciseService {
  private final ExerciseRepository exercises;
  private final AssessmentRepository assessments;
  private final StudentAnswerRepository answers;
  private final AdminCurriculumService curriculum;
  private final ObjectMapper mapper;

  public AdminExerciseService(
      ExerciseRepository exercises,
      AssessmentRepository assessments,
      StudentAnswerRepository answers,
      AdminCurriculumService curriculum,
      ObjectMapper mapper) {
    this.exercises = exercises;
    this.assessments = assessments;
    this.answers = answers;
    this.curriculum = curriculum;
    this.mapper = mapper;
  }

  public enum Target {
    PRACTICE,
    ASSESSMENT
  }

  public record OptionInput(@NotBlank @Size(max = 500) String label, boolean correct, @Pattern(regexp = "LEFT|RIGHT") String side, @Size(max = 40) String matchKey) {}

  public record ExerciseInput(
      @NotNull Target target,
      @NotNull @Pattern(regexp = "MULTIPLE_CHOICE|TRUE_FALSE|FILL_BLANK|SENTENCE_ORDER|MATCHING|TRANSLATION|SHORT_ANSWER") String type,
      @NotBlank @Size(max = 2000) String prompt,
      @Size(max = 500) String instructions,
      @NotNull Skill skill,
      UUID objectiveId,
      @Size(max = 60) @Pattern(regexp = "^[a-z0-9_]*$", message = "Use lowercase letters, digits and _.") String errorTag,
      @Size(max = 5000) String explanation,
      @Min(1) @Max(100) Integer points,
      @Size(max = 20) List<@Valid OptionInput> options,
      Map<String, Object> config) {}

  public record OptionAdmin(UUID id, String label, boolean correct, int position, String side, String matchKey) {}

  public record ExerciseAdmin(
      UUID id, String target, String type, String prompt, String instructions, Skill skill, UUID objectiveId,
      String errorTag, String explanation, int points, int position, List<OptionAdmin> options,
      Map<String, Object> config, boolean hasAnswers) {}

  public record AssessmentAdmin(UUID id, String title, int passingScore, Integer maxAttempts) {}

  public record LessonExercises(List<ExerciseAdmin> practice, AssessmentAdmin assessment, List<ExerciseAdmin> assessmentExercises) {}

  public record AssessmentInput(@NotBlank @Size(max = 160) String title, @NotNull @Min(1) @Max(100) Integer passingScore, @Min(1) @Max(50) Integer maxAttempts) {}

  @Transactional(readOnly = true)
  public LessonExercises forLesson(UUID lessonId) {
    curriculum.requireLesson(lessonId);
    var assessment = assessments.findByLessonId(lessonId).orElse(null);
    return new LessonExercises(
        exercises.findPracticeByLesson(lessonId).stream().map(this::admin).toList(),
        assessment == null ? null : new AssessmentAdmin(assessment.id, assessment.title, assessment.passingScore,
            assessment.maxAttempts == null ? null : assessment.maxAttempts.intValue()),
        assessment == null ? List.of() : exercises.findByAssessment(assessment.id).stream().map(this::admin).toList());
  }

  public AssessmentAdmin upsertAssessment(UUID lessonId, AssessmentInput in) {
    curriculum.requireLesson(lessonId);
    Assessment a = assessments.findByLessonId(lessonId)
        .orElseGet(() -> new Assessment(lessonId, in.title().trim(), in.passingScore().shortValue()));
    a.title = in.title().trim();
    a.passingScore = in.passingScore().shortValue();
    a.maxAttempts = in.maxAttempts() == null ? null : in.maxAttempts().shortValue();
    a = assessments.save(a);
    return new AssessmentAdmin(a.id, a.title, a.passingScore, a.maxAttempts == null ? null : a.maxAttempts.intValue());
  }

  public ExerciseAdmin create(UUID lessonId, ExerciseInput in) {
    curriculum.requireLesson(lessonId);
    validate(lessonId, in);
    Exercise e = new Exercise(ExerciseType.valueOf(in.type()), in.prompt().trim(), in.skill(), (short) 0);
    if (in.target() == Target.PRACTICE) {
      e.lessonId = lessonId;
      e.position = (short) (exercises.findPracticeByLesson(lessonId).size() + 1);
    } else {
      Assessment a = assessments.findByLessonId(lessonId)
          .orElseThrow(() -> ApiException.badRequest("NO_ASSESSMENT", "Create the lesson check first."));
      e.assessmentId = a.id;
      e.position = (short) (exercises.findByAssessment(a.id).size() + 1);
    }
    apply(e, in);
    return admin(exercises.save(e));
  }

  public ExerciseAdmin update(UUID exerciseId, ExerciseInput in) {
    Exercise e = exercises.findById(exerciseId).orElseThrow(() -> ApiException.notFound("Exercise"));
    UUID lessonId = lessonOf(e);
    if (!e.type.name().equals(in.type()) && hasAnswers(e)) {
      throw ApiException.conflict("EXERCISE_HAS_ANSWERS", "Students already answered this exercise; its type cannot change.");
    }
    validate(lessonId, in);
    e.type = ExerciseType.valueOf(in.type());
    e.prompt = in.prompt().trim();
    e.skill = in.skill();
    e.options.clear();
    exercises.flush();
    apply(e, in);
    return admin(e);
  }

  public void delete(UUID exerciseId) {
    Exercise e = exercises.findById(exerciseId).orElseThrow(() -> ApiException.notFound("Exercise"));
    if (hasAnswers(e)) {
      throw ApiException.conflict("EXERCISE_HAS_ANSWERS", "Students already answered this exercise; it cannot be deleted.");
    }
    exercises.delete(e);
  }

  // ------------------------------------------------------------------ validation ------

  @JsonIgnoreProperties(ignoreUnknown = true)
  record BlankCfg(List<Blank> blanks) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Blank(List<String> accepted) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record TextCfg(List<String> accepted) {}

  void validate(UUID lessonId, ExerciseInput in) {
    List<OptionInput> opts = in.options() == null ? List.of() : in.options();
    Map<String, Object> cfg = in.config() == null ? Map.of() : in.config();
    if (in.objectiveId() != null && !curriculum.objectiveBelongsToLesson(in.objectiveId(), lessonId)) {
      throw invalid("The objective does not belong to this lesson.");
    }
    switch (ExerciseType.valueOf(in.type())) {
      case MULTIPLE_CHOICE -> {
        if (opts.size() < 2) throw invalid("Add at least two options.");
        if (opts.stream().noneMatch(OptionInput::correct)) throw invalid("Mark at least one correct option.");
      }
      case TRUE_FALSE -> {
        if (opts.size() != 2 || opts.stream().filter(OptionInput::correct).count() != 1) {
          throw invalid("A true/false question needs exactly two options, one correct.");
        }
      }
      case SENTENCE_ORDER -> {
        if (opts.size() < 2) throw invalid("Add at least two words, in the correct order.");
      }
      case MATCHING -> {
        List<OptionInput> left = opts.stream().filter(o -> "LEFT".equals(o.side())).toList();
        List<OptionInput> right = opts.stream().filter(o -> "RIGHT".equals(o.side())).toList();
        if (left.size() < 2 || left.size() != right.size()) throw invalid("Add at least two pairs (same number on each side).");
        var leftKeys = left.stream().map(OptionInput::matchKey).collect(Collectors.toSet());
        var rightKeys = right.stream().map(OptionInput::matchKey).collect(Collectors.toSet());
        if (leftKeys.contains(null) || leftKeys.size() != left.size() || !leftKeys.equals(rightKeys)) {
          throw invalid("Each left item needs exactly one right item with the same pair key.");
        }
      }
      case FILL_BLANK -> {
        BlankCfg b = mapper.convertValue(cfg, BlankCfg.class);
        if (b.blanks() == null || b.blanks().isEmpty()
            || b.blanks().stream().anyMatch(x -> x.accepted() == null || x.accepted().stream().noneMatch(s -> s != null && !s.isBlank()))) {
          throw invalid("Each blank needs at least one accepted answer.");
        }
        long markers = in.prompt().split("_{2,}", -1).length - 1;
        if (markers != 0 && markers != b.blanks().size()) throw invalid("The prompt has " + markers + " blanks (___) but " + b.blanks().size() + " answer keys.");
      }
      case TRANSLATION -> {
        TextCfg t = mapper.convertValue(cfg, TextCfg.class);
        if (t.accepted() == null || t.accepted().stream().noneMatch(s -> s != null && !s.isBlank())) {
          throw invalid("Add at least one accepted translation.");
        }
      }
      case SHORT_ANSWER -> {
        /* free text: evaluated later; sampleAnswer/rubric optional */
      }
    }
  }

  private void apply(Exercise e, ExerciseInput in) {
    e.instructions = blankToNull(in.instructions());
    e.objectiveId = in.objectiveId();
    e.errorTag = blankToNull(in.errorTag());
    e.explanation = blankToNull(in.explanation());
    e.points = (short) (in.points() == null ? 1 : in.points());
    e.config = in.config() == null ? new HashMap<>() : new HashMap<>(in.config());
    List<OptionInput> opts = in.options() == null ? List.of() : in.options();
    for (int i = 0; i < opts.size(); i++) {
      OptionInput o = opts.get(i);
      e.options.add(new ExerciseOption(e, o.label().trim(), o.correct(), (short) (i + 1), o.side(), blankToNull(o.matchKey())));
    }
  }

  private boolean hasAnswers(Exercise e) {
    return answers.existsByExerciseId(e.id);
  }

  private UUID lessonOf(Exercise e) {
    if (e.lessonId != null) return e.lessonId;
    return assessments.findById(e.assessmentId).map(a -> a.lessonId).orElseThrow();
  }

  private ExerciseAdmin admin(Exercise e) {
    List<OptionAdmin> options = new ArrayList<>();
    e.options.forEach(o -> options.add(new OptionAdmin(o.id, o.label, o.correct, o.position, o.side, o.matchKey)));
    return new ExerciseAdmin(e.id, e.lessonId != null ? "PRACTICE" : "ASSESSMENT", e.type.name(), e.prompt, e.instructions,
        e.skill, e.objectiveId, e.errorTag, e.explanation, e.points, e.position, options, e.config,
        answers.existsByExerciseId(e.id));
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s.trim();
  }

  private static ApiException invalid(String message) {
    return ApiException.badRequest("INVALID_EXERCISE", message);
  }
}
