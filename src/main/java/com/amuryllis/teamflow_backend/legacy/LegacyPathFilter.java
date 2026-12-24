package com.amuryllis.teamflow_backend.legacy;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.NonNull;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * TEMPORARY: the published web calls /api without a version. This whole package goes away once the
 * web that calls /api/v1 is live.
 *
 * <p>It runs before the security, so an old address follows exactly the rules of the new one.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class LegacyPathFilter extends OncePerRequestFilter {

  private static final Pattern OLD =
      Pattern.compile("/api/(auth|me|workspaces|projects|stories)(/.*)?");
  /** Their answer changed: LegacyListController still gives the old one. */
  private static final Set<String> OLD_LISTS =
      Set.of("/api/workspaces", "/api/projects", "/api/stories");

  @Override
  protected void doFilterInternal(
      @NonNull HttpServletRequest request,
      @NonNull HttpServletResponse response,
      @NonNull FilterChain filterChain)
      throws ServletException, IOException {
    String path = request.getRequestURI();
    boolean isOldList = "GET".equals(request.getMethod()) && OLD_LISTS.contains(path);
    boolean isOld = OLD.matcher(path).matches() && !isOldList;
    filterChain.doFilter(isOld ? new Versioned(request) : request, response);
  }

  private static final class Versioned extends HttpServletRequestWrapper {

    private Versioned(HttpServletRequest request) {
      super(request);
    }

    @Override
    public String getRequestURI() {
      return versioned(super.getRequestURI());
    }

    @Override
    public String getServletPath() {
      return versioned(super.getServletPath());
    }

    private static String versioned(String path) {
      return path.replaceFirst("^/api/", "/api/v1/");
    }
  }
}
