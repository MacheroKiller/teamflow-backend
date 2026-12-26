package com.amuryllis.teamflow_backend.config;

import com.amuryllis.teamflow_backend.auth.ApiAuthentication;
import com.amuryllis.teamflow_backend.auth.JwtService;
import com.amuryllis.teamflow_backend.auth.TokenAuthFilter;
import com.amuryllis.teamflow_backend.error.ApiErrorWriter;
import com.amuryllis.teamflow_backend.ratelimit.ApiRateLimitFilter;
import com.amuryllis.teamflow_backend.ratelimit.RateLimiter;
import com.amuryllis.teamflow_backend.token.TokenService;
import com.amuryllis.teamflow_backend.user.AppUserRepository;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

  private static final String TOKENS = "/api/v1/tokens";
  private static final String MCP = "/api/mcp";

  private final ApiErrorWriter errorWriter;

  public SecurityConfig(ApiErrorWriter errorWriter) {
    this.errorWriter = errorWriter;
  }

  @Bean
  public SecurityFilterChain filterChain(
      HttpSecurity http,
      JwtService jwtService,
      TokenService tokenService,
      AppUserRepository appUserRepository,
      RateLimiter rateLimiter,
      @Value("${app.rate-limit.token}") int tokenPerMinute,
      @Value("${app.rate-limit.session}") int sessionPerMinute)
      throws Exception {
    // Not beans: Spring Boot would also run them outside this chain.
    var authentication = new TokenAuthFilter(jwtService, tokenService, appUserRepository);
    var limit =
        new ApiRateLimitFilter(rateLimiter, errorWriter, tokenPerMinute, sessionPerMinute);

    http.csrf(csrf -> csrf.disable())
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .exceptionHandling(
            exceptions ->
                exceptions
                    .authenticationEntryPoint(unauthorized())
                    .accessDeniedHandler(forbidden()))
        .authorizeHttpRequests(
            // The error page runs without the token: protected, every 400 or 404 became a 401.
            auth ->
                // The end of an open board (ASYNC) does too, and its start was already checked.
                auth.dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.ASYNC)
                    .permitAll()
                    .requestMatchers(
                        HttpMethod.POST,
                        "/api/v1/auth/login",
                        "/api/v1/auth/signup",
                        "/api/v1/auth/recovery",
                        "/api/v1/auth/recovery/password")
                    .permitAll()
                    .requestMatchers(
                        HttpMethod.GET,
                        "/api/v1/auth/options",
                        "/api/docs",
                        "/api/docs/**",
                        "/api/v1/openapi",
                        "/actuator/health",
                        "/actuator/prometheus")
                    .permitAll()
                    // A stolen token must not be able to make others that outlive it.
                    .requestMatchers(TOKENS, TOKENS + "/**")
                    .hasAuthority(ApiAuthentication.SESSION)
                    // Everything there is a POST: each tool asks for the permission to write.
                    .requestMatchers(MCP, MCP + "/**")
                    .hasAuthority(ApiAuthentication.ASSISTANT)
                    .requestMatchers(HttpMethod.GET)
                    .hasAuthority(ApiAuthentication.READ)
                    .requestMatchers(HttpMethod.HEAD)
                    .hasAuthority(ApiAuthentication.READ)
                    .anyRequest()
                    .hasAuthority(ApiAuthentication.WRITE))
        .addFilterBefore(authentication, UsernamePasswordAuthenticationFilter.class)
        .addFilterAfter(limit, TokenAuthFilter.class);

    return http.build();
  }

  private AuthenticationEntryPoint unauthorized() {
    return (request, response, exception) -> {
      response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
      errorWriter.write(
          response,
          HttpStatus.UNAUTHORIZED,
          "The token is missing, wrong, expired or revoked");
    };
  }

  private AccessDeniedHandler forbidden() {
    return (request, response, exception) -> {
      if (request.getRequestURI().startsWith(MCP)) {
        errorWriter.write(
            response,
            HttpStatus.FORBIDDEN,
            "Only the token of an AI assistant works here. Create one in TeamFlow, under API tokens.");
        return;
      }
      boolean isTokens = request.getRequestURI().startsWith(TOKENS);
      boolean isPersonalToken =
          SecurityContextHolder.getContext().getAuthentication() instanceof ApiAuthentication who
              && who.isPersonalToken();
      String message =
          !isPersonalToken
              ? "Not allowed"
              : isTokens
                  ? "A personal token cannot manage tokens. Do it from the web."
                  : "This token can only read";
      errorWriter.write(response, HttpStatus.FORBIDDEN, message);
    };
  }

  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  @Bean
  public AuthenticationManager authenticationManager(
      UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
    DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
    provider.setPasswordEncoder(passwordEncoder);
    return new ProviderManager(provider);
  }
}
