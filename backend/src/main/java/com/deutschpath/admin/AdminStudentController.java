package com.deutschpath.admin;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.dashboard.DashboardDtos.Progress;
import com.deutschpath.dashboard.DashboardService;
import com.deutschpath.user.UserAccountService;
import com.deutschpath.user.UserAccountService.Account;
import com.deutschpath.user.UserAccountService.StudentPage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Staff review of student progress. This is the ONLY place where a student id comes from the path,
 * and it is reachable only by TEACHER/ADMIN (URL rule + method security).
 */
@RestController
@RequestMapping("/api/admin/students")
@PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
@Tag(name = "Admin · students")
@SecurityRequirement(name = "bearer")
public class AdminStudentController {
  private final UserAccountService accounts;
  private final DashboardService dashboard;

  public AdminStudentController(UserAccountService accounts, DashboardService dashboard) {
    this.accounts = accounts;
    this.dashboard = dashboard;
  }

  public record StudentDetail(UUID id, String email, String displayName, boolean onboardingCompleted, Progress progress) {}

  @GetMapping
  @Operation(summary = "Search students by name or email (paged)")
  public StudentPage list(
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "25") int size) {
    return accounts.searchStudents(q, page, size);
  }

  @GetMapping("/{id}")
  @Operation(summary = "One student's progress (read-only)")
  public StudentDetail detail(@PathVariable UUID id) {
    Account a = accounts.findStudent(id).orElseThrow(() -> ApiException.notFound("Student"));
    return new StudentDetail(a.id(), a.email(), a.displayName(), a.onboardingCompleted(), dashboard.progress(a.id()));
  }
}
