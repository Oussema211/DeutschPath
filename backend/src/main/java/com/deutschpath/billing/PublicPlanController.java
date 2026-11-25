package com.deutschpath.billing;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public offer (no sign-in): visitors and new students must see the trial length and the monthly
 * price before they create an account.
 */
@RestController
@Tag(name = "Subscription")
class PublicPlanController {
  private final BillingProperties props;

  PublicPlanController(BillingProperties props) {
    this.props = props;
  }

  record Plan(int trialDays, int priceMillimes) {}

  @GetMapping("/api/public/plan")
  @Operation(summary = "Free-trial length and monthly price (public)")
  Plan plan() {
    return new Plan(props.trialDays(), props.priceMillimes());
  }
}
