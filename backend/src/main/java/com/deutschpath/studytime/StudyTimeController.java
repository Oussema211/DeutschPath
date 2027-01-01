package com.deutschpath.studytime;

import com.deutschpath.common.security.CurrentUser;
import com.deutschpath.studytime.StudyTimeService.StudyTime;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/student/study-time")
@Tag(name = "Study time")
@SecurityRequirement(name = "bearer")
public class StudyTimeController {
  private final StudyTimeService service;
  private final CurrentUser currentUser;

  public StudyTimeController(StudyTimeService service, CurrentUser currentUser) {
    this.service = service;
    this.currentUser = currentUser;
  }

  public record Slice(@NotNull @Min(1) @Max(StudyTimeService.MAX_SLICE_SECONDS) Integer seconds) {}

  @GetMapping
  @Operation(summary = "My active study time: today, last 7 days, total and daily goal")
  public StudyTime get() {
    return service.summary(currentUser.id());
  }

  @PostMapping
  @Operation(summary = "Report active seconds since the last report (capped by the real elapsed time)")
  public StudyTime record(@Valid @RequestBody Slice slice) {
    return service.record(currentUser.id(), slice.seconds());
  }
}
