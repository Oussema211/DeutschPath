package com.deutschpath.billing;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Subscription settings. The Flouci / D17 accounts are where students send the monthly fee; they
 * are shown on the payment page. Leave one blank to hide that method.
 */
@Validated
@ConfigurationProperties(prefix = "app.billing")
public record BillingProperties(
    @Min(0) int trialDays,
    @Min(1) int priceMillimes,
    String flouciAccount,
    String flouciHolder,
    String d17Account,
    String d17Holder) {

  public boolean flouciEnabled() {
    return flouciAccount != null && !flouciAccount.isBlank();
  }

  public boolean d17Enabled() {
    return d17Account != null && !d17Account.isBlank();
  }
}
