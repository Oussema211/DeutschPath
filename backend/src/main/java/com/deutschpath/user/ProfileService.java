package com.deutschpath.user;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.curriculum.CurriculumQueryService;
import com.deutschpath.user.ProfileDtos.OnboardingRequest;
import com.deutschpath.user.ProfileDtos.ProfileResponse;
import com.deutschpath.user.ProfileDtos.UpdateProfileRequest;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Profile of the CURRENT user only — callers pass the id from the verified token. */
@Service
public class ProfileService {
  private final StudentProfileRepository profiles;
  private final UserRepository users;
  private final CurriculumQueryService curriculum;
  private final Clock clock;

  public ProfileService(
      StudentProfileRepository profiles,
      UserRepository users,
      CurriculumQueryService curriculum,
      Clock clock) {
    this.profiles = profiles;
    this.users = users;
    this.curriculum = curriculum;
    this.clock = clock;
  }

  /** Where a student currently is in the curriculum (null ids when not placed yet). */
  public record Placement(UUID courseId, UUID levelId, String displayName, String uiLocale, String derjaScript) {}

  @Transactional(readOnly = true)
  public ProfileResponse get(UUID userId) {
    return toResponse(load(userId));
  }

  @Transactional(readOnly = true)
  public Placement placement(UUID userId) {
    StudentProfile p = load(userId);
    return new Placement(
        p.getCurrentCourseId(), p.getCurrentLevelId(), p.getDisplayName(), p.getUiLocale(), p.getDerjaScript().name());
  }

  @Transactional(readOnly = true)
  public Optional<String> displayName(UUID userId) {
    return profiles.findById(userId).map(StudentProfile::getDisplayName);
  }

  @Transactional
  public ProfileResponse updateLocale(UUID userId, String uiLocale) {
    StudentProfile p = load(userId);
    p.setUiLocale(uiLocale);
    return toResponse(p);
  }

  @Transactional
  public ProfileResponse update(UUID userId, UpdateProfileRequest req) {
    StudentProfile p = load(userId);
    p.setDisplayName(req.displayName().trim());
    p.setUiLocale(req.uiLocale());
    p.setDerjaScript(StudentProfile.DerjaScript.valueOf(req.derjaScript()));
    p.setLearningGoal(req.learningGoal() == null ? null : StudentProfile.LearningGoal.valueOf(req.learningGoal()));
    p.setDailyMinutes(req.dailyMinutes() == null ? null : req.dailyMinutes().shortValue());
    p.setTargetLevel(req.targetLevel());
    p.setTargetDate(req.targetDate());
    return toResponse(p);
  }

  /**
   * Saves the onboarding answers and places the student in the first published course at the
   * self-declared starting level. (An adaptive placement test will refine this later.)
   */
  @Transactional
  public ProfileResponse completeOnboarding(UUID userId, OnboardingRequest req) {
    StudentProfile p = load(userId);
    p.setLearningGoal(StudentProfile.LearningGoal.valueOf(req.learningGoal()));
    p.setDailyMinutes(req.dailyMinutes().shortValue());
    p.setTargetLevel(req.targetLevel());
    p.setTargetDate(req.targetDate());
    curriculum.defaultPlacement(req.startLevel()).ifPresent(pl -> p.placeIn(pl.courseId(), pl.levelId()));
    p.markOnboardingCompleted(Instant.now(clock));
    return toResponse(p);
  }

  /**
   * Applies a placement-test result: moves the student to the matching level (never above what the
   * course offers). Lessons of lower levels become unlocked through the access rules.
   */
  @Transactional
  public Optional<CurriculumQueryService.Placement> applyPlacement(UUID userId, String cefr) {
    StudentProfile p = load(userId);
    Optional<CurriculumQueryService.Placement> placement = curriculum.placementAtOrBelow(cefr);
    placement.ifPresent(pl -> p.placeIn(pl.courseId(), pl.levelId()));
    return placement;
  }

  /**
   * After a passed level exam: moves the student to {@code nextLevelId} of {@code courseId}, but
   * never down (a student already placed higher, e.g. by the placement test, stays where they are).
   *
   * @param examLevelPosition position of the level whose exam was passed
   * @param currentLevelPosition position of the student's current level in that course (0 if none)
   * @return true when the level changed
   */
  @Transactional
  public boolean advanceAfterExam(UUID userId, UUID courseId, UUID nextLevelId, int examLevelPosition, int currentLevelPosition) {
    StudentProfile p = profiles.findById(userId).orElse(null);
    if (p == null || nextLevelId == null) return false;
    boolean sameCourse = p.getCurrentCourseId() == null || p.getCurrentCourseId().equals(courseId);
    if (sameCourse && currentLevelPosition > examLevelPosition) return false;
    if (nextLevelId.equals(p.getCurrentLevelId())) return false;
    p.placeIn(courseId, nextLevelId);
    return true;
  }

  private StudentProfile load(UUID userId) {
    return profiles.findById(userId).orElseThrow(() -> ApiException.notFound("Profile"));
  }

  private ProfileResponse toResponse(StudentProfile p) {
    User u = users.findById(p.getUserId()).orElseThrow(() -> ApiException.notFound("User"));
    return new ProfileResponse(
        p.getUserId(),
        u.getEmail(),
        p.getDisplayName(),
        p.getUiLocale(),
        p.getDerjaScript().name(),
        p.getLearningGoal() == null ? null : p.getLearningGoal().name(),
        p.getDailyMinutes() == null ? null : p.getDailyMinutes().intValue(),
        p.getTargetLevel(),
        p.getTargetDate(),
        p.getCurrentCourseId(),
        p.getCurrentLevelId(),
        p.isOnboardingCompleted(),
        u.roleNames());
  }
}
