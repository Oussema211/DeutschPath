package com.deutschpath.common.security;

import com.deutschpath.common.config.AppProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Base64;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

/**
 * Stateless API security.
 *
 * <ul>
 *   <li>Access token: short-lived HS256 JWT in the Authorization header (kept in memory by the SPA).
 *   <li>Refresh token: opaque random value in an HttpOnly, SameSite=Strict cookie scoped to
 *       /api/auth, stored hashed and rotated on every use (see auth module).
 *   <li>CSRF protection is unnecessary for bearer-token endpoints; the only cookie-authenticated
 *       endpoints (/api/auth/refresh, /logout) are protected by SameSite=Strict + CORS allow-list.
 * </ul>
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http, ProblemAuthHandlers problemHandlers, JwtAuthenticationConverter converter)
      throws Exception {
    http.csrf(AbstractHttpConfigurer::disable)
        .cors(c -> {})
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .formLogin(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .headers(
            h ->
                h.contentSecurityPolicy(
                        csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                    .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
        .authorizeHttpRequests(
            auth ->
                // Streaming responses finish on an ASYNC dispatch of a request already authorized.
                auth.dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ASYNC)
                    .permitAll()
                    .requestMatchers("/actuator/health/**", "/actuator/info")
                    .permitAll()
                    .requestMatchers("/api/docs/**", "/swagger-ui/**", "/v3/api-docs/**")
                    .permitAll()
                    .requestMatchers(
                        HttpMethod.POST,
                        "/api/auth/register",
                        "/api/auth/login",
                        "/api/auth/refresh",
                        "/api/auth/logout",
                        "/api/auth/confirm-email",
                        "/api/auth/resend-confirmation",
                        "/api/auth/request-login-code",
                        "/api/auth/login-with-code",
                        "/api/auth/google",
                        "/api/auth/forgot-password",
                        "/api/auth/reset-password")
                    .permitAll()
                    // dev/latest-code answers 404 unless app.auth.expose-dev-codes=true (dev only).
                    .requestMatchers(HttpMethod.GET, "/api/auth/config", "/api/auth/dev/latest-code")
                    .permitAll()
                    // Certificate verification is public by design (employers, schools).
                    .requestMatchers(HttpMethod.GET, "/api/public/certificates/*")
                    .permitAll()
                    // Trial length and price are shown before sign-up.
                    .requestMatchers(HttpMethod.GET, "/api/public/plan")
                    .permitAll()
                    .requestMatchers("/api/admin/**")
                    .hasAnyRole("ADMIN", "TEACHER")
                    .requestMatchers("/api/**")
                    .authenticated()
                    .anyRequest()
                    .denyAll())
        .oauth2ResourceServer(
            o ->
                o.jwt(j -> j.jwtAuthenticationConverter(converter))
                    .authenticationEntryPoint(problemHandlers)
                    .accessDeniedHandler(problemHandlers))
        .exceptionHandling(
            e -> e.authenticationEntryPoint(problemHandlers).accessDeniedHandler(problemHandlers));
    return http.build();
  }

  @Bean
  ProblemAuthHandlers problemAuthHandlers(ObjectMapper mapper) {
    return new ProblemAuthHandlers(mapper);
  }

  /** Roles are carried in the "roles" claim, e.g. ["STUDENT"] → ROLE_STUDENT. */
  @Bean
  JwtAuthenticationConverter jwtAuthenticationConverter() {
    JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
    authorities.setAuthoritiesClaimName("roles");
    authorities.setAuthorityPrefix("ROLE_");
    JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(authorities);
    return converter;
  }

  @Bean
  SecretKey jwtSigningKey(AppProperties props) {
    byte[] bytes;
    try {
      bytes = Base64.getDecoder().decode(props.jwt().secret());
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException("app.jwt.secret (JWT_SECRET) must be base64 encoded", e);
    }
    if (bytes.length < 32) {
      throw new IllegalStateException("app.jwt.secret (JWT_SECRET) must decode to at least 32 bytes");
    }
    return new SecretKeySpec(bytes, "HmacSHA256");
  }

  @Bean
  JwtEncoder jwtEncoder(SecretKey key) {
    return new NimbusJwtEncoder(new ImmutableSecret<>(key));
  }

  @Bean
  JwtDecoder jwtDecoder(SecretKey key, AppProperties props) {
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(props.jwt().issuer()));
    return decoder;
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(12);
  }

  @Bean
  CorsConfigurationSource corsConfigurationSource(AppProperties props) {
    CorsConfiguration cfg = new CorsConfiguration();
    cfg.setAllowedOrigins(props.cors().allowedOrigins());
    cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    cfg.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-DP-Lang"));
    cfg.setAllowCredentials(true);
    cfg.setMaxAge(3600L);
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/api/**", cfg);
    return source;
  }
}
