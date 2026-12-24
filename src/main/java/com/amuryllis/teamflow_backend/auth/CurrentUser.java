package com.amuryllis.teamflow_backend.auth;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Who is making the request. The services ask it instead of the controllers, so every entry point
 * applies the same access rules.
 */
@Component
public class CurrentUser {

  public String username() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null) {
      throw new AuthenticationCredentialsNotFoundException("No authenticated user");
    }
    return authentication.getName();
  }
}
