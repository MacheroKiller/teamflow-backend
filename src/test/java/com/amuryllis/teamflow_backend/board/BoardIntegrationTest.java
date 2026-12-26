package com.amuryllis.teamflow_backend.board;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.auth.JwtService;
import com.amuryllis.teamflow_backend.board.dto.BoardResponse;
import com.amuryllis.teamflow_backend.project.dto.ProjectResponse;
import com.amuryllis.teamflow_backend.sprint.dto.SprintResponse;
import com.amuryllis.teamflow_backend.story.StoryRepository;
import com.amuryllis.teamflow_backend.story.dto.StoryDetailResponse;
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
import tools.jackson.databind.JsonNode;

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
  @Autowired private StoryRepository storyRepository;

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
    sprintId = createSprint(projectId);
    call(HttpMethod.POST, "/api/v1/sprints/" + sprintId + "/start", null, 200, Void.class);
  }

  @Test
  void newProject_startsWithoutSprints() {
    projectId = createProject("Refunds");
    BoardResponse board = board();

    assertThat(board.project().name()).isEqualTo("Refunds");
    assertThat(board.sprint()).isNull();
    assertThat(board.openSprints()).isEmpty();
    assertThat(board.stories()).isEmpty();
    assertThat(board.members())
        .containsExactly(new UserResponse(user.getId(), user.getUsername(), user.getUsername()));
  }

  @Test
  void projects_withoutWorkspace_listsTheOnesOfTheUser() {
    assertThat(
            call(HttpMethod.GET, "/api/v1/projects", null, 200, JsonNode.class).findValues("id"))
        .extracting(JsonNode::asLong)
        .containsExactly(projectId);
  }

  @Test
  void me_returnsTheUserOfTheToken() {
    assertThat(call(HttpMethod.GET, "/api/v1/me", null, 200, UserResponse.class).id())
        .isEqualTo(user.getId());
  }

  @Test
  void storiesWithoutSprint_stayOutOfTheBoard_butInTheSearch() {
    StoryResponse backlog = create("Backlog", null);
    StoryResponse onBoard = create("Board", sprintId);

    assertThat(board().stories()).extracting(StoryResponse::id).containsExactly(onBoard.id());
    assertThat(
            call(
                HttpMethod.GET,
                "/api/v1/stories?projectId=" + projectId,
                null,
                200,
                JsonNode.class).get("items").findValues("id"))
        .extracting(JsonNode::asLong)
        .containsExactlyInAnyOrder(backlog.id(), onBoard.id());
  }

  @Test
  void create_acceptsAMember_andRejectsStrangersAndForeignSprints() {
    AppUser stranger = appUserRepository.save(new AppUser("s-" + UUID.randomUUID(), "x"));
    Long otherSprint = createSprint(createProject("Other"));

    assertThat(
            call(HttpMethod.POST, "/api/v1/stories", body(sprintId, user.getId()), 201,
                    StoryResponse.class)
                .assigneeId())
        .isEqualTo(user.getId());
    call(HttpMethod.POST, "/api/v1/stories", body(sprintId, stranger.getId()), 404, Void.class);
    call(HttpMethod.POST, "/api/v1/stories", body(otherSprint, null), 404, Void.class);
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

  @Test
  void aNewStory_goesLast_evenAfterOthersLeftTheColumn() {
    StoryResponse a = create("A", sprintId);
    StoryResponse b = create("B", sprintId);
    create("C", sprintId);
    move(a, StoryStatus.DONE, null);
    move(b, StoryStatus.DONE, null);

    create("D", sprintId);
    assertThat(order(StoryStatus.TODO)).containsExactly("C", "D");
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

  @Test
  void place_movesBetweenTheBacklogAndTheSprint_atTheEnd() {
    StoryResponse a = create("A", sprintId);
    StoryResponse b = create("B", null);
    move(a, StoryStatus.IN_PROGRESS, null);

    StoryResponse moved = place(a, null, StoryStatus.IN_PROGRESS);
    assertThat(moved.sprintId()).isNull();
    assertThat(moved.status()).as("nothing in the backlog is started").isEqualTo(StoryStatus.TODO);
    assertThat(backlog()).containsExactly("B", "A");
    assertThat(board().stories()).isEmpty();

    place(b, sprintId, StoryStatus.DONE);
    place(a, sprintId, null);
    assertThat(backlog()).isEmpty();
    assertThat(order(StoryStatus.DONE)).containsExactly("B");
    assertThat(order(StoryStatus.TODO)).containsExactly("A");
  }

  @Test
  void backlog_canBeReordered_andStartingAStoryBringsItToTheSprint() {
    StoryResponse a = create("A", null);
    StoryResponse b = create("B", null);
    move(b, StoryStatus.TODO, null);
    assertThat(backlog()).containsExactly("B", "A");

    updateStatus(a, StoryStatus.IN_PROGRESS);
    assertThat(backlog()).containsExactly("B");
    assertThat(order(StoryStatus.IN_PROGRESS)).containsExactly("A");
  }

  @Test
  void detail_bringsTheSprintAndTheMembers() {
    StoryResponse story = create("A", null);
    var detail = detail(story, 200);
    assertThat(detail.story().title()).isEqualTo("A");
    assertThat(detail.project().id()).isEqualTo(projectId);
    assertThat(detail.sprint().id()).isEqualTo(sprintId);
    assertThat(detail.members()).extracting(UserResponse::id).containsExactly(user.getId());
  }

  @Test
  void edit_withAnOldVersion_isRejected_andChangesNothing() {
    StoryResponse story = create("A", sprintId);
    StoryResponse first = edit(story.id(), story.version(), "First", 200);
    assertThat(first.version()).isGreaterThan(story.version());

    edit(story.id(), story.version(), "Second", 409);
    assertThat(detail(story, 200).story().title()).isEqualTo("First");
    edit(story.id(), first.version(), "Second", 200);
    edit(story.id(), first.version(), " ", 400);
  }

  @Test
  void simultaneousEdits_letOnlyOneWin() {
    StoryResponse story = create("A", sprintId);
    List<Integer> results =
        IntStream.range(0, 8)
            .mapToObj(i -> CompletableFuture.supplyAsync(() -> editStatus(story, "Edit " + i)))
            .toList()
            .stream()
            .map(CompletableFuture::join)
            .toList();
    assertThat(results).containsOnly(200, 409).containsOnlyOnce(200);
  }

  /** Moving is not an edit: it neither rejects the text of others nor gets lost. */
  @Test
  void movingAStory_doesNotConflictWithEditingIt() {
    StoryResponse story = create("A", sprintId);
    move(story, StoryStatus.DONE, null);
    edit(story.id(), story.version(), "B", 200);
    assertThat(order(StoryStatus.DONE)).containsExactly("B");
  }

  @Test
  void archivedStory_leavesEveryList_butKeepsItsRow() {
    StoryResponse a = create("A", sprintId);
    StoryResponse b = create("B", null);
    for (StoryResponse story : List.of(a, b)) {
      call(HttpMethod.POST, "/api/v1/stories/" + story.id() + "/archive", null, 204, Void.class);
      detail(story, 404);
      edit(story.id(), story.version(), "Late", 404);
      assertThat(storyRepository.findById(story.id()).orElseThrow().getArchivedAt()).isNotNull();
    }
    assertThat(board().stories()).isEmpty();
    assertThat(backlog()).isEmpty();
    assertThat(create("C", sprintId).ref()).as("numbers are not reused").isEqualTo(3);
  }

  private AppUser member(Workspace workspace) {
    AppUser member = appUserRepository.save(new AppUser("user-" + UUID.randomUUID(), "x"));
    memberRepository.save(new WorkspaceMember(workspace, member, WorkspaceRole.OWNER));
    return member;
  }

  private BoardResponse board() {
    return call(
        HttpMethod.GET, "/api/v1/projects/" + projectId + "/board", null, 200, BoardResponse.class);
  }

  private List<String> order(StoryStatus status) {
    return board().stories().stream()
        .filter(story -> story.status() == status)
        .map(StoryResponse::title)
        .toList();
  }

  private Long createProject(String name) {
    String body = "{\"workspaceId\":%d,\"name\":\"%s\"}".formatted(workspaceId, name);
    return call(HttpMethod.POST, "/api/v1/projects", body, 201, ProjectResponse.class).id();
  }

  private Long createSprint(Long project) {
    String uri = "/api/v1/projects/" + project + "/sprints";
    return call(HttpMethod.POST, uri, "{\"name\":\"Sprint 1\"}", 201, SprintResponse.class).id();
  }

  private StoryResponse create(String title, Long sprint) {
    String body =
        "{\"projectId\":%d,\"title\":\"%s\",\"sprintId\":%s}".formatted(projectId, title, sprint);
    return call(HttpMethod.POST, "/api/v1/stories", body, 201, StoryResponse.class);
  }

  private String body(Long sprint, Long assignee) {
    return "{\"projectId\":%d,\"title\":\"S\",\"sprintId\":%s,\"assigneeId\":%s}"
        .formatted(projectId, sprint, assignee);
  }

  private List<String> backlog() {
    String uri = "/api/v1/projects/" + projectId + "/backlog";
    return call(HttpMethod.GET, uri, null, 200, BoardResponse.class).stories().stream()
        .map(StoryResponse::title)
        .toList();
  }

  private StoryDetailResponse detail(StoryResponse story, int status) {
    return call(
        HttpMethod.GET, "/api/v1/stories/" + story.id(), null, status, StoryDetailResponse.class);
  }

  private StoryResponse place(StoryResponse story, Long sprint, StoryStatus status) {
    String body =
        "{\"sprintId\":%s,\"status\":%s}"
            .formatted(sprint, status == null ? null : "\"" + status + "\"");
    return call(
        HttpMethod.PATCH, "/api/v1/stories/" + story.id() + "/place", body, 200, StoryResponse.class);
  }

  private StoryResponse edit(Long id, long version, String title, int status) {
    return call(
        HttpMethod.PUT, "/api/v1/stories/" + id, editBody(version, title), status,
        StoryResponse.class);
  }

  private int editStatus(StoryResponse story, String title) {
    return client
        .put()
        .uri("/api/v1/stories/" + story.id())
        .header("Authorization", "Bearer " + jwtService.generateToken(user.getUsername(), 0))
        .contentType(MediaType.APPLICATION_JSON)
        .body(editBody(story.version(), title))
        .exchange()
        .expectBody(String.class)
        .returnResult()
        .getStatus()
        .value();
  }

  private static String editBody(long version, String title) {
    return "{\"version\":%d,\"title\":\"%s\"}".formatted(version, title);
  }

  private StoryResponse move(StoryResponse story, StoryStatus status, Long afterId) {
    String body = "{\"status\":\"%s\",\"afterId\":%s}".formatted(status, afterId);
    return call(
        HttpMethod.PATCH, "/api/v1/stories/" + story.id() + "/position", body, 200,
        StoryResponse.class);
  }

  private void updateStatus(StoryResponse story, StoryStatus status) {
    String body = "{\"status\":\"%s\"}".formatted(status);
    call(HttpMethod.PATCH, "/api/v1/stories/" + story.id() + "/status", body, 200, Void.class);
  }

  private <T> T call(HttpMethod method, String uri, String body, int status, Class<T> type) {
    var request =
        client
            .method(method)
            .uri(uri)
            .header("Authorization", "Bearer " + jwtService.generateToken(user.getUsername(), 0));
    if (body != null) request.contentType(MediaType.APPLICATION_JSON).body(body);
    var response = request.exchange().expectStatus().isEqualTo(status);
    // An error brings a message, not the type.
    if (status >= 400) return null;
    return response
        .expectBody(type)
        .returnResult()
        .getResponseBody();
  }
}
