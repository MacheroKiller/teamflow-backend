package com.amuryllis.teamflow_backend.auth;

import com.amuryllis.teamflow_backend.token.enums.TokenKind;
import com.amuryllis.teamflow_backend.token.enums.TokenScope;
import java.util.ArrayList;
import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;

/** Who makes a request, and whether through the web or with a personal token. */
public final class ApiAuthentication extends AbstractAuthenticationToken {

  public static final String READ = "READ";
  public static final String WRITE = "WRITE";
  /** Only the token of an assistant has it. */
  public static final String ASSISTANT = "ASSISTANT";
  /** Only a person who logged in has it. */
  public static final String SESSION = "SESSION";

  private final String username;
  private final Long tokenId;

  private ApiAuthentication(String username, Long tokenId, List<String> authorities) {
    super(AuthorityUtils.createAuthorityList(authorities));
    this.username = username;
    this.tokenId = tokenId;
    setAuthenticated(true);
  }

  public static ApiAuthentication session(String username) {
    return new ApiAuthentication(username, null, List.of(READ, WRITE, SESSION));
  }

  public static ApiAuthentication personalToken(
      String username, Long tokenId, TokenScope scope, TokenKind kind) {
    List<String> authorities = new ArrayList<>(List.of(READ));
    if (scope == TokenScope.READ_WRITE) {
      authorities.add(WRITE);
    }
    if (kind == TokenKind.ASSISTANT) {
      authorities.add(ASSISTANT);
    }
    return new ApiAuthentication(username, tokenId, authorities);
  }

  public boolean isPersonalToken() {
    return tokenId != null;
  }

  public Long tokenId() {
    return tokenId;
  }

  @Override
  public Object getPrincipal() {
    return username;
  }

  @Override
  public Object getCredentials() {
    return null;
  }
}
