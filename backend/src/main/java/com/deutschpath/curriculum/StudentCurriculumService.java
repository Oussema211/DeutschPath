package com.deutschpath.curriculum;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.curriculum.CurriculumDtos.CourseDetail;
import com.deutschpath.curriculum.CurriculumDtos.CourseItem;
import com.deutschpath.curriculum.CurriculumDtos.Counts;
import com.deutschpath.curriculum.CurriculumDtos.LessonDetail;
import com.deutschpath.curriculum.CurriculumDtos.LessonItem;
import com.deutschpath.curriculum.CurriculumDtos.LevelItem;
import com.deutschpath.curriculum.CurriculumDtos.LevelRef;
import com.deutschpath.curriculum.CurriculumDtos.ModuleItem;
import com.deutschpath.curriculum.CurriculumDtos.ModuleLessons;
import com.deutschpath.curriculum.CurriculumDtos.Neighbor;
import com.deutschpath.curriculum.CurriculumDtos.PrerequisiteRef;
import com.deutschpath.curriculum.CurriculumSpi.ActivitySummary;
import com.deutschpath.curriculum.CurriculumSpi.LessonActivityProvider;
import com.deutschpath.curriculum.CurriculumSpi.LessonStateProvider;
import com.deutschpath.curriculum.CurriculumViews.CourseStructure;
import com.deutschpath.curriculum.CurriculumViews.LessonContent;
import com.deutschpath.curriculum.CurriculumViews.LessonNode;
import com.deutschpath.curriculum.CurriculumViews.LessonState;
import com.deutschpath.curriculum.CurriculumViews.LevelNode;
import com.deutschpath.curriculum.CurriculumViews.ModuleNode;
import com.deutschpath.curriculum.CurriculumViews.StudentCourseView;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Builds the student's view of the curriculum: content + their own lesson states. */
@Service
@Transactional(readOnly = true)
public class StudentCurriculumService {
  private final CurriculumQueryService query;
  private final LessonStateProvider states;
  private final ObjectProvider<LessonActivityProvider> activities;
  private final com.deutschpath.billing.BillingService billing;

  public StudentCurriculumService(
      CurriculumQueryService query,
      LessonStateProvider states,
      ObjectProvider<LessonActivityProvider> activities,
      com.deutschpath.billing.BillingService billing) {
    this.billing = billing;
    this.query = query;
    this.states = states;
    this.activities = activities;
  }

  public List<CourseItem> courses(UUID userId) {
    return query.publishedCourses().stream()
        .map(c -> {
          StudentCourseView v = states.viewFor(userId, c);
          return new CourseItem(
              c.id(), c.slug(), c.title(), c.description(), c.sample(), levels(c, v), counts(c.lessons(), v));
        })
        .toList();
  }

  public CourseDetail course(UUID userId, UUID courseId) {
    CourseStructure c = query.course(courseId);
    StudentCourseView v = states.viewFor(userId, c);
    return new CourseDetail(
        c.id(), c.slug(), c.title(), c.description(), c.sample(), levels(c, v), modules(c, v),
        counts(c.lessons(), v), v.nextLessonId());
  }

  public List<ModuleItem> modules(UUID userId, UUID courseId) {
    CourseStructure c = query.course(courseId);
    return modules(c, states.viewFor(userId, c));
  }

  public ModuleLessons moduleLessons(UUID userId, UUID moduleId) {
    CourseStructure c = query.courseOfModule(moduleId);
    StudentCourseView v = states.viewFor(userId, c);
    ModuleNode m = c.modules().stream().filter(x -> x.id().equals(moduleId)).findFirst().orElseThrow();
    List<LessonItem> items =
        c.lessonsOf(moduleId).stream()
            .map(l -> new LessonItem(
                l.id(), l.slug(), l.title(), l.summary(), l.estimatedMinutes(), l.position(),
                v.stateOf(l.id()), v.bestScores().get(l.id()), l.id().equals(v.nextLessonId()), l.sample(), l.kind()))
            .toList();
    return new ModuleLessons(c.id(), moduleItem(c, m, v), items);
  }

  public LessonDetail lesson(UUID userId, UUID lessonId) {
    CourseStructure c = query.courseOfLesson(lessonId);
    StudentCourseView v = states.viewFor(userId, c);
    LessonNode l = c.lesson(lessonId);
    if (l == null) throw ApiException.notFound("Lesson");
    LessonState state = v.stateOf(lessonId);
    boolean subscriptionRequired = !billing.hasAccess(userId);
    boolean locked = state == LessonState.LOCKED || subscriptionRequired;

    List<PrerequisiteRef> prereqs =
        l.prerequisiteIds().stream()
            .map(c::lesson)
            .filter(java.util.Objects::nonNull)
            .map(p -> new PrerequisiteRef(p.id(), p.title(), v.stateOf(p.id()) == LessonState.COMPLETED))
            .toList();

    LessonContent content = locked ? null : query.content(lessonId);
    LessonActivityProvider provider = activities.getIfAvailable();
    ActivitySummary activity = locked || provider == null ? null : provider.summaryFor(userId, lessonId);

    int index = c.lessons().indexOf(l);
    Neighbor prev = index > 0 ? neighbor(c.lessons().get(index - 1), v) : null;
    Neighbor next = index < c.lessons().size() - 1 ? neighbor(c.lessons().get(index + 1), v) : null;

    return new LessonDetail(
        l.id(), l.slug(), l.title(), l.summary(), l.estimatedMinutes(), state, locked, l.sample(),
        l.completionRule(), c.id(), c.title(), moduleItem(c, l.module(), v), prereqs,
        content == null ? null : content.explanation(),
        content == null ? null : content.objectives(),
        content == null ? null : content.examples(),
        content == null ? null : content.resources(),
        activity, prev, next, subscriptionRequired, l.kind());
  }

  private static Neighbor neighbor(LessonNode n, StudentCourseView v) {
    return new Neighbor(n.id(), n.title(), v.stateOf(n.id()));
  }

  private static List<LevelItem> levels(CourseStructure c, StudentCourseView v) {
    return c.levels().stream()
        .map(lv -> new LevelItem(lv.id(), lv.cefr(), lv.title(), lv.description(), lv.position(),
            counts(c.lessons().stream().filter(l -> l.module().level().id().equals(lv.id())).toList(), v)))
        .toList();
  }

  private static List<ModuleItem> modules(CourseStructure c, StudentCourseView v) {
    return c.modules().stream().map(m -> moduleItem(c, m, v)).toList();
  }

  private static ModuleItem moduleItem(CourseStructure c, ModuleNode m, StudentCourseView v) {
    List<LessonNode> lessons = c.lessonsOf(m.id());
    LevelNode lv = m.level();
    return new ModuleItem(
        m.id(), m.slug(), m.title(), m.description(), m.position(),
        new LevelRef(lv.id(), lv.cefr(), lv.title()), counts(lessons, v), moduleState(lessons, v),
        lessons.stream().mapToInt(LessonNode::estimatedMinutes).sum());
  }

  /** COMPLETED if all done, LOCKED if nothing reachable, IN_PROGRESS if started, else AVAILABLE. */
  static LessonState moduleState(List<LessonNode> lessons, StudentCourseView v) {
    if (lessons.isEmpty()) return LessonState.LOCKED;
    List<LessonState> s = lessons.stream().map(l -> v.stateOf(l.id())).toList();
    if (s.stream().allMatch(x -> x == LessonState.COMPLETED)) return LessonState.COMPLETED;
    if (s.stream().allMatch(x -> x == LessonState.LOCKED)) return LessonState.LOCKED;
    if (s.stream().anyMatch(x -> x == LessonState.COMPLETED || x == LessonState.IN_PROGRESS)) {
      return LessonState.IN_PROGRESS;
    }
    return LessonState.AVAILABLE;
  }

  private static Counts counts(List<LessonNode> lessons, StudentCourseView v) {
    int done = (int) lessons.stream().filter(l -> v.stateOf(l.id()) == LessonState.COMPLETED).count();
    return new Counts(done, lessons.size());
  }
}
