package com.deutschpath.auth;

import com.deutschpath.common.config.AppProperties;
import com.deutschpath.user.UserAccountService.Account;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Issues short-lived access tokens. Claims: sub (user id), roles, iss, iat, exp, jti. No PII. */
@Service
public class AccessTokenService {
  private final JwtEncoder encoder;
  private final AppProperties props;
  private final Clock clock;

  public AccessTokenService(JwtEncoder encoder, AppProperties props, Clock clock) {
    this.encoder = encoder;
    this.props = props;
    this.clock = clock;
  }

  public record AccessToken(String value, Instant expiresAt) {}

  public AccessToken issue(Account account) {
    Instant now = Instant.now(clock);
    Instant exp = now.plus(props.jwt().accessTokenTtl());
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(props.jwt().issuer())
            .subject(account.id().toString())
            .issuedAt(now)
            .expiresAt(exp)
            .id(UUID.randomUUID().toString())
            .claim("roles", List.copyOf(account.roles()))
            .build();
    JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
    String value = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    return new AccessToken(value, exp);
  }
}
