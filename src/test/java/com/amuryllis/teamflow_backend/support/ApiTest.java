package com.amuryllis.teamflow_backend.support;

import com.amuryllis.teamflow_backend.auth.JwtService;
import com.amuryllis.teamflow_backend.project.Project;
import com.amuryllis.teamflow_backend.project.ProjectRepository;
import com.amuryllis.teamflow_backend.sprint.Sprint;
import com.amuryllis.teamflow_backend.sprint.SprintRepository;
import com.amuryllis.teamflow_backend.sprint.enums.SprintStatus;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.user.AppUserRepository;
import com.amuryllis.teamflow_backend.workspace.Workspace;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMember;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMemberRepository;
import com.amuryllis.teamflow_backend.workspace.WorkspaceRepository;
import com.amuryllis.teamflow_backend.workspace.enums.WorkspaceRole;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Calls the API over HTTP, as any program would. One database serves every class. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
public abstract class ApiTest {

  @ServiceConnection
  static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

  protected static final Mailbox mailbox = new Mailbox(0, letter -> {});

  static {
    postgres.start();
  }

  @DynamicPropertySource
  static void mail(DynamicPropertyRegistry registry) {
    registry.add("spring.mail.port", mailbox::port);
  }

  @Autowired protected RestTestClient client;
  @Autowired protected JsonMapper json;
  @Autowired private JwtService jwtService;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private AppUserRepository userRepository;
  @Autowired private WorkspaceRepository workspaceRepository;
  @Autowired private WorkspaceMemberRepository memberRepository;
  @Autowired private ProjectRepository projectRepository;
  @Autowired private SprintRepository sprintRepository;

  /** A person with a workspace, a project and an active sprint. Their password is `pw`. */
  protected record Person(
      Long id, String username, Workspace workspace, Long project, Long sprint, String session) {}

  protected record Answer(int status, String text, JsonNode body, HttpHeaders headers) {
    public JsonNode items() {
      return body.get("items");
    }

    public List<String> titles() {
      return body.findValuesAsString("title");
    }
  }

  protected Person person(String name) {
    AppUser user = user(name);
    Workspace workspace = workspaceRepository.save(new Workspace("Of " + user.getUsername()));
    join(user, workspace);
    Project project = projectRepository.save(new Project(workspace, "Payments"));
    Sprint sprint = sprintRepository.save(new Sprint(project, "Sprint 1", SprintStatus.ACTIVE));
    return new Person(
        user.getId(),
        user.getUsername(),
        workspace,
        project.getId(),
        sprint.getId(),
        jwtService.generateToken(user.getUsername(), 0));
  }

  protected Long colleague(String name, Person of) {
    AppUser user = user(name);
    join(user, of.workspace());
    return user.getId();
  }

  protected Long story(Person owner, String title, String description, Long sprint, Long assignee) {
    String body =
        """
        {"projectId": %d, "title": "%s", "description": "%s", "sprintId": %s, "assigneeId": %s}
        """
            .formatted(owner.project(), title, description, sprint, assignee);
    return post("/api/v1/stories", body, owner.session()).body().get("id").asLong();
  }

  protected void status(Person owner, Long story, String status) {
    String body = "{\"status\":\"" + status + "\"}";
    call(HttpMethod.PATCH, "/api/v1/stories/" + story + "/status", body, owner.session());
  }

  /** The value of a new token that can read and write. */
  protected String token(String session, String kind, String name) {
    String body =
        """
        {"kind": "%s", "name": "%s", "scope": "READ_WRITE", "expiresInDays": 1}
        """
            .formatted(kind, name);
    return post("/api/v1/tokens", body, session).body().get("token").asString();
  }

  /** Another session of the workspace of somebody else. */
  protected String colleagueSession(String name, Person of) {
    AppUser user = user(name);
    join(user, of.workspace());
    return jwtService.generateToken(user.getUsername(), 0);
  }

  protected Answer get(String uri, String token) {
    return call(HttpMethod.GET, uri, null, token);
  }

  protected Answer post(String uri, String body, String token) {
    return call(HttpMethod.POST, uri, body, token);
  }

  protected Answer call(
      HttpMethod method, String uri, String body, String token, String... headers) {
    // Exactly this address: as a template, its % would be encoded again.
    var request = client.method(method).uri(base -> URI.create(base.build() + uri));
    if (token != null) {
      request.header("Authorization", "Bearer " + token);
    }
    for (int i = 0; i < headers.length; i += 2) {
      request.header(headers[i], headers[i + 1]);
    }
    if (body != null) {
      request.contentType(MediaType.APPLICATION_JSON).body(body);
    }
    var result = request.exchange().expectBody(String.class).returnResult();
    String text = result.getResponseBody() == null ? "" : result.getResponseBody();
    boolean isJson = text.startsWith("{") || text.startsWith("[");
    return new Answer(
        result.getStatus().value(),
        text,
        isJson ? json.readTree(text) : null,
        result.getResponseHeaders());
  }

  private AppUser user(String name) {
    return userRepository.save(
        new AppUser(name + "-" + UUID.randomUUID(), passwordEncoder.encode("pw")));
  }

  private void join(AppUser user, Workspace workspace) {
    memberRepository.save(new WorkspaceMember(workspace, user, WorkspaceRole.OWNER));
  }
}
