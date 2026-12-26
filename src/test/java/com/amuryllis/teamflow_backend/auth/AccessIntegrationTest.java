package com.amuryllis.teamflow_backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.project.Project;
import com.amuryllis.teamflow_backend.project.ProjectRepository;
import com.amuryllis.teamflow_backend.sprint.Sprint;
import com.amuryllis.teamflow_backend.sprint.SprintRepository;
import com.amuryllis.teamflow_backend.sprint.enums.SprintStatus;
import com.amuryllis.teamflow_backend.story.Story;
import com.amuryllis.teamflow_backend.story.StoryRepository;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.user.AppUserRepository;
import com.amuryllis.teamflow_backend.workspace.Workspace;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMember;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMemberRepository;
import com.amuryllis.teamflow_backend.workspace.WorkspaceRepository;
import com.amuryllis.teamflow_backend.workspace.enums.WorkspaceRole;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Alice and Bob each own a workspace with one project and one story. */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class AccessIntegrationTest {

  private static final long MISSING_ID = 999_999;

  @Container @ServiceConnection
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

  @Value("${app.jwt.secret}")
  private String secret;

  @Autowired private RestTestClient client;
  @Autowired private JwtService jwtService;
  @Autowired private WorkspaceRepository workspaceRepository;
  @Autowired private WorkspaceMemberRepository memberRepository;
  @Autowired private ProjectRepository projectRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private StoryRepository storyRepository;
  @Autowired private AppUserRepository appUserRepository;
  @Autowired private PasswordEncoder passwordEncoder;

  private Owned alice;
  private Owned bob;

  private record Owned(
      AppUser user, Workspace workspace, Project project, Sprint sprint, Story story) {}

  /** `path` may contain {workspace}, {project}, {sprint} and {story}; `body` also {user}. */
  private record Call(HttpMethod method, String path, String body) {
    @Override
    public String toString() {
      return method + " " + path + (body == null ? "" : " " + body);
    }
  }

  @BeforeEach
  void setUp() {
    alice = owned("alice");
    bob = owned("bob");
  }

  static Stream<Call> protectedCalls() {
    return Stream.of(
        new Call(HttpMethod.GET, "/api/v1/workspaces", null),
        new Call(HttpMethod.POST, "/api/v1/workspaces", "{\"name\":\"W\"}"),
        new Call(HttpMethod.GET, "/api/v1/workspaces/{workspace}", null),
        new Call(HttpMethod.GET, "/api/v1/workspaces/{workspace}/members", null),
        new Call(HttpMethod.POST, "/api/v1/workspaces/{workspace}/members", "{\"username\":\"x\"}"),
        new Call(HttpMethod.DELETE, "/api/v1/workspaces/{workspace}/members/{user}", null),
        new Call(HttpMethod.GET, "/api/v1/projects?workspaceId={workspace}", null),
        new Call(HttpMethod.POST, "/api/v1/projects", "{\"workspaceId\":{workspace},\"name\":\"P\"}"),
        new Call(HttpMethod.GET, "/api/v1/projects/{project}", null),
        new Call(HttpMethod.GET, "/api/v1/projects/{project}/sprints", null),
        new Call(HttpMethod.GET, "/api/v1/projects/{project}/history", null),
        new Call(HttpMethod.PUT, "/api/v1/projects/{project}", "{\"name\":\"P\"}"),
        new Call(HttpMethod.POST, "/api/v1/projects/{project}/sprints", "{\"name\":\"S\"}"),
        new Call(HttpMethod.GET, "/api/v1/sprints/{sprint}/report", null),
        new Call(HttpMethod.GET, "/api/v1/sprints/{sprint}/stories", null),
        new Call(HttpMethod.PUT, "/api/v1/sprints/{sprint}", "{\"name\":\"S\"}"),
        new Call(HttpMethod.POST, "/api/v1/sprints/{sprint}/start", null),
        new Call(HttpMethod.POST, "/api/v1/sprints/{sprint}/finish", "{}"),
        new Call(HttpMethod.DELETE, "/api/v1/sprints/{sprint}", null),
        new Call(HttpMethod.POST, "/api/v1/stories/{story}/restore", null),
        new Call(HttpMethod.GET, "/api/v1/projects/{project}/board", null),
        new Call(HttpMethod.GET, "/api/v1/projects/{project}/backlog", null),
        new Call(HttpMethod.GET, "/api/v1/stories/{story}", null),
        new Call(HttpMethod.PUT, "/api/v1/stories/{story}", "{\"version\":0,\"title\":\"S\"}"),
        new Call(HttpMethod.PATCH, "/api/v1/stories/{story}/place", "{\"sprintId\":null}"),
        new Call(HttpMethod.POST, "/api/v1/stories/{story}/archive", null),
        new Call(HttpMethod.GET, "/api/v1/stories?projectId={project}", null),
        new Call(HttpMethod.POST, "/api/v1/stories", "{\"projectId\":{project},\"title\":\"S\"}"),
        new Call(HttpMethod.PATCH, "/api/v1/stories/{story}/status", "{\"status\":\"DONE\"}"),
        new Call(HttpMethod.PATCH, "/api/v1/stories/{story}/position", "{\"status\":\"DONE\"}"),
        new Call(HttpMethod.PATCH, "/api/v1/stories/{story}/assignee", "{\"assigneeId\":{user}}"));
  }

  /** The calls that name a workspace, project or story. */
  static Stream<Call> ownedCalls() {
    return protectedCalls().filter(call -> !call.path().equals("/api/v1/workspaces"));
  }

  @ParameterizedTest
  @MethodSource("protectedCalls")
  void withoutValidToken_returns401(Call call) {
    String username = alice.user().getUsername();
    Instant soon = Instant.now().plusSeconds(600);

    assertThat(status(call, alice, null)).isEqualTo(401);
    assertThat(status(call, alice, "not-a-token")).isEqualTo(401);
    assertThat(status(call, alice, token(username, Instant.now().minusSeconds(60), secret)))
        .as("expired")
        .isEqualTo(401);
    assertThat(status(call, alice, token(username, soon, "x".repeat(64))))
        .as("wrong signature")
        .isEqualTo(401);
    assertThat(
            status(
                call,
                alice,
                Jwts.builder().subject(username).expiration(Date.from(soon)).compact()))
        .as("unsigned")
        .isEqualTo(401);
    assertThat(status(call, alice, jwtService.generateToken("deleted-user", 0)))
        .as("deleted user")
        .isEqualTo(401);
  }

  @ParameterizedTest
  @MethodSource("protectedCalls")
  void owner_isAllowed(Call call) {
    // Her sprint is active and she is the only owner: some answer 409, but only to who can see it.
    if (call.body() != null && call.body().contains("username")) return;
    assertThat(status(call, alice, tokenOf(alice))).isIn(200, 201, 204, 409);
  }

  @ParameterizedTest
  @MethodSource("ownedCalls")
  void nonMember_getsTheSame404AsForAMissingResource(Call call) {
    var foreign = exchange(call, bob.workspace().getId(), bob.project().getId(),
        bob.story().getId(), alice.user().getId(), tokenOf(alice));
    var missing = exchange(call, MISSING_ID, MISSING_ID, MISSING_ID, alice.user().getId(),
        tokenOf(alice));

    assertThat(foreign.status()).isEqualTo(404);
    assertThat(missing.status()).isEqualTo(404);
    assertThat(foreign.body().replaceAll("\\d+", "#"))
        .isEqualTo(missing.body().replaceAll("\\d+", "#"));
  }

  @Test
  void nonMember_changesNothing() {
    ownedCalls().forEach(call -> status(call, bob, tokenOf(alice)));

    Story story = storyRepository.findById(bob.story().getId()).orElseThrow();
    assertThat(story.getStatus()).isEqualTo(bob.story().getStatus());
    assertThat(story.getAssignee()).isNull();
    assertThat(storyRepository.findBacklog(bob.project().getId())).hasSize(1);
    assertThat(projectRepository.findAll())
        .filteredOn(project -> project.getWorkspace().getId().equals(bob.workspace().getId()))
        .hasSize(1);
  }

  @Test
  void list_showsOnlyOwnWorkspaces() {
    var body = exchange(new Call(HttpMethod.GET, "/api/v1/workspaces", null), 0, 0, 0, 0,
        tokenOf(alice)).body();

    assertThat(body).contains(alice.workspace().getName());
    assertThat(body).doesNotContain(bob.workspace().getName());
  }

  @Test
  void onlyMembers_canBeAssigned() {
    var assign =
        new Call(HttpMethod.PATCH, "/api/v1/stories/{story}/assignee", "{\"assigneeId\":{user}}");
    long story = alice.story().getId();

    assertThat(exchange(assign, 0, 0, story, bob.user().getId(), tokenOf(alice)).status())
        .isEqualTo(404);
    assertThat(exchange(assign, 0, 0, story, MISSING_ID, tokenOf(alice)).status()).isEqualTo(404);

    memberRepository.save(
        new WorkspaceMember(alice.workspace(), bob.user(), WorkspaceRole.MEMBER));

    assertThat(exchange(assign, 0, 0, story, bob.user().getId(), tokenOf(alice)).status())
        .isEqualTo(200);
  }

  @Test
  void createdWorkspace_isOpenToItsCreatorOnly() {
    String name = "New " + UUID.randomUUID();
    var create = new Call(HttpMethod.POST, "/api/v1/workspaces", "{\"name\":\"" + name + "\"}");
    var list = new Call(HttpMethod.GET, "/api/v1/workspaces", null);

    assertThat(status(create, alice, tokenOf(alice))).isEqualTo(201);
    assertThat(exchange(list, 0, 0, 0, 0, tokenOf(alice)).body()).contains(name);
    assertThat(exchange(list, 0, 0, 0, 0, tokenOf(bob)).body()).doesNotContain(name);
  }

  @Test
  void invalidRequests_withValidToken_areNot401() {
    List<Call> badRequests =
        List.of(
            new Call(HttpMethod.POST, "/api/v1/stories", "{\"projectId\":{project},\"title\":\"\"}"),
            new Call(HttpMethod.POST, "/api/v1/stories", "{"),
            new Call(HttpMethod.PATCH, "/api/v1/stories/{story}/status", "{\"status\":\"NOPE\"}"),
            new Call(HttpMethod.GET, "/api/v1/stories?projectId=abc", null));

    for (Call call : badRequests) {
      assertThat(status(call, alice, tokenOf(alice))).as(call.toString()).isEqualTo(400);
    }
    assertThat(status(new Call(HttpMethod.GET, "/api/v1/nope", null), alice, tokenOf(alice)))
        .isEqualTo(404);
    assertThat(status(new Call(HttpMethod.GET, "/api/v1/nope", null), alice, null)).isEqualTo(401);
  }

  /** The sessions that were open when the versions arrived must go on. */
  @Test
  void aSessionWithoutAVersion_worksUntilThePasswordChanges() {
    String old = token(alice.user().getUsername(), Instant.now().plusSeconds(600), secret);
    var me = new Call(HttpMethod.GET, "/api/v1/me", null);
    assertThat(status(me, alice, old)).isEqualTo(200);
    assertThat(status(me, alice, jwtService.generateToken(alice.user().getUsername(), 1)))
        .isEqualTo(401);

    alice.user().changePassword(passwordEncoder.encode("pw"));
    appUserRepository.save(alice.user());
    assertThat(status(me, alice, old)).isEqualTo(401);
  }

  @Test
  void login_withWrongPassword_returns401_andWithBlankFields400() {
    String username = alice.user().getUsername();

    assertThat(login(username, "pw")).isEqualTo(200);
    assertThat(login(username, "wrong")).isEqualTo(401);
    assertThat(login("nobody", "pw")).isEqualTo(401);
    assertThat(login("", "")).isEqualTo(400);
  }

  private Owned owned(String prefix) {
    String username = prefix + "-" + UUID.randomUUID();
    AppUser user = appUserRepository.save(new AppUser(username, passwordEncoder.encode("pw")));
    Workspace workspace = workspaceRepository.save(new Workspace("Workspace of " + username));
    memberRepository.save(new WorkspaceMember(workspace, user, WorkspaceRole.OWNER));
    Project project = projectRepository.save(new Project(workspace, "Project"));
    Sprint sprint = sprintRepository.save(new Sprint(project, "Sprint 1", SprintStatus.ACTIVE));
    Story story = storyRepository.save(new Story(project, "Story", null));
    return new Owned(user, workspace, project, sprint, story);
  }

  private String tokenOf(Owned owned) {
    return jwtService.generateToken(owned.user().getUsername(), 0);
  }

  private static String token(String username, Instant expiration, String secret) {
    return Jwts.builder()
        .subject(username)
        .expiration(Date.from(expiration))
        .signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)))
        .compact();
  }

  private int login(String username, String password) {
    String body = "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password);
    return exchange(new Call(HttpMethod.POST, "/api/v1/auth/login", body), 0, 0, 0, 0, null).status();
  }

  private int status(Call call, Owned target, String token) {
    return exchange(call, target.workspace().getId(), target.project().getId(),
        target.story().getId(), target.user().getId(), token).status();
  }

  private record Result(int status, String body) {}

  private Result exchange(
      Call call, long workspace, long project, long story, long user, String token) {
    var request =
        client.method(call.method()).uri(fill(call.path(), workspace, project, story, user));
    if (token != null) {
      request.header("Authorization", "Bearer " + token);
    }
    if (call.body() != null) {
      request
          .contentType(MediaType.APPLICATION_JSON)
          .body(fill(call.body(), workspace, project, story, user));
    }
    var result = request.exchange().expectBody(String.class).returnResult();
    String body = result.getResponseBody();
    return new Result(result.getStatus().value(), body == null ? "" : body);
  }

  private long sprintOf(long project) {
    return Stream.of(alice, bob)
        .filter(owned -> owned.project().getId() == project)
        .map(owned -> owned.sprint().getId())
        .findFirst()
        .orElse(MISSING_ID);
  }

  private String fill(String text, long workspace, long project, long story, long user) {
    return text.replace("{workspace}", String.valueOf(workspace))
        .replace("{sprint}", String.valueOf(sprintOf(project)))
        .replace("{project}", String.valueOf(project))
        .replace("{story}", String.valueOf(story))
        .replace("{user}", String.valueOf(user));
  }
}
