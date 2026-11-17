package com.deutschpath.curriculum;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.curriculum.CurriculumViews.CourseStructure;
import com.deutschpath.curriculum.CurriculumViews.ExampleView;
import com.deutschpath.curriculum.CurriculumViews.LessonContent;
import com.deutschpath.curriculum.CurriculumViews.LessonNode;
import com.deutschpath.curriculum.CurriculumViews.LevelNode;
import com.deutschpath.curriculum.CurriculumViews.ModuleNode;
import com.deutschpath.curriculum.CurriculumViews.ObjectiveView;
import com.deutschpath.curriculum.CurriculumViews.ResourceView;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only access to PUBLISHED curriculum. Drafts are invisible here by construction. */
@Service
@Transactional(readOnly = true)
public class CurriculumQueryService {
  private final CourseRepository courses;
  private final CourseLevelRepository levels;
  private final CourseModuleRepository modules;
  private final LessonRepository lessons;

  public CurriculumQueryService(
      CourseRepository courses,
      CourseLevelRepository levels,
      CourseModuleRepository modules,
      LessonRepository lessons) {
    this.courses = courses;
    this.levels = levels;
    this.modules = modules;
    this.lessons = lessons;
  }

  public List<CourseStructure> publishedCourses() {
    return courses.findPublished().stream().map(this::structureOf).toList();
  }

  public CourseStructure course(UUID courseId) {
    return courses
        .findPublished(courseId)
        .map(this::structureOf)
        .orElseThrow(() -> ApiException.notFound("Course"));
  }

  public Optional<CourseStructure> courseIfPublished(UUID courseId) {
    return courseId == null ? Optional.empty() : courses.findPublished(courseId).map(this::structureOf);
  }

  /** Course structure containing the given published module. */
  public CourseStructure courseOfModule(UUID moduleId) {
    UUID courseId =
        lessons.findCourseIdOfModule(moduleId).orElseThrow(() -> ApiException.notFound("Module"));
    CourseStructure structure = course(courseId);
    if (structure.modules().stream().noneMatch(m -> m.id().equals(moduleId))) {
      throw ApiException.notFound("Module");
    }
    return structure;
  }

  /** Course structure containing the given published lesson. */
  public CourseStructure courseOfLesson(UUID lessonId) {
    Lesson lesson =
        lessons
            .findWithAncestors(lessonId)
            .filter(Lesson::isPubliclyVisible)
            .orElseThrow(() -> ApiException.notFound("Lesson"));
    return course(lesson.getModule().getLevel().getCourse().getId());
  }

  public LessonContent content(UUID lessonId) {
    Lesson l =
        lessons
            .findWithAncestors(lessonId)
            .filter(Lesson::isPubliclyVisible)
            .orElseThrow(() -> ApiException.notFound("Lesson"));
    return new LessonContent(
        l.getExplanation(),
        l.getObjectives().stream()
            .map(o -> new ObjectiveView(o.id, o.code, o.description, o.skill))
            .toList(),
        l.getResources().stream()
            .map(
                r ->
                    new ResourceView(
                        r.id, r.type.name(), r.title, r.url, r.provider, r.durationSeconds, r.transcript))
            .toList(),
        l.getExamples().stream()
            .map(e -> new ExampleView(e.german, e.translationFr, e.translationAr, e.note))
            .toList());
  }

  /** Objective lookup used by other modules (e.g. exercise feedback). */
  public Map<UUID, ObjectiveView> objectivesOf(UUID lessonId) {
    Map<UUID, ObjectiveView> map = new HashMap<>();
    content(lessonId).objectives().forEach(o -> map.put(o.id(), o));
    return map;
  }

  /** Default placement: first published course, level with the given CEFR code (or first level). */
  public Optional<Placement> defaultPlacement(String cefr) {
    return courses.findPublished().stream()
        .findFirst()
        .flatMap(
            c -> {
              List<CourseLevel> ls = levels.findPublishedByCourse(c.getId());
              return ls.stream()
                  .filter(l -> l.getCefrCode().equals(cefr))
                  .findFirst()
                  .or(() -> ls.stream().findFirst())
                  .map(l -> new Placement(c.getId(), l.getId(), l.getCefrCode()));
            });
  }

  public record Placement(UUID courseId, UUID levelId, String cefr) {}

  private CourseStructure structureOf(Course c) {
    List<LevelNode> levelNodes =
        levels.findPublishedByCourse(c.getId()).stream()
            .map(l -> new LevelNode(l.getId(), l.getCefrCode(), l.getTitle(), l.getDescription(), l.getPosition()))
            .toList();
    Map<UUID, LevelNode> levelById = new HashMap<>();
    levelNodes.forEach(l -> levelById.put(l.id(), l));

    List<ModuleNode> moduleNodes =
        modules.findPublishedByCourse(c.getId()).stream()
            .filter(m -> levelById.containsKey(m.getLevel().getId()))
            .map(
                m ->
                    new ModuleNode(
                        m.getId(),
                        m.getSlug(),
                        m.getTitle(),
                        m.getDescription(),
                        m.getPosition(),
                        levelById.get(m.getLevel().getId())))
            .toList();
    Map<UUID, ModuleNode> moduleById = new HashMap<>();
    moduleNodes.forEach(m -> moduleById.put(m.id(), m));

    List<Lesson> lessonEntities = lessons.findPublishedByCourse(c.getId());
    Map<UUID, Set<UUID>> prereqs = new HashMap<>();
    if (!lessonEntities.isEmpty()) {
      for (Object[] pair : lessons.findPrerequisitePairs(lessonEntities.stream().map(Lesson::getId).toList())) {
        prereqs.computeIfAbsent((UUID) pair[0], k -> new HashSet<>()).add((UUID) pair[1]);
      }
    }
    List<LessonNode> lessonNodes =
        lessonEntities.stream()
            .map(
                l ->
                    new LessonNode(
                        l.getId(),
                        l.getSlug(),
                        l.getTitle(),
                        l.getSummary(),
                        l.getEstimatedMinutes(),
                        l.getPosition(),
                        moduleById.get(l.getModule().getId()),
                        Set.copyOf(prereqs.getOrDefault(l.getId(), Set.of())),
                        l.getCompletionRule(),
                        l.isSample()))
            .toList();
    return new CourseStructure(
        c.getId(), c.getSlug(), c.getTitle(), c.getDescription(), c.isSample(), levelNodes, moduleNodes, lessonNodes);
  }
}
