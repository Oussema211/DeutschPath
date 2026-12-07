package com.deutschpath.curriculum;

import com.deutschpath.curriculum.AdminCurriculumDtos.CourseTree;
import com.deutschpath.curriculum.AdminCurriculumDtos.CreateCourse;
import com.deutschpath.curriculum.AdminCurriculumDtos.CreateLesson;
import com.deutschpath.curriculum.AdminCurriculumDtos.CreateLevel;
import com.deutschpath.curriculum.AdminCurriculumDtos.CreateModule;
import com.deutschpath.curriculum.AdminCurriculumDtos.LessonEditor;
import com.deutschpath.curriculum.AdminCurriculumDtos.ReplaceExamples;
import com.deutschpath.curriculum.AdminCurriculumDtos.ReplaceObjectives;
import com.deutschpath.curriculum.AdminCurriculumDtos.ReplaceResources;
import com.deutschpath.curriculum.AdminCurriculumDtos.UpdateLesson;
import com.deutschpath.curriculum.AdminCurriculumDtos.UpdateNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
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

/** Curriculum authoring. URL rules AND method security both require TEACHER or ADMIN. */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
@Tag(name = "Admin · curriculum")
@SecurityRequirement(name = "bearer")
public class AdminCurriculumController {
  private final AdminCurriculumService service;
  private final CurriculumDeletion deletion;

  public AdminCurriculumController(AdminCurriculumService service, CurriculumDeletion deletion) {
    this.service = service;
    this.deletion = deletion;
  }

  public record Created(UUID id) {}

  @GetMapping("/courses")
  @Operation(summary = "Full curriculum tree, all statuses")
  public List<CourseTree> tree() {
    return service.tree();
  }

  @PostMapping("/courses")
  @ResponseStatus(HttpStatus.CREATED)
  public Created createCourse(@Valid @RequestBody CreateCourse req) {
    return new Created(service.createCourse(req));
  }

  @PutMapping("/courses/{id}")
  public ResponseEntity<Void> updateCourse(@PathVariable UUID id, @Valid @RequestBody UpdateNode req) {
    service.updateCourse(id, req);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/courses/{id}/levels")
  @ResponseStatus(HttpStatus.CREATED)
  public Created createLevel(@PathVariable UUID id, @Valid @RequestBody CreateLevel req) {
    return new Created(service.createLevel(id, req));
  }

  @PutMapping("/levels/{id}")
  public ResponseEntity<Void> updateLevel(@PathVariable UUID id, @Valid @RequestBody UpdateNode req) {
    service.updateLevel(id, req);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/levels/{id}/modules")
  @ResponseStatus(HttpStatus.CREATED)
  public Created createModule(@PathVariable UUID id, @Valid @RequestBody CreateModule req) {
    return new Created(service.createModule(id, req));
  }

  @PutMapping("/modules/{id}")
  public ResponseEntity<Void> updateModule(@PathVariable UUID id, @Valid @RequestBody UpdateNode req) {
    service.updateModule(id, req);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/modules/{id}/lessons")
  @ResponseStatus(HttpStatus.CREATED)
  public Created createLesson(@PathVariable UUID id, @Valid @RequestBody CreateLesson req) {
    return new Created(service.createLesson(id, req));
  }

  @GetMapping("/lessons/{id}")
  @Operation(summary = "Lesson editor data (any status)")
  public LessonEditor lesson(@PathVariable UUID id) {
    return service.lesson(id);
  }

  @PutMapping("/lessons/{id}")
  @Operation(summary = "Update lesson metadata, status (publish), completion rule and prerequisites")
  public LessonEditor updateLesson(@PathVariable UUID id, @Valid @RequestBody UpdateLesson req) {
    return service.updateLesson(id, req);
  }

  @PutMapping("/lessons/{id}/objectives")
  public LessonEditor objectives(@PathVariable UUID id, @Valid @RequestBody ReplaceObjectives req) {
    return service.replaceObjectives(id, req.items());
  }

  @PutMapping("/lessons/{id}/examples")
  public LessonEditor examples(@PathVariable UUID id, @Valid @RequestBody ReplaceExamples req) {
    return service.replaceExamples(id, req.items());
  }

  @PutMapping("/lessons/{id}/resources")
  @Operation(summary = "Replace video/audio/document resources (https only)")
  public LessonEditor resources(@PathVariable UUID id, @Valid @RequestBody ReplaceResources req) {
    return service.replaceResources(id, req.items());
  }

  // Delete: draft content only (409 CONTENT_IN_USE otherwise; archive instead).

  @DeleteMapping("/courses/{id}")
  @Operation(summary = "Delete a draft course and everything under it")
  public ResponseEntity<Void> deleteCourse(@PathVariable UUID id) {
    deletion.delete(CurriculumDeletion.Node.COURSE, id);
    return ResponseEntity.noContent().build();
  }

  @DeleteMapping("/levels/{id}")
  @Operation(summary = "Delete a draft level and everything under it")
  public ResponseEntity<Void> deleteLevel(@PathVariable UUID id) {
    deletion.delete(CurriculumDeletion.Node.LEVEL, id);
    return ResponseEntity.noContent().build();
  }

  @DeleteMapping("/modules/{id}")
  @Operation(summary = "Delete a draft module and its lessons")
  public ResponseEntity<Void> deleteModule(@PathVariable UUID id) {
    deletion.delete(CurriculumDeletion.Node.MODULE, id);
    return ResponseEntity.noContent().build();
  }

  @DeleteMapping("/lessons/{id}")
  @Operation(summary = "Delete a draft lesson (exercises, objectives, examples, resources included)")
  public ResponseEntity<Void> deleteLesson(@PathVariable UUID id) {
    deletion.delete(CurriculumDeletion.Node.LESSON, id);
    return ResponseEntity.noContent().build();
  }
}
