package com.deutschpath.user;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

public final class ProfileDtos {
  private ProfileDtos() {}

  static final String GOALS = "AUSBILDUNG|STUDIUM|PFLEGE|FAMILY|EXAM|WORK|PERSONAL";

  public record ProfileResponse(
      UUID id,
      String email,
      String displayName,
      String uiLocale,
      String derjaScript,
      String learningGoal,
      Integer dailyMinutes,
      String targetLevel,
      LocalDate targetDate,
      UUID currentCourseId,
      UUID currentLevelId,
      boolean onboardingCompleted,
      Set<String> roles) {}

  public record UpdateProfileRequest(
      @NotBlank(message = "Name is required.") @Size(max = 80) String displayName,
      @NotNull @Pattern(regexp = "fr|ar|en", message = "Unsupported language.") String uiLocale,
      @NotNull @Pattern(regexp = "ARABIC|LATIN", message = "Unsupported script.") String derjaScript,
      @Pattern(regexp = GOALS, message = "Unknown goal.") String learningGoal,
      @Min(5) @Max(240) Integer dailyMinutes,
      @Pattern(regexp = "A1|A2|B1|B2|C1", message = "Unknown level.") String targetLevel,
      @Future(message = "Target date must be in the future.") LocalDate targetDate) {}

  public record OnboardingRequest(
      @NotNull(message = "Choose a goal.") @Pattern(regexp = GOALS, message = "Unknown goal.") String learningGoal,
      @NotNull(message = "Choose a daily time.") @Min(5) @Max(240) Integer dailyMinutes,
      @NotNull(message = "Choose a starting level.") @Pattern(regexp = "A0|A1", message = "Start at A0 or A1.")
          String startLevel,
      @Pattern(regexp = "A1|A2|B1|B2|C1", message = "Unknown level.") String targetLevel,
      @Future(message = "Target date must be in the future.") LocalDate targetDate) {}
}
