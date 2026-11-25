package com.deutschpath.billing;

import com.deutschpath.common.error.ApiException;
import com.deutschpath.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/billing")
@Tag(name = "Subscription")
class BillingController {
  private final BillingService billing;
  private final CurrentUser currentUser;

  BillingController(BillingService billing, CurrentUser currentUser) {
    this.billing = billing;
    this.currentUser = currentUser;
  }

  @GetMapping("/status")
  @Operation(summary = "My trial / subscription status and how to pay")
  BillingService.Status status() {
    return billing.status(currentUser.id());
  }

  @GetMapping("/payments")
  @Operation(summary = "My payment requests")
  List<BillingService.PaymentView> payments() {
    return billing.history(currentUser.id());
  }

  /** Body: the screenshot itself (image/jpeg, image/png or image/webp, max 5 MB). */
  @PostMapping(value = "/payments", consumes = {"image/jpeg", "image/png", "image/webp"})
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Send the screenshot of my Flouci / D17 payment for review")
  BillingService.PaymentView submit(
      @RequestParam @Pattern(regexp = "FLOUCI|D17") String method,
      @RequestParam(defaultValue = "1") @Min(1) @Max(12) int months,
      @RequestParam(required = false) @Size(max = 80) String reference,
      HttpServletRequest request) {
    return billing.submit(currentUser.id(), method, months, reference, readBounded(request));
  }

  private static byte[] readBounded(HttpServletRequest request) {
    int max = BillingService.MAX_PROOF_BYTES;
    if (request.getContentLengthLong() > max) {
      throw ApiException.badRequest("PROOF_TOO_LARGE", "The screenshot must be 5 MB or less.");
    }
    try (InputStream in = request.getInputStream()) {
      byte[] data = in.readNBytes(max + 1);
      if (data.length > max) throw ApiException.badRequest("PROOF_TOO_LARGE", "The screenshot must be 5 MB or less.");
      return data;
    } catch (IOException e) {
      throw ApiException.badRequest("INVALID_PROOF", "Could not read the screenshot.");
    }
  }
}
