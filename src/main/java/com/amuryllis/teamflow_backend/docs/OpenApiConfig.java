package com.amuryllis.teamflow_backend.docs;

import com.amuryllis.teamflow_backend.error.ApiError;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;

@Configuration
public class OpenApiConfig {

  private static final String BEARER = "token";
  private static final String JSON = "application/json";
  /** In the order that somebody new needs them. */
  private static final List<String> TAGS =
      List.of("Stories", "Proposals", "Sprints", "Projects", "Workspaces", "Tokens", "Session");

  private static final Predicate<String> IS_MOVE =
      Pattern.compile("/stories/\\{id}/(status|position|place|archive)$").asPredicate();

  private static final Predicate<String> IS_CREATION =
      Pattern.compile("/v1/(workspaces|projects|stories|stories/batch|projects/\\{id}/sprints)$")
          .asPredicate();

  @Bean
  OpenAPI openApi() {
    return new OpenAPI()
        .info(
            new Info()
                .title("TeamFlow API")
                .version("v1")
                .description(
                    """
                    Projects, sprints and stories of TeamFlow, for the web and for your programs.

                    1. In the web, open the menu of your avatar, **API tokens**, and create one.
                    2. Send it in every request: `Authorization: Bearer tf_pat_…`
                    3. Press **Authorize** on this page to try the requests with your own data.

                    A token reaches the workspaces of its owner and nothing else. Each one can make
                    120 requests per minute; past that, the answer is 429 with `Retry-After`.

                    An account can keep 10 workspaces, 20 projects, 200 sprints and 5,000 stories in
                    all the workspaces it owns; past that, the answer is 409.

                    What the token of an **AI assistant** creates is a proposal: it waits, apart from
                    the reports, until a person accepts it in the web. Its changes to other stories
                    apply at once, and a person can undo each whole request. It cannot create or rename
                    projects or workspaces. No token creates, starts, finishes or deletes a sprint: a
                    person does it in the web. No token reads or changes the email of its owner."""))
        // Relative: behind the proxy, the address that the backend sees is not the public one.
        .servers(List.of(new Server().url("/")))
        .components(
            new Components()
                .addSecuritySchemes(
                    BEARER,
                    new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .description("A personal token, or the one of a web session")))
        .addSecurityItem(new SecurityRequirement().addList(BEARER));
  }

  /** Every operation can fail in the same ways: written once, not on each controller. */
  @Bean
  OpenApiCustomizer errors() {
    return openApi -> {
      ModelConverters.getInstance(true)
          .read(ApiError.class)
          .forEach(openApi.getComponents()::addSchemas);
      openApi.getPaths().forEach(OpenApiConfig::addErrors);
      openApi.setTags(
          openApi.getTags().stream()
              .sorted(Comparator.comparing(tag -> TAGS.indexOf(tag.getName())))
              .toList());
    };
  }

  private static void addErrors(String path, PathItem item) {
    item.readOperationsMap()
        .forEach(
            (method, operation) -> {
              boolean isLogin = path.endsWith("/login");
              boolean isSignUp = path.endsWith("/signup");
              boolean isRecovery = path.contains("/auth/recovery");
              boolean isPublic = isSignUp || isRecovery || path.endsWith("/auth/options");
              boolean isMine = path.startsWith("/api/v1/me/");
              boolean isMembers = path.contains("/members");
              boolean isTokens = path.startsWith("/api/v1/tokens");
              boolean isWrite = method != PathItem.HttpMethod.GET;
              boolean isSprint = operation.getTags().contains("Sprints") && isWrite;
              boolean isDecision =
                  isSprint
                      || isMine
                      || isMembers && isWrite
                      || operation.getTags().contains("Proposals");
              if (operation.getRequestBody() != null || operation.getParameters() != null) {
                add(operation, 400, "A value is not valid", "Some values are not valid");
              }
              if (!isPublic) {
                add(
                    operation,
                    401,
                    "Not identified",
                    isLogin
                        ? "Wrong username or password"
                        : "The token is missing, wrong, expired or revoked");
              }
              if (isTokens) {
                add(
                    operation,
                    403,
                    "Not allowed",
                    "A personal token cannot manage tokens. Do it from the web.");
              } else if (isDecision) {
                add(operation, 403, "Not allowed", "Only a person can do this, from the web");
              } else if (isWrite && !isLogin && !isPublic) {
                add(operation, 403, "Not allowed", "This token can only read");
              }
              if (path.contains("{id}")) {
                add(
                    operation,
                    404,
                    "It does not exist, or it belongs to somebody else",
                    notFoundExample(path));
              }
              if (isSprint && path.startsWith("/api/v1/sprints/")) {
                add(
                    operation,
                    409,
                    "The sprint does not allow it now",
                    sprintExample(method, path));
              }
              if (method == PathItem.HttpMethod.PUT && path.startsWith("/api/v1/stories/")) {
                add(
                    operation,
                    409,
                    "Somebody else changed it first",
                    "Somebody else changed it first. Read it again before saving.");
              }
              if (path.endsWith("/discard")) {
                add(
                    operation,
                    409,
                    "It is not a proposal any more",
                    "Somebody accepted story #12 first. It can be archived.");
              }
              if (path.endsWith("/undo")) {
                add(operation, 409, "Nothing to undo", "This request was already undone");
              }
              if (IS_MOVE.test(path)) {
                add(
                    operation,
                    409,
                    "It is still a proposal, or its sprint is closed",
                    "Story #12 is a proposal. A person has to accept it first.");
              }
              if (path.endsWith("/recovery/password") || path.endsWith("/email/confirm")) {
                add(
                    operation,
                    400,
                    "A value is not valid, or the code is not",
                    "That code is not valid or has expired");
              }
              if (isRecovery || path.contains("/me/email") && isWrite) {
                add(operation, 409, "It cannot send emails", "This server does not send emails");
              }
              if (isSignUp) {
                add(operation, 409, "The username is taken", "The username maya is taken");
              }
              if (isMembers && method == PathItem.HttpMethod.POST) {
                add(operation, 409, "It is already there", "tomas is already a member");
              }
              if (isMembers && method == PathItem.HttpMethod.DELETE) {
                add(
                    operation,
                    409,
                    "It is the last owner",
                    "maya is the only owner, and a workspace cannot be left without one");
              }
              if (method == PathItem.HttpMethod.POST && IS_CREATION.test(path)) {
                add(
                    operation,
                    409,
                    "The account is full",
                    "An account can have 20 projects at most, and there is no room for more.");
              }
              if (isTokens && method == PathItem.HttpMethod.POST) {
                add(
                    operation,
                    409,
                    "Too many tokens",
                    "There can be 20 tokens at most. Revoke one first.");
              }
              add(
                  operation,
                  429,
                  "Too many requests. `Retry-After` says how many seconds to wait",
                  "Too many requests. Try again in 12 seconds.");
            });
  }

  private static String sprintExample(PathItem.HttpMethod method, String path) {
    if (path.endsWith("/start")) {
      return "Finish Sprint 14 first. A project has one active sprint.";
    }
    if (path.endsWith("/finish")) {
      return "Sprint 14 has proposals that wait for a person: 3. Say what to do with them.";
    }
    return method == PathItem.HttpMethod.DELETE
        ? "Sprint 14 has already started. Only a planned sprint can be deleted."
        : "Sprint 14 is finished, so it cannot change";
  }

  private static String notFoundExample(String path) {
    return switch (path.split("/")[3]) {
      case "tokens" -> "Token 7 does not exist";
      case "batches" -> "Batch 6f1c1c1e-0d8e-4a55-9a37-0a7c3b1f7a52 does not exist";
      case "workspaces" -> "Workspace 1 does not exist";
      case "projects" -> "Project 1 does not exist";
      case "sprints" -> "Sprint 14 does not exist";
      default -> "Story 42 does not exist";
    };
  }

  private static void add(Operation operation, int code, String description, String message) {
    var body = new MediaType().schema(new Schema<>().$ref("#/components/schemas/ApiError"));
    body.setExample(ApiError.of(HttpStatus.valueOf(code), message));
    operation
        .getResponses()
        .addApiResponse(
            String.valueOf(code),
            new ApiResponse()
                .description(description)
                .content(new Content().addMediaType(JSON, body)));
  }
}
