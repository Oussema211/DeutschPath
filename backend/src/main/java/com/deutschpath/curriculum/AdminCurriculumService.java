package com.deutschpath.curriculum;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.curriculum.AdminCurriculumDtos.CourseTree;
import com.deutschpath.curriculum.AdminCurriculumDtos.CreateCourse;
import com.deutschpath.curriculum.AdminCurriculumDtos.CreateLesson;
import com.deutschpath.curriculum.AdminCurriculumDtos.CreateLevel;
import com.deutschpath.curriculum.AdminCurriculumDtos.CreateModule;
import com.deutschpath.curriculum.AdminCurriculumDtos.ExampleItem;
import com.deutschpath.curriculum.AdminCurriculumDtos.LessonEditor;
import com.deutschpath.curriculum.AdminCurriculumDtos.LessonRef;
import com.deutschpath.curriculum.AdminCurriculumDtos.LevelRef;
import com.deutschpath.curriculum.AdminCurriculumDtos.ModuleRef;
import com.deutschpath.curriculum.AdminCurriculumDtos.ObjectiveItem;
import com.deutschpath.curriculum.AdminCurriculumDtos.ResourceItem;
import com.deutschpath.curriculum.AdminCurriculumDtos.UpdateLesson;
import com.deutschpath.curriculum.AdminCurriculumDtos.UpdateNode;
import java.text.Normalizer;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Curriculum authoring for staff. New content is real (is_sample = false) and starts as DRAFT, so
 * nothing reaches students until it is explicitly published.
 */
@Service
@Transactional
public class AdminCurriculumService {
  private final CourseRepository courses;
  private final CourseLevelRepository levels;
  private final CourseModuleRepository modules;
  private final LessonRepository lessons;

  public AdminCurriculumService(
      CourseRepository courses, CourseLevelRepository levels, CourseModuleRepository modules, LessonRepository lessons) {
    this.courses = courses;
    this.levels = levels;
    this.modules = modules;
    this.lessons = lessons;
  }

  // ------------------------------------------------------------------ tree ------------

  @Transactional(readOnly = true)
  public List<CourseTree> tree() {
    return courses.findAll().stream()
        .sorted((a, b) -> a.getCreatedAt().compareTo(b.getCreatedAt()))
        .map(c -> new CourseTree(c.getId(), c.getSlug(), c.getTitle(), c.getDescription(), c.getStatus(), c.isSample(),
            c.getLevels().stream()
                .map(l -> new LevelRef(l.getId(), l.getCefrCode(), l.getTitle(), l.getPosition(), l.getStatus(),
                    l.getModules().stream()
                        .map(m -> new ModuleRef(m.getId(), m.getTitle(), m.getPosition(), m.getStatus(),
                            m.getLessons().stream()
                                .map(x -> new LessonRef(x.getId(), x.getTitle(), x.getPosition(), x.getStatus(), x.isSample()))
                                .toList()))
                        .toList()))
                .toList()))
        .toList();
  }

  // ------------------------------------------------------------------ nodes -----------

  public UUID createCourse(CreateCourse req) {
    if (courses.findBySlug(req.slug()).isPresent()) throw ApiException.conflict("SLUG_TAKEN", "This slug is already used.");
    Course c = new Course(req.slug(), req.title().trim());
    c.setDescription(req.description());
    return courses.save(c).getId();
  }

  public void updateCourse(UUID id, UpdateNode req) {
    Course c = courses.findById(id).orElseThrow(() -> ApiException.notFound("Course"));
    c.setTitle(req.title().trim());
    c.setDescription(req.description());
    c.setStatus(req.status());
  }

  public UUID createLevel(UUID courseId, CreateLevel req) {
    Course c = courses.findById(courseId).orElseThrow(() -> ApiException.notFound("Course"));
    if (c.getLevels().stream().anyMatch(l -> l.getCefrCode().equals(req.cefr()))) {
      throw ApiException.conflict("LEVEL_EXISTS", "This course already has that level.");
    }
    short pos = (short) (c.getLevels().stream().mapToInt(CourseLevel::getPosition).max().orElse(0) + 1);
    CourseLevel l = new CourseLevel(c, req.cefr(), req.title().trim(), pos);
    l.setDescription(req.description());
    c.getLevels().add(l);
    return levels.save(l).getId();
  }

  public void updateLevel(UUID id, UpdateNode req) {
    CourseLevel l = levels.findById(id).orElseThrow(() -> ApiException.notFound("Level"));
    l.setTitle(req.title().trim());
    l.setDescription(req.description());
    l.setStatus(req.status());
  }

  public UUID createModule(UUID levelId, CreateModule req) {
    CourseLevel l = levels.findById(levelId).orElseThrow(() -> ApiException.notFound("Level"));
    String slug = req.slug() != null && !req.slug().isBlank() ? req.slug() : slugify(req.title());
    if (l.getModules().stream().anyMatch(m -> m.getSlug().equals(slug))) {
      throw ApiException.conflict("SLUG_TAKEN", "This slug is already used in this level.");
    }
    short pos = (short) (l.getModules().stream().mapToInt(CourseModule::getPosition).max().orElse(0) + 1);
    CourseModule m = new CourseModule(l, slug, req.title().trim(), pos);
    m.setDescription(req.description());
    l.getModules().add(m);
    return modules.save(m).getId();
  }

  public void updateModule(UUID id, UpdateNode req) {
    CourseModule m = modules.findById(id).orElseThrow(() -> ApiException.notFound("Module"));
    m.setTitle(req.title().trim());
    m.setDescription(req.description());
    m.setStatus(req.status());
  }

  public UUID createLesson(UUID moduleId, CreateLesson req) {
    CourseModule m = modules.findById(moduleId).orElseThrow(() -> ApiException.notFound("Module"));
    String slug = req.slug() != null && !req.slug().isBlank() ? req.slug() : slugify(req.title());
    if (m.getLessons().stream().anyMatch(x -> x.getSlug().equals(slug))) {
      throw ApiException.conflict("SLUG_TAKEN", "This slug is already used in this module.");
    }
    short pos = (short) (m.getLessons().stream().mapToInt(Lesson::getPosition).max().orElse(0) + 1);
    Lesson lesson = new Lesson(m, slug, req.title().trim(), req.estimatedMinutes().shortValue(), pos);
    // By default a new lesson follows the previous one in the module.
    m.getLessons().stream().max((a, b) -> Short.compare(a.getPosition(), b.getPosition()))
        .ifPresent(prev -> lesson.getPrerequisites().add(prev));
    m.getLessons().add(lesson);
    return lessons.save(lesson).getId();
  }

  // ------------------------------------------------------------------ lesson ----------

  @Transactional(readOnly = true)
  public LessonEditor lesson(UUID id) {
    return editor(load(id));
  }

  public LessonEditor updateLesson(UUID id, UpdateLesson req) {
    Lesson l = load(id);
    if (req.prerequisiteIds().contains(id)) throw ApiException.badRequest("INVALID_PREREQUISITE", "A lesson cannot require itself.");
    UUID courseId = l.getModule().getLevel().getCourse().getId();
    Set<Lesson> prereqs = new HashSet<>();
    for (UUID pid : req.prerequisiteIds()) {
      Lesson p = lessons.findWithAncestors(pid).orElseThrow(() -> ApiException.badRequest("INVALID_PREREQUISITE", "Unknown prerequisite."));
      if (!p.getModule().getLevel().getCourse().getId().equals(courseId)) {
        throw ApiException.badRequest("INVALID_PREREQUISITE", "Prerequisites must belong to the same course.");
      }
      if (dependsOn(p, id, new HashSet<>())) {
        throw ApiException.badRequest("INVALID_PREREQUISITE", "This would create a prerequisite cycle.");
      }
      prereqs.add(p);
    }
    l.setTitle(req.title().trim());
    l.setSummary(req.summary());
    l.setExplanation(req.explanation());
    l.setEstimatedMinutes(req.estimatedMinutes().shortValue());
    l.setStatus(req.status());
    l.setCompletionRule(req.completionRule());
    l.getPrerequisites().clear();
    l.getPrerequisites().addAll(prereqs);
    return editor(l);
  }

  public LessonEditor replaceObjectives(UUID id, List<AdminCurriculumDtos.ObjectiveInput> items) {
    Lesson l = load(id);
    // Keep existing rows (exercises reference them) and update in place; add or remove the rest.
    List<LessonObjective> current = l.getObjectives();
    for (int i = 0; i < items.size(); i++) {
      var in = items.get(i);
      if (i < current.size()) {
        LessonObjective o = current.get(i);
        o.description = in.description().trim();
        o.skill = in.skill();
        o.position = (short) (i + 1);
      } else {
        current.add(new LessonObjective(l, objectiveCode(l, i + 1), in.description().trim(), in.skill(), (short) (i + 1)));
      }
    }
    while (current.size() > items.size()) current.remove(current.size() - 1);
    lessons.flush();
    return editor(l);
  }

  public LessonEditor replaceExamples(UUID id, List<AdminCurriculumDtos.ExampleInput> items) {
    Lesson l = load(id);
    l.getExamples().clear();
    lessons.flush();
    for (int i = 0; i < items.size(); i++) {
      var in = items.get(i);
      LessonExample e = new LessonExample(l, in.german().trim(), (short) (i + 1));
      e.translationFr = in.translationFr();
      e.translationAr = in.translationAr();
      e.note = in.note();
      l.getExamples().add(e);
    }
    return editor(l);
  }

  public LessonEditor replaceResources(UUID id, List<AdminCurriculumDtos.ResourceInput> items) {
    Lesson l = load(id);
    l.getResources().clear();
    lessons.flush();
    for (int i = 0; i < items.size(); i++) {
      var in = items.get(i);
      LessonResource r = new LessonResource(l, LessonResource.Type.valueOf(in.type()), in.title().trim(), in.url().trim(), (short) (i + 1));
      r.provider = in.provider();
      r.durationSeconds = in.durationSeconds();
      r.transcript = in.transcript();
      l.getResources().add(r);
    }
    return editor(l);
  }

  /** Lesson ids of a course, for the exercise module's ownership checks. */
  @Transactional(readOnly = true)
  public boolean objectiveBelongsToLesson(UUID objectiveId, UUID lessonId) {
    return load(lessonId).getObjectives().stream().anyMatch(o -> o.id.equals(objectiveId));
  }

  @Transactional(readOnly = true)
  public void requireLesson(UUID lessonId) {
    load(lessonId);
  }

  // ------------------------------------------------------------------ helpers ---------

  private Lesson load(UUID id) {
    return lessons.findWithAncestors(id).orElseThrow(() -> ApiException.notFound("Lesson"));
  }

  private static boolean dependsOn(Lesson candidate, UUID target, Set<UUID> seen) {
    if (!seen.add(candidate.getId())) return false;
    for (Lesson p : candidate.getPrerequisites()) {
      if (p.getId().equals(target) || dependsOn(p, target, seen)) return true;
    }
    return false;
  }

  private static String objectiveCode(Lesson l, int n) {
    return ("L" + l.getId().toString().substring(0, 8) + ".O" + n + "." + UUID.randomUUID().toString().substring(0, 6)).toUpperCase(Locale.ROOT);
  }

  static String slugify(String title) {
    String s = Normalizer.normalize(title, Normalizer.Form.NFD)
        .replaceAll("\\p{M}", "")
        .toLowerCase(Locale.ROOT)
        .replace("ß", "ss")
        .replaceAll("[^a-z0-9]+", "-")
        .replaceAll("(^-|-$)", "");
    if (s.isEmpty()) s = "item";
    return s.length() > 60 ? s.substring(0, 60).replaceAll("-$", "") : s;
  }

  private static LessonEditor editor(Lesson l) {
    return new LessonEditor(
        l.getId(), l.getModule().getId(), l.getModule().getTitle(), l.getModule().getLevel().getCefrCode(),
        l.getSlug(), l.getTitle(), l.getSummary(), l.getExplanation(), l.getEstimatedMinutes(), l.getStatus(),
        l.getCompletionRule(), l.isSample(),
        l.getPrerequisites().stream().map(Lesson::getId).collect(Collectors.toSet()),
        l.getObjectives().stream().map(o -> new ObjectiveItem(o.id, o.code, o.description, o.skill)).toList(),
        l.getExamples().stream().map(e -> new ExampleItem(e.german, e.translationFr, e.translationAr, e.note)).toList(),
        l.getResources().stream()
            .map(r -> new ResourceItem(r.id, r.type.name(), r.title, r.url, r.provider, r.durationSeconds, r.transcript))
            .toList());
  }
}
