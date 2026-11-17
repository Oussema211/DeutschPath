package com.deutschpath.common.security;

import com.deutschpath.common.error.GlobalExceptionHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

/** Writes 401/403 responses from the security filter chain as problem+json, like the API. */
public class ProblemAuthHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {
  private final ObjectMapper mapper;

  public ProblemAuthHandlers(ObjectMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public void commence(
      HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
      throws IOException {
    write(
        response,
        GlobalExceptionHandler.problem(
            HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required."));
  }

  @Override
  public void handle(
      HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex)
      throws IOException {
    write(
        response,
        GlobalExceptionHandler.problem(
            HttpStatus.FORBIDDEN, "FORBIDDEN", "You are not allowed to do this."));
  }

  private void write(HttpServletResponse response, ProblemDetail pd) throws IOException {
    response.setStatus(pd.getStatus());
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    mapper.writeValue(response.getOutputStream(), pd);
  }
}
