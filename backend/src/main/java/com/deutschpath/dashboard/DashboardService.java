package com.deutschpath.dashboard;

import com.deutschpath.curriculum.CurriculumQueryService;
import com.deutschpath.curriculum.CurriculumSpi.LessonStateProvider;
import com.deutschpath.curriculum.CurriculumViews.CourseStructure;
import com.deutschpath.curriculum.CurriculumViews.LessonNode;
import com.deutschpath.curriculum.CurriculumViews.LessonState;
import com.deutschpath.curriculum.CurriculumViews.ModuleNode;
import com.deutschpath.curriculum.CurriculumViews.ObjectiveView;
import com.deutschpath.curriculum.CurriculumViews.StudentCourseView;
import com.deutschpath.dashboard.DashboardDtos.Activity;
import com.deutschpath.dashboard.DashboardDtos.CompletedLesson;
import com.deutschpath.dashboard.DashboardDtos.CourseRef;
import com.deutschpath.dashboard.DashboardDtos.Dashboard;
import com.deutschpath.dashboard.DashboardDtos.LessonToReview;
import com.deutschpath.dashboard.DashboardDtos.LevelProgress;
import com.deutschpath.dashboard.DashboardDtos.LevelRef;
import com.deutschpath.dashboard.DashboardDtos.ModuleProgress;
import com.deutschpath.dashboard.DashboardDtos.NextLesson;
import com.deutschpath.dashboard.DashboardDtos.Objectives;
import com.deutschpath.dashboard.DashboardDtos.Overall;
import com.deutschpath.dashboard.DashboardDtos.Progress;
import com.deutschpath.dashboard.DashboardDtos.Revision;
import com.deutschpath.dashboard.DashboardDtos.WeakArea;
import com.deutschpath.exercise.ExerciseQueries;
import com.deutschpath.notification.NotificationService;
import com.deutschpath.progress.AchievementService;
import com.deutschpath.progress.ProgressQueries;
import com.deutschpath.progress.ProgressQueries.LessonActivity;
import com.deutschpath.user.ProfileDtos.ProfileResponse;
import com.deutschpath.user.ProfileService;
import com.deutschpath.vocabulary.VocabularyService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Aggregates the student's real data into dashboard / progress / revision views. */
@Service
@Transactional(readOnly = true)
public class DashboardService {
  /** Day boundaries for streaks follow the learners' time zone. */
  static final ZoneId ZONE = ZoneId.of("Africa/Tunis");

  private final ProfileService profiles;
  private final CurriculumQueryService curriculum;
  private final LessonStateProvider states;
  private final ProgressQueries progress;
  private final ExerciseQueries exercises;
  private final VocabularyService vocabulary;
  private final AchievementService achievements;
  private final NotificationService notifications;
  private final Clock clock;

  public DashboardService(
      ProfileService profiles,
      CurriculumQueryService curriculum,
      LessonStateProvider states,
      ProgressQueries progress,
      ExerciseQueries exercises,
      VocabularyService vocabulary,
      AchievementService achievements,
      NotificationService notifications,
      Clock clock) {
    this.profiles = profiles;
    this.curriculum = curriculum;
    this.states = states;
    this.progress = progress;
    this.exercises = exercises;
    this.vocabulary = vocabulary;
    this.achievements = achievements;
    this.notifications = notifications;
    this.clock = clock;
  }

  public Dashboard dashboard(UUID userId) {
    ProfileResponse profile = profiles.get(userId);
    Optional<CourseStructure> course = curriculum.courseIfPublished(profile.currentCourseId());
    StudentCourseView view = course.map(c -> states.viewFor(userId, c)).orElse(null);
    List<LessonActivity> activity = progress.lessonActivity(userId);

    NextLesson next = null;
    ModuleProgress module = null;
    LevelRef level = null;
    if (course.isPresent()) {
      CourseStructure c = course.get();
      level = c.levels().stream().filter(l -> l.id().equals(profile.currentLevelId()))
          .findFirst().map(l -> new LevelRef(l.id(), l.cefr(), l.title())).orElse(null);
      LessonNode n = view.nextLessonId() == null ? null : c.lesson(view.nextLessonId());
      if (n != null) {
        LessonState st = view.stateOf(n.id());
        next = new NextLesson(n.id(), n.title(), n.summary(), n.estimatedMinutes(), st.name(),
            n.module().title(), n.module().level().cefr(),
            st == LessonState.IN_PROGRESS ? "IN_PROGRESS" : view.states().containsValue(LessonState.COMPLETED) ? "NEXT_IN_PATH" : "START");
        level = level != null ? level : new LevelRef(n.module().level().id(), n.module().level().cefr(), n.module().level().title());
        ModuleNode m = n.module();
        List<LessonNode> ml = c.lessonsOf(m.id());
        module = new ModuleProgress(m.id(), m.title(), m.level().cefr(),
            (int) ml.stream().filter(l -> view.stateOf(l.id()) == LessonState.COMPLETED).count(), ml.size());
      }
    }

    return new Dashboard(
        profile.displayName(),
        profile.onboardingCompleted(),
        course.map(c -> new CourseRef(c.id(), c.title(), c.sample())).orElse(null),
        level,
        course.map(c -> overall(c, view)).orElse(new Overall(0, 0, 0)),
        next,
        module,
        weakAreas(userId, course.orElse(null), 3),
        progress.skills(userId),
        vocabulary.stats(userId),
        recentActivity(userId, course.orElse(null), activity, 6),
        streak(activeDays(userId, activity)),
        profile.dailyMinutes() == null ? 0 : profile.dailyMinutes(),
        achievements.list(userId),
        notifications.unreadCount(userId));
  }

  public Progress progress(UUID userId) {
    ProfileResponse profile = profiles.get(userId);
    Optional<CourseStructure> course = curriculum.courseIfPublished(profile.currentCourseId());
    List<LessonActivity> activity = progress.lessonActivity(userId);
    TreeSet<LocalDate> days = activeDays(userId, activity);

    List<LevelProgress> levels = List.of();
    List<CompletedLesson> completed = List.of();
    Objectives objectives = new Objectives(0, 0);
    Overall overall = new Overall(0, 0, 0);
    if (course.isPresent()) {
      CourseStructure c = course.get();
      StudentCourseView v = states.viewFor(userId, c);
      overall = overall(c, v);
      levels = c.levels().stream().map(lv -> {
        List<LessonNode> ls = c.lessons().stream().filter(l -> l.module().level().id().equals(lv.id())).toList();
        return new LevelProgress(lv.cefr(), lv.title(),
            (int) ls.stream().filter(l -> v.stateOf(l.id()) == LessonState.COMPLETED).count(), ls.size());
      }).toList();
      Map<UUID, LessonActivity> byLesson = new HashMap<>();
      activity.forEach(a -> byLesson.put(a.lessonId(), a));
      completed = c.lessons().stream()
          .filter(l -> v.stateOf(l.id()) == LessonState.COMPLETED && byLesson.containsKey(l.id()))
          .map(l -> new CompletedLesson(l.id(), l.title(), l.module().level().cefr(),
              byLesson.get(l.id()).bestScore(), byLesson.get(l.id()).completedAt()))
          .sorted(Comparator.comparing(CompletedLesson::completedAt, Comparator.nullsLast(Comparator.reverseOrder())))
          .toList();
      List<UUID> studied = c.lessons().stream().map(LessonNode::id)
          .filter(id -> v.stateOf(id) == LessonState.COMPLETED || v.stateOf(id) == LessonState.IN_PROGRESS).toList();
      int totalObjectives = studied.stream().mapToInt(id -> curriculum.content(id).objectives().size()).sum();
      objectives = new Objectives(exercises.masteredObjectives(userId, studied).size(), totalObjectives);
    }

    List<Activity> assessments = exercises.recentAttempts(userId, 20).stream()
        .map(a -> new Activity("ASSESSMENT", a.assessmentTitle(), a.submittedAt(), a.scorePercent(), a.lessonId()))
        .toList();
    Instant since = LocalDate.now(clock.withZone(ZONE)).minusDays(90).atStartOfDay(ZONE).toInstant();
    return new Progress(
        course.map(c -> new CourseRef(c.id(), c.title(), c.sample())).orElse(null),
        overall, levels, completed, progress.skills(userId), objectives,
        weakAreas(userId, course.orElse(null), 10), assessments, vocabulary.stats(userId),
        days.stream().filter(d -> !d.atStartOfDay(ZONE).toInstant().isBefore(since)).toList(),
        streak(days), achievements.list(userId));
  }

  public Revision revision(UUID userId) {
    ProfileResponse profile = profiles.get(userId);
    Optional<CourseStructure> course = curriculum.courseIfPublished(profile.currentCourseId());
    List<LessonToReview> toReview = new ArrayList<>();
    if (course.isPresent()) {
      CourseStructure c = course.get();
      for (LessonActivity a : progress.lessonActivity(userId)) {
        LessonNode l = c.lesson(a.lessonId());
        if (l == null || !"COMPLETED".equals(a.status())) continue;
        if (a.bestScore() != null && a.bestScore() < 90) {
          toReview.add(new LessonToReview(l.id(), l.title(), a.bestScore(), "LOW_SCORE"));
        } else if (a.completedAt() != null
            && a.completedAt().isBefore(Instant.now(clock).minus(Duration.ofDays(14)))) {
          toReview.add(new LessonToReview(l.id(), l.title(), a.bestScore(), "NOT_SEEN_RECENTLY"));
        }
      }
    }
    return new Revision(
        vocabulary.stats(userId),
        weakAreas(userId, course.orElse(null), 10),
        toReview.stream().limit(5).toList(),
        vocabulary.recentSessions(userId, 5));
  }

  // ------------------------------------------------------------------ helpers -----------

  private static Overall overall(CourseStructure c, StudentCourseView v) {
    int total = c.lessons().size();
    int done = (int) c.lessons().stream().filter(l -> v.stateOf(l.id()) == LessonState.COMPLETED).count();
    return new Overall(done, total, total == 0 ? 0 : Math.round(done * 100f / total));
  }

  private List<WeakArea> weakAreas(UUID userId, CourseStructure course, int limit) {
    List<WeakArea> out = new ArrayList<>();
    for (ProgressQueries.OpenError e : progress.openErrors(userId, limit)) {
      UUID lessonId = e.lastExerciseId() == null ? null : exercises.lessonOf(e.lastExerciseId()).orElse(null);
      LessonNode lesson = course == null || lessonId == null ? null : course.lesson(lessonId);
      String objective = null;
      if (lesson != null && e.objectiveId() != null) {
        ObjectiveView o = curriculum.objectivesOf(lesson.id()).get(e.objectiveId());
        objective = o == null ? null : o.description();
      }
      out.add(new WeakArea(e.tag(), ErrorTagLabels.label(e.tag()), e.occurrences(), e.lastSeenAt(), objective,
          lesson == null ? null : lesson.id(), lesson == null ? null : lesson.title()));
    }
    return out;
  }

  private List<Activity> recentActivity(UUID userId, CourseStructure course, List<LessonActivity> lessons, int limit) {
    List<Activity> items = new ArrayList<>();
    for (LessonActivity a : lessons) {
      LessonNode l = course == null ? null : course.lesson(a.lessonId());
      String title = l == null ? "Leçon" : l.title();
      if (a.completedAt() != null) items.add(new Activity("LESSON_COMPLETED", title, a.completedAt(), a.bestScore(), a.lessonId()));
      items.add(new Activity("LESSON_STARTED", title, a.startedAt(), null, a.lessonId()));
    }
    exercises.recentAttempts(userId, limit).forEach(a ->
        items.add(new Activity(a.passed() ? "ASSESSMENT_PASSED" : "ASSESSMENT_FAILED", a.assessmentTitle(),
            a.submittedAt(), a.scorePercent(), a.lessonId())));
    vocabulary.recentSessions(userId, limit).stream().filter(s -> s.completedAt() != null).forEach(s ->
        items.add(new Activity("REVISION_COMPLETED", s.itemsReviewed() + " cartes révisées", s.completedAt(), null, null)));
    return items.stream().sorted(Comparator.comparing(Activity::at).reversed()).limit(limit).toList();
  }

  private TreeSet<LocalDate> activeDays(UUID userId, List<LessonActivity> lessons) {
    Instant since = Instant.now(clock).minus(Duration.ofDays(400));
    TreeSet<LocalDate> days = new TreeSet<>();
    exercises.answerTimestamps(userId, since).forEach(t -> days.add(t.atZone(ZONE).toLocalDate()));
    lessons.forEach(l -> {
      if (l.completedAt() != null) days.add(l.completedAt().atZone(ZONE).toLocalDate());
    });
    vocabulary.recentSessions(userId, 50).forEach(s -> days.add(s.startedAt().atZone(ZONE).toLocalDate()));
    return days;
  }

  /** Consecutive active days ending today (or yesterday, so the streak survives until tonight). */
  int streak(Set<LocalDate> days) {
    LocalDate today = LocalDate.now(clock.withZone(ZONE));
    LocalDate cursor = days.contains(today) ? today : today.minusDays(1);
    int n = 0;
    while (days.contains(cursor)) {
      n++;
      cursor = cursor.minusDays(1);
    }
    return n;
  }
}
