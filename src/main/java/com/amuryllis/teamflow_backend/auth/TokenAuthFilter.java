package com.amuryllis.teamflow_backend.auth;

import com.amuryllis.teamflow_backend.token.TokenService;
import com.amuryllis.teamflow_backend.user.AppUserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Accepts the token of a web session or a personal one. Any other leaves the request anonymous. */
public class TokenAuthFilter extends OncePerRequestFilter {

  private static final String PREFIX = "Bearer ";

  private final JwtService jwtService;
  private final TokenService tokenService;
  private final AppUserRepository appUserRepository;

  public TokenAuthFilter(
      JwtService jwtService, TokenService tokenService, AppUserRepository appUserRepository) {
    this.jwtService = jwtService;
    this.tokenService = tokenService;
    this.appUserRepository = appUserRepository;
  }

  @Override
  protected void doFilterInternal(
      @NonNull HttpServletRequest request,
      @NonNull HttpServletResponse response,
      @NonNull FilterChain filterChain)
      throws ServletException, IOException {

    String header = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (header != null && header.startsWith(PREFIX)) {
      authenticate(header.substring(PREFIX.length()).strip())
          .ifPresent(
              authentication -> {
                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(authentication);
                SecurityContextHolder.setContext(context);
              });
    }
    filterChain.doFilter(request, response);
  }

  private Optional<ApiAuthentication> authenticate(String token) {
    if (TokenService.isPersonalToken(token)) {
      return tokenService.authenticate(token);
    }
    // A session can outlive its user, and must not outlive its password.
    return jwtService
        .sessionOf(token)
        .filter(
            session ->
                appUserRepository.existsByUsernameAndSessionVersion(
                    session.username(), session.version()))
        .map(session -> ApiAuthentication.session(session.username()));
  }
}
