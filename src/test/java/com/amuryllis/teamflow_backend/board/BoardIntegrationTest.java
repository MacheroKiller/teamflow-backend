package com.amuryllis.teamflow_backend.board;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.auth.JwtService;
import com.amuryllis.teamflow_backend.board.dto.BoardResponse;
import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import com.amuryllis.teamflow_backend.story.dto.StoryResponse;
import com.amuryllis.teamflow_backend.story.enums.StoryStatus;
import com.amuryllis.teamflow_backend.user.AppUser;
import com.amuryllis.teamflow_backend.user.AppUserRepository;
import com.amuryllis.teamflow_backend.user.dto.UserResponse;
import com.amuryllis.teamflow_backend.workspace.Workspace;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMember;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMemberRepository;
import com.amuryllis.teamflow_backend.workspace.WorkspaceRepository;
import com.amuryllis.teamflow_backend.workspace.enums.WorkspaceRole;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class BoardIntegrationTest {

  @Container @ServiceConnection
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

  @Autowired private RestTestClient client;
  @Autowired private JwtService jwtService;
  @Autowired private WorkspaceRepository workspaceRepository;
  @Autowired private WorkspaceMemberRepository memberRepository;
  @Autowired private AppUserRepository appUserRepository;

  private AppUser user;
  private Long workspaceId;
  private Long projectId;
  private Long sprintId;

  @BeforeEach
  void setUp() {
    Workspace workspace = workspaceRepository.save(new Workspace("Board"));
    workspaceId = workspace.getId();
    user = member(workspace);
    projectId = createProject("Payments");
    sprintId = board().sprint().id();
  }

  @Test
  void newProject_startsWithAnEmptyActiveSprint() {
    BoardResponse board = board();

    assertThat(board.project().name()).isEqualTo("Payments");
    assertThat(board.sprint().name()).isEqualTo("Sprint 1");
    assertThat(board.sprint().startsOn()).isNull();
    assertThat(board.stories()).isEmpty();
    assertThat(board.members())
        .containsExactly(new UserResponse(user.getId(), user.getUsername(), user.getUsername()));
  }

  @Test
  void projects_withoutWorkspace_listsTheOnesOfTheUser() {
    assertThat(
            call(HttpMethod.GET, "/api/projects", null, 200, ProjectResponse[].class))
        .extracting(ProjectResponse::id)
        .containsExactly(projectId);
  }

  @Test
  void me_returnsTheUserOfTheToken() {
    assertThat(call(HttpMethod.GET, "/api/me", null, 200, UserResponse.class).id())
        .isEqualTo(user.getId());
  }

  @Test
  void storiesWithoutSprint_stayOutOfTheBoard_butInThePublishedList() {
    StoryResponse backlog = create("Backlog", null);
    StoryResponse onBoard = create("Board", sprintId);

    assertThat(board().stories()).extracting(StoryResponse::id).containsExactly(onBoard.id());
    assertThat(
            call(
                HttpMethod.GET,
                "/api/stories?projectId=" + projectId,
                null,
                200,
                StoryResponse[].class))
        .extracting(StoryResponse::id)
        .containsExactlyInAnyOrder(backlog.id(), onBoard.id());
  }

  @Test
  void create_acceptsAMember_andRejectsStrangersAndForeignSprints() {
    AppUser stranger = appUserRepository.save(new AppUser("s-" + UUID.randomUUID(), "x"));
    Long otherSprint =
        call(
                HttpMethod.GET,
                "/api/projects/" + createProject("Other") + "/board",
                null,
                200,
                BoardResponse.class)
            .sprint()
            .id();

    assertThat(
            call(HttpMethod.POST, "/api/stories", body(sprintId, user.getId()), 201,
                    StoryResponse.class)
                .assigneeId())
        .isEqualTo(user.getId());
    call(HttpMethod.POST, "/api/stories", body(sprintId, stranger.getId()), 404, Void.class);
    call(HttpMethod.POST, "/api/stories", body(otherSprint, null), 404, Void.class);
  }

  @Test
  void move_keepsTheOrderOfBothColumns() {
    StoryResponse a = create("A", sprintId);
    StoryResponse b = create("B", sprintId);
    StoryResponse c = create("C", sprintId);
    assertThat(order(StoryStatus.TODO)).containsExactly("A", "B", "C");

    move(c, StoryStatus.TODO, null);
    assertThat(order(StoryStatus.TODO)).containsExactly("C", "A", "B");
    move(c, StoryStatus.TODO, a.id());
    assertThat(order(StoryStatus.TODO)).containsExactly("A", "C", "B");
    // Moving it after itself leaves the column complete.
    move(c, StoryStatus.TODO, c.id());
    assertThat(order(StoryStatus.TODO)).containsExactly("A", "B", "C");

    assertThat(move(a, StoryStatus.DONE, null).status()).isEqualTo(StoryStatus.DONE);
    move(b, StoryStatus.DONE, a.id());
    assertThat(order(StoryStatus.TODO)).containsExactly("C");
    assertThat(order(StoryStatus.DONE)).containsExactly("A", "B");
    // `a` is no longer in that column.
    move(c, StoryStatus.IN_PROGRESS, a.id());
    assertThat(order(StoryStatus.IN_PROGRESS)).containsExactly("C");
  }

  /** The published frontend only sends the new column. */
  @Test
  void updateStatus_leavesTheStoryLast_andKeepsItsPlaceWhenNothingChanges() {
    StoryResponse a = create("A", sprintId);
    StoryResponse b = create("B", sprintId);
    updateStatus(a, StoryStatus.DONE);
    updateStatus(b, StoryStatus.DONE);
    assertThat(order(StoryStatus.DONE)).containsExactly("A", "B");

    updateStatus(a, StoryStatus.DONE);
    assertThat(order(StoryStatus.DONE)).containsExactly("A", "B");
  }

  @Test
  void simultaneousChanges_neverRepeatANumberOrAPosition() {
    List<StoryResponse> created =
        IntStream.range(0, 12)
            .mapToObj(i -> CompletableFuture.supplyAsync(() -> create("S" + i, sprintId)))
            .toList()
            .stream()
            .map(CompletableFuture::join)
            .toList();
    assertThat(created)
        .extracting(StoryResponse::ref)
        .containsExactlyInAnyOrderElementsOf(IntStream.rangeClosed(1, 12).boxed().toList());

    created.stream()
        .map(s -> CompletableFuture.runAsync(() -> move(s, StoryStatus.IN_PROGRESS, null)))
        .toList()
        .forEach(CompletableFuture::join);
    assertThat(order(StoryStatus.IN_PROGRESS)).hasSize(12);
    assertThat(order(StoryStatus.TODO)).isEmpty();
  }

  private AppUser member(Workspace workspace) {
    AppUser member = appUserRepository.save(new AppUser("user-" + UUID.randomUUID(), "x"));
    memberRepository.save(new WorkspaceMember(workspace, member, WorkspaceRole.OWNER));
    return member;
  }

  private BoardResponse board() {
    return call(
        HttpMethod.GET, "/api/projects/" + projectId + "/board", null, 200, BoardResponse.class);
  }

  private List<String> order(StoryStatus status) {
    return board().stories().stream()
        .filter(story -> story.status() == status)
        .map(StoryResponse::title)
        .toList();
  }

  private Long createProject(String name) {
    String body = "{\"workspaceId\":%d,\"name\":\"%s\"}".formatted(workspaceId, name);
    return call(HttpMethod.POST, "/api/projects", body, 201, ProjectResponse.class).id();
  }

  private StoryResponse create(String title, Long sprint) {
    String body =
        "{\"projectId\":%d,\"title\":\"%s\",\"sprintId\":%s}".formatted(projectId, title, sprint);
    return call(HttpMethod.POST, "/api/stories", body, 201, StoryResponse.class);
  }

  private String body(Long sprint, Long assignee) {
    return "{\"projectId\":%d,\"title\":\"S\",\"sprintId\":%s,\"assigneeId\":%s}"
        .formatted(projectId, sprint, assignee);
  }

  private StoryResponse move(StoryResponse story, StoryStatus status, Long afterId) {
    String body = "{\"status\":\"%s\",\"afterId\":%s}".formatted(status, afterId);
    return call(
        HttpMethod.PATCH, "/api/stories/" + story.id() + "/position", body, 200,
        StoryResponse.class);
  }

  private void updateStatus(StoryResponse story, StoryStatus status) {
    String body = "{\"status\":\"%s\"}".formatted(status);
    call(HttpMethod.PATCH, "/api/stories/" + story.id() + "/status", body, 200, Void.class);
  }

  private <T> T call(HttpMethod method, String uri, String body, int status, Class<T> type) {
    var request =
        client
            .method(method)
            .uri(uri)
            .header("Authorization", "Bearer " + jwtService.generateToken(user.getUsername()));
    if (body != null) request.contentType(MediaType.APPLICATION_JSON).body(body);
    return request
        .exchange()
        .expectStatus()
        .isEqualTo(status)
        .expectBody(type)
        .returnResult()
        .getResponseBody();
  }
}
