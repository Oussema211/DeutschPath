package com.deutschpath.common.security;

import com.deutschpath.common.error.ApiException;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * The ONLY source of the acting user's id. Student-owned data is always looked up by this id —
 * never by an id supplied in a request path or body.
 */
@Component
public class CurrentUser {

  public UUID id() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth instanceof JwtAuthenticationToken jwt) {
      try {
        return UUID.fromString(jwt.getToken().getSubject());
      } catch (IllegalArgumentException e) {
        throw ApiException.unauthorized("UNAUTHORIZED", "Invalid token subject.");
      }
    }
    throw ApiException.unauthorized("UNAUTHORIZED", "Authentication required.");
  }

  public boolean hasRole(String role) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth != null
        && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + role));
  }
}
