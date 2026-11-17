package com.deutschpath.curriculum;

import com.deutschpath.common.security.CurrentUser;
import com.deutschpath.curriculum.CurriculumDtos.CourseDetail;
import com.deutschpath.curriculum.CurriculumDtos.CourseItem;
import com.deutschpath.curriculum.CurriculumDtos.LessonDetail;
import com.deutschpath.curriculum.CurriculumDtos.ModuleItem;
import com.deutschpath.curriculum.CurriculumDtos.ModuleLessons;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Curriculum")
@SecurityRequirement(name = "bearer")
public class CurriculumController {
  private final StudentCurriculumService service;
  private final CurrentUser currentUser;

  public CurriculumController(StudentCurriculumService service, CurrentUser currentUser) {
    this.service = service;
    this.currentUser = currentUser;
  }

  @GetMapping("/courses")
  @Operation(summary = "Published courses with my progress per level")
  public List<CourseItem> courses() {
    return service.courses(currentUser.id());
  }

  @GetMapping("/courses/{id}")
  @Operation(summary = "Course with levels, modules, my progress and next recommended lesson")
  public CourseDetail course(@PathVariable UUID id) {
    return service.course(currentUser.id(), id);
  }

  @GetMapping("/courses/{id}/modules")
  @Operation(summary = "Modules of a course in curriculum order")
  public List<ModuleItem> modules(@PathVariable UUID id) {
    return service.modules(currentUser.id(), id);
  }

  @GetMapping("/modules/{id}/lessons")
  @Operation(summary = "Lessons of a module with my lesson states")
  public ModuleLessons lessons(@PathVariable UUID id) {
    return service.moduleLessons(currentUser.id(), id);
  }

  @GetMapping("/lessons/{id}")
  @Operation(summary = "Lesson detail. Content is omitted while the lesson is locked.")
  public LessonDetail lesson(@PathVariable UUID id) {
    return service.lesson(currentUser.id(), id);
  }
}
