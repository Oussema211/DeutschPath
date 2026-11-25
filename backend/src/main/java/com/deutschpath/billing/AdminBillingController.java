package com.deutschpath.billing;

import com.deutschpath.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Payment review. Money decisions are ADMIN-only (teachers cannot activate accounts). */
@RestController
@RequestMapping("/api/admin/billing")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin · Payments")
class AdminBillingController {
  private final BillingService billing;
  private final CurrentUser currentUser;

  AdminBillingController(BillingService billing, CurrentUser currentUser) {
    this.billing = billing;
    this.currentUser = currentUser;
  }

  record ApproveRequest(@Min(1) @Max(12) Integer months, @Size(max = 500) String note) {}

  record RejectRequest(@NotNull @Size(min = 3, max = 500) String note) {}

  record GrantRequest(@Min(1) @Max(366) int days) {}

  @GetMapping("/requests")
  @Operation(summary = "Payment requests (PENDING by default, or APPROVED / REJECTED / ALL)")
  List<BillingService.AdminRequest> requests(@RequestParam(defaultValue = "PENDING") String status) {
    return billing.requests(status);
  }

  @GetMapping("/requests/{id}/proof")
  @Operation(summary = "The uploaded screenshot")
  ResponseEntity<byte[]> proof(@PathVariable UUID id) {
    BillingService.Proof p = billing.proof(id);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(p.mime()))
        .cacheControl(CacheControl.noStore())
        .header("Content-Disposition", "inline")
        .header("X-Content-Type-Options", "nosniff")
        .body(p.data());
  }

  @PostMapping("/requests/{id}/approve")
  @Operation(summary = "Approve: extends the student's access by the paid months")
  BillingService.AdminRequest approve(@PathVariable UUID id, @Valid @RequestBody(required = false) ApproveRequest req) {
    return billing.approve(id, currentUser.id(), req == null ? null : req.months(), req == null ? null : req.note());
  }

  @PostMapping("/requests/{id}/reject")
  @Operation(summary = "Reject with a reason shown to the student")
  BillingService.AdminRequest reject(@PathVariable UUID id, @Valid @RequestBody RejectRequest req) {
    return billing.reject(id, currentUser.id(), req.note());
  }

  @GetMapping("/students/{userId}")
  @Operation(summary = "A student's subscription")
  BillingService.Status student(@PathVariable UUID userId) {
    return billing.status(userId);
  }

  @PostMapping("/students/{userId}/grant")
  @Operation(summary = "Give free days of access (gift or correction)")
  BillingService.Status grant(@PathVariable UUID userId, @Valid @RequestBody GrantRequest req) {
    return billing.grantDays(userId, req.days());
  }
}
