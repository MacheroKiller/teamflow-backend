package com.amuryllis.teamflow_backend.token;

import com.amuryllis.teamflow_backend.page.PageQuery;
import com.amuryllis.teamflow_backend.page.PageResponse;
import com.amuryllis.teamflow_backend.token.dto.NewTokenResponse;
import com.amuryllis.teamflow_backend.token.dto.TokenRequest;
import com.amuryllis.teamflow_backend.token.dto.TokenResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(
    name = "Tokens",
    description = "Personal tokens of the user. Only from a web session, never with a token")
@RestController
@RequestMapping("/api/v1/tokens")
public class TokenController {

  private final TokenService tokenService;

  public TokenController(TokenService tokenService) {
    this.tokenService = tokenService;
  }

  @Operation(summary = "List my tokens, without their value")
  @GetMapping
  public PageResponse<TokenResponse> listTokens(@Valid @ParameterObject PageQuery page) {
    return PageResponse.of(tokenService.list(page.pageable()), TokenResponse::from);
  }

  @Operation(summary = "Create a token", description = "Its value is in this answer only.")
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public NewTokenResponse createToken(@Valid @RequestBody TokenRequest request) {
    return tokenService.create(request);
  }

  @Operation(summary = "Revoke a token", description = "It stops working at once.")
  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void revokeToken(@Parameter(example = "7") @PathVariable Long id) {
    tokenService.revoke(id);
  }
}
