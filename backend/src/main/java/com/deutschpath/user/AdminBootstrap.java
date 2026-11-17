package com.deutschpath.user;

import com.deutschpath.common.config.AppProperties;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Creates the first ADMIN account from BOOTSTRAP_ADMIN_EMAIL / BOOTSTRAP_ADMIN_PASSWORD when set
 * and the email does not exist yet. No credentials are ever hardcoded.
 */
@Component
class AdminBootstrap implements ApplicationRunner {
  private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);
  private final AppProperties props;
  private final UserAccountService accounts;

  AdminBootstrap(AppProperties props, UserAccountService accounts) {
    this.props = props;
    this.accounts = accounts;
  }

  @Override
  public void run(ApplicationArguments args) {
    AppProperties.BootstrapAdmin admin = props.bootstrapAdmin();
    if (admin == null || !admin.enabled() || accounts.exists(admin.email())) return;
    if (admin.password().length() < 12) {
      log.warn("BOOTSTRAP_ADMIN_PASSWORD must be at least 12 characters; admin not created.");
      return;
    }
    accounts.create(admin.email(), admin.password(), "Administrateur", Set.of(Role.ADMIN, Role.TEACHER));
    log.info("Bootstrap admin account created.");
  }
}
