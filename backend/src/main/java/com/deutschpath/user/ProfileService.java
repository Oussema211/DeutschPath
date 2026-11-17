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
