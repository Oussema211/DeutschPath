package com.deutschpath.exercise;

import com.deutschpath.exercise.AdminExerciseService.AssessmentAdmin;
import com.deutschpath.exercise.AdminExerciseService.AssessmentInput;
import com.deutschpath.exercise.AdminExerciseService.ExerciseAdmin;
import com.deutschpath.exercise.AdminExerciseService.ExerciseInput;
import com.deutschpath.exercise.AdminExerciseService.LessonExercises;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
@Tag(name = "Admin · exercises")
@SecurityRequirement(name = "bearer")
public class AdminExerciseController {
  private final AdminExerciseService service;

  public AdminExerciseController(AdminExerciseService service) {
    this.service = service;
  }

  @GetMapping("/lessons/{id}/exercises")
  @Operation(summary = "Practice exercises, lesson check settings and check questions — with answer keys")
  public LessonExercises list(@PathVariable UUID id) {
    return service.forLesson(id);
  }

  @PutMapping("/lessons/{id}/assessment")
  @Operation(summary = "Create or update the lesson check (passing score, attempt limit)")
  public AssessmentAdmin assessment(@PathVariable UUID id, @Valid @RequestBody AssessmentInput req) {
    return service.upsertAssessment(id, req);
  }

  @PostMapping("/lessons/{id}/exercises")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Create an exercise (validated per type)")
  public ExerciseAdmin create(@PathVariable UUID id, @Valid @RequestBody ExerciseInput req) {
    return service.create(id, req);
  }

  @PutMapping("/exercises/{id}")
  public ExerciseAdmin update(@PathVariable UUID id, @Valid @RequestBody ExerciseInput req) {
    return service.update(id, req);
  }

  @DeleteMapping("/exercises/{id}")
  @Operation(summary = "Delete an exercise (409 if students already answered it)")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
  }
}
