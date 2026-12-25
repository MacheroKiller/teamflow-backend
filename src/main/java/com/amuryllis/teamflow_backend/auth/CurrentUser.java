package com.amuryllis.teamflow_backend.auth;

import com.amuryllis.teamflow_backend.error.ForbiddenException;
import java.util.Optional;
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
    return authentication().getName();
  }

  /** Empty when a person makes the request from the web. */
  public Optional<Long> tokenId() {
    return authentication() instanceof ApiAuthentication who
        ? Optional.ofNullable(who.tokenId())
        : Optional.empty();
  }

  public boolean canWrite() {
    return has(ApiAuthentication.WRITE);
  }

  /** For what a program must never decide on its own. */
  public void requirePerson() {
    if (tokenId().isPresent()) {
      throw new ForbiddenException("Only a person can do this, from the web");
    }
  }

  /** The projects and workspaces are for people and their scripts to arrange. */
  public void requireNotAssistant() {
    if (has(ApiAuthentication.ASSISTANT)) {
      throw new ForbiddenException(
          "An AI assistant cannot create or rename projects or workspaces. A person has to do it.");
    }
  }

  private static boolean has(String authority) {
    return authentication().getAuthorities().stream()
        .anyMatch(granted -> authority.equals(granted.getAuthority()));
  }

  private static Authentication authentication() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null) {
      throw new AuthenticationCredentialsNotFoundException("No authenticated user");
    }
    return authentication;
  }
}
