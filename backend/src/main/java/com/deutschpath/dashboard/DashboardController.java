package com.deutschpath.dashboard;

import com.deutschpath.common.security.CurrentUser;
import com.deutschpath.dashboard.DashboardDtos.Dashboard;
import com.deutschpath.dashboard.DashboardDtos.Progress;
import com.deutschpath.dashboard.DashboardDtos.Revision;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/student")
@Tag(name = "Student dashboard")
@SecurityRequirement(name = "bearer")
public class DashboardController {
  private final DashboardService service;
  private final CurrentUser currentUser;

  public DashboardController(DashboardService service, CurrentUser currentUser) {
    this.service = service;
    this.currentUser = currentUser;
  }

  @GetMapping("/dashboard")
  @Operation(summary = "Today: next lesson, current module, weak areas, vocabulary, recent activity")
  public Dashboard dashboard() {
    return service.dashboard(currentUser.id());
  }

  @GetMapping("/progress")
  @Operation(summary = "My learning analytics")
  public Progress progress() {
    return service.progress(currentUser.id());
  }

  @GetMapping("/revision")
  @Operation(summary = "What I should revise: due vocabulary, repeated mistakes, lessons to review")
  public Revision revision() {
    return service.revision(currentUser.id());
  }
}
