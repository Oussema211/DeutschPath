package com.deutschpath.exercise;

import com.deutschpath.common.security.CurrentUser;
import com.deutschpath.exercise.ExerciseDtos.AssessmentResult;
import com.deutschpath.exercise.ExerciseDtos.AssessmentSubmitRequest;
import com.deutschpath.exercise.ExerciseDtos.AssessmentView;
import com.deutschpath.exercise.ExerciseDtos.ExerciseView;
import com.deutschpath.exercise.ExerciseDtos.Feedback;
import com.deutschpath.exercise.ExerciseDtos.Review;
import com.deutschpath.exercise.ExerciseDtos.SubmitRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Exercises & assessments")
@SecurityRequirement(name = "bearer")
public class ExerciseController {
  private final ExerciseService exercises;
  private final AssessmentService assessments;
  private final CurrentUser currentUser;

  public ExerciseController(ExerciseService exercises, AssessmentService assessments, CurrentUser currentUser) {
    this.exercises = exercises;
    this.assessments = assessments;
    this.currentUser = currentUser;
  }

  @GetMapping("/lessons/{id}/exercises")
  @Operation(summary = "Practice exercises of a lesson (no answer keys)")
  public List<ExerciseView> practice(@PathVariable UUID id) {
    return exercises.practiceFor(currentUser.id(), id);
  }

  @GetMapping("/exercises/review")
  @Operation(summary = "Mixed review: due questions from my completed lessons (submit them one by one)")
  public Review review(@RequestParam(defaultValue = "15") int limit) {
    return exercises.reviewFor(currentUser.id(), limit);
  }

  @PostMapping("/exercises/{id}/submit")
  @Operation(summary = "Submit one practice answer; graded on the server")
  public Feedback submit(@PathVariable UUID id, @Valid @RequestBody SubmitRequest req) {
    return exercises.submitPractice(currentUser.id(), id, req.answer());
  }

  @GetMapping("/assessments/{id}")
  @Operation(summary = "A lesson check with its questions and my attempts")
  public AssessmentView assessment(@PathVariable UUID id) {
    return assessments.get(currentUser.id(), id);
  }

  @PostMapping("/assessments/{id}/submit")
  @Operation(summary = "Submit all answers of a lesson check; returns score and feedback")
  public AssessmentResult submitAssessment(@PathVariable UUID id, @Valid @RequestBody AssessmentSubmitRequest req) {
    return assessments.submit(currentUser.id(), id, req.answers());
  }
}
