package com.deutschpath.user;

import com.deutschpath.common.security.CurrentUser;
import com.deutschpath.user.ProfileDtos.OnboardingRequest;
import com.deutschpath.user.ProfileDtos.ProfileResponse;
import com.deutschpath.user.ProfileDtos.UpdateProfileRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** "/api/student/..." always means the authenticated student; there is no id in the path. */
@RestController
@RequestMapping("/api/student")
@Tag(name = "Student profile")
@SecurityRequirement(name = "bearer")
public class ProfileController {
  private final ProfileService profiles;
  private final CurrentUser currentUser;

  public ProfileController(ProfileService profiles, CurrentUser currentUser) {
    this.profiles = profiles;
    this.currentUser = currentUser;
  }

  @GetMapping("/profile")
  @Operation(summary = "Get my profile")
  public ProfileResponse get() {
    return profiles.get(currentUser.id());
  }

  @PutMapping("/profile")
  @Operation(summary = "Update my profile")
  public ProfileResponse update(@Valid @RequestBody UpdateProfileRequest req) {
    return profiles.update(currentUser.id(), req);
  }

  @PostMapping("/onboarding")
  @Operation(summary = "Save onboarding answers and place me in the curriculum")
  public ProfileResponse onboarding(@Valid @RequestBody OnboardingRequest req) {
    return profiles.completeOnboarding(currentUser.id(), req);
  }
}
