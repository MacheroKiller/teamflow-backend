package com.amuryllis.teamflow_backend.ratelimit;

import com.amuryllis.teamflow_backend.auth.ApiAuthentication;
import com.amuryllis.teamflow_backend.error.ApiErrorWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Each personal token has its own limit, and each user another one for their web sessions. */
public class ApiRateLimitFilter extends OncePerRequestFilter {

  private final RateLimiter rateLimiter;
  private final ApiErrorWriter errorWriter;
  private final int tokenPerMinute;
  private final int sessionPerMinute;

  public ApiRateLimitFilter(
      RateLimiter rateLimiter,
      ApiErrorWriter errorWriter,
      int tokenPerMinute,
      int sessionPerMinute) {
    this.rateLimiter = rateLimiter;
    this.errorWriter = errorWriter;
    this.tokenPerMinute = tokenPerMinute;
    this.sessionPerMinute = sessionPerMinute;
  }

  @Override
  protected void doFilterInternal(
      @NonNull HttpServletRequest request,
      @NonNull HttpServletResponse response,
      @NonNull FilterChain filterChain)
      throws ServletException, IOException {
    long wait =
        SecurityContextHolder.getContext().getAuthentication() instanceof ApiAuthentication who
            ? take(who)
            : 0;
    if (wait == 0) {
      filterChain.doFilter(request, response);
      return;
    }
    response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(wait));
    errorWriter.write(
        response,
        HttpStatus.TOO_MANY_REQUESTS,
        "Too many requests. Try again in %d seconds.".formatted(wait));
  }

  private long take(ApiAuthentication who) {
    return who.isPersonalToken()
        ? rateLimiter.take("token:" + who.tokenId(), tokenPerMinute, tokenPerMinute)
        : rateLimiter.take("user:" + who.getName(), sessionPerMinute, sessionPerMinute);
  }
}
