package com.amuryllis.teamflow_backend.sprint;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.support.ApiTest;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

class SprintIntegrationTest extends ApiTest {

  private Person maya;
  private String claude;

  @BeforeEach
  void setUp() {
    maya = person("maya");
    claude = token(maya.session(), "ASSISTANT", "Claude");
  }

  @Test
  void aNewSprint_isPlanned_andItsGoalAndDatesAreOptional() {
    JsonNode simple = create("{\"name\": \" Sprint 2 \", \"goal\": \" \"}").body();
    assertThat(simple.get("name").asString()).isEqualTo("Sprint 2");
    assertThat(simple.get("status").asString()).isEqualTo("PLANNED");
    assertThat(simple.get("goal").isNull()).isTrue();
    assertThat(simple.get("startsOn").isNull()).isTrue();

    JsonNode whole =
        create(
                """
                {"name": "Sprint 3", "goal": "Faster refunds",
                 "startsOn": "2027-01-04", "endsOn": "2027-01-04"}
                """)
            .body();
    assertThat(whole.get("goal").asString()).isEqualTo("Faster refunds");
    assertThat(whole.get("endsOn").asString()).isEqualTo("2027-01-04");
    assertThat(board().get("sprint").get("id").asLong()).isEqualTo(maya.sprint());
    assertThat(board().get("openSprints").findValuesAsString("name"))
        .as("the active one, and the planned ones by date")
        .containsExactly("Sprint 1", "Sprint 3", "Sprint 2");
  }

  @Test
  void aSprint_needsAName_andDatesInOrder() {
    assertThat(create("{\"name\": \" \"}").status()).isEqualTo(400);
    Answer dates =
        create("{\"name\": \"S\", \"startsOn\": \"2027-01-04\", \"endsOn\": \"2027-01-03\"}");
    assertThat(dates.status()).isEqualTo(400);
    assertThat(dates.text()).contains("endsOn", "must not be before startsOn");
    assertThat(create("{\"name\": \"S\", \"startsOn\": \"tomorrow\"}").text()).contains("startsOn");
  }

  @Test
  void onlyOneSprint_isActive() {
    Long next = planned("Sprint 2");
    Answer rejected = start(next);
    assertThat(rejected.status()).isEqualTo(409);
    assertThat(rejected.text()).contains("Finish Sprint 1 first");

    finish(maya.sprint(), "{}");
    assertThat(start(next).body().get("status").asString()).isEqualTo("ACTIVE");
    assertThat(start(next).text()).contains("has already started");
    assertThat(board().get("sprint").get("id").asLong()).isEqualTo(next);
  }

  @Test
  void simultaneousStarts_letOnlyOneWin() {
    finish(maya.sprint(), "{}");
    List<Long> sprints = IntStream.range(0, 4).mapToObj(i -> planned("S" + i)).toList();
    List<Integer> results =
        sprints.stream()
            .map(id -> CompletableFuture.supplyAsync(() -> start(id).status()))
            .toList()
            .stream()
            .map(CompletableFuture::join)
            .toList();
    assertThat(results).containsOnly(200, 409).containsOnlyOnce(200);
  }

  @Test
  void finishing_takesTheRestToTheBacklog_andTheDoneStay() {
    story(maya, "In the backlog", "", null, null);
    Long todo = story(maya, "Todo", "", maya.sprint(), null);
    Long started = story(maya, "Started", "", maya.sprint(), maya.id());
    Long done = story(maya, "Done", "", maya.sprint(), null);
    status(maya, started, "IN_PROGRESS");
    status(maya, done, "DONE");

    JsonNode closed = finish(maya.sprint(), "{}").body();

    assertThat(closed.get("status").asString()).isEqualTo("CLOSED");
    assertThat(closed.get("finishedAt").isNull()).isFalse();
    assertThat(backlog().findValuesAsString("title"))
        .as("last, and first what was started")
        .containsExactly("In the backlog", "Started", "Todo");
    assertThat(backlog().findValuesAsString("status")).containsOnly("TODO");
    assertThat(board().get("sprint").isNull()).isTrue();

    JsonNode moved = get("/api/v1/stories/" + todo + "/history", maya.session()).items().get(0);
    assertThat(moved.get("type").asString()).isEqualTo("MOVED");
    assertThat(moved.get("fields").toString()).contains("Sprint 1", "Backlog");
    assertThat(moved.get("canUndo").asBoolean()).isFalse();
  }

  @Test
  void finishing_canTakeTheRestToAPlannedSprint_butNotToAnyOther() {
    Long next = planned("Sprint 2");
    story(maya, "Already planned", "", next, null);
    story(maya, "Todo", "", maya.sprint(), null);
    Long started = story(maya, "Started", "", maya.sprint(), null);
    status(maya, started, "IN_PROGRESS");
    Person bob = person("bob");

    assertThat(finish(maya.sprint(), "{\"moveTo\": %d}".formatted(bob.sprint())).status())
        .isEqualTo(404);
    assertThat(finish(maya.sprint(), "{\"moveTo\": %d}".formatted(maya.sprint())).status())
        .isEqualTo(409);
    assertThat(finish(next, "{}").text()).contains("Sprint 2 is not active");
    assertThat(board().get("stories")).as("nothing changed").hasSize(2);

    finish(maya.sprint(), "{\"moveTo\": %d}".formatted(next));
    assertThat(stories(next).findValuesAsString("title"))
        .containsExactly("Already planned", "Started", "Todo");
    assertThat(finish(maya.sprint(), "{}").text()).contains("Sprint 1 is not active");
  }

  @Test
  void whatGoesToAnotherSprint_keepsItsColumn_untilItGoesToTheBacklog() {
    Long next = planned("Sprint 2");
    Long planned = story(maya, "Planned", "", next, null);
    Long started = story(maya, "Started", "", maya.sprint(), null);
    status(maya, started, "IN_PROGRESS");
    finish(maya.sprint(), "{\"moveTo\": %d}".formatted(next));
    assertThat(statusIn(next, started)).isEqualTo("IN_PROGRESS");

    // One single order while it is planned, whatever the column of each one.
    String uri = "/api/v1/stories/" + started;
    patch(uri + "/position", "{\"status\": \"IN_PROGRESS\"}");
    assertThat(stories(next).findValuesAsString("title")).containsExactly("Started", "Planned");
    patch(uri + "/position", "{\"status\": \"IN_PROGRESS\", \"afterId\": %d}".formatted(planned));
    assertThat(stories(next).findValuesAsString("title")).containsExactly("Planned", "Started");
    post(uri + "/archive", null, maya.session());
    post(uri + "/restore", null, maya.session());
    patch(uri + "/place", "{\"sprintId\": %d}".formatted(next));
    assertThat(statusIn(next, started)).isEqualTo("IN_PROGRESS");

    start(next);
    assertThat(statusIn(next, started)).isEqualTo("IN_PROGRESS");
    assertThat(statusIn(next, planned)).isEqualTo("TODO");

    Long third = planned("Sprint 3");
    finish(next, "{\"moveTo\": %d}".formatted(third));
    call(HttpMethod.DELETE, sprint(third), null, maya.session());
    assertThat(backlog().findValuesAsString("status")).containsExactly("TODO", "TODO");
  }

  @Test
  void finishing_asksWhatToDoWithTheProposals() {
    propose("Refund by email", maya.sprint());
    Answer asked = finish(maya.sprint(), "{}");
    assertThat(asked.status()).isEqualTo(409);
    assertThat(asked.text()).contains("proposals that wait for a person: 1");
    assertThat(sprints().get(0).get("proposals").asInt()).isEqualTo(1);

    finish(maya.sprint(), "{\"proposals\": \"KEEP\"}");
    JsonNode kept = backlog().get(0);
    assertThat(kept.get("proposal").get("author").asString()).isEqualTo("Claude");

    Long next = planned("Sprint 2");
    start(next);
    propose("Refund by post", next);
    finish(next, "{\"proposals\": \"DISCARD\"}");
    assertThat(backlog().findValuesAsString("title")).containsExactly("Refund by email");
    assertThat(report(next).get("totals").get("total").asInt()).isZero();
  }

  @Test
  void aClosedSprint_isReadOnly() {
    Long done = story(maya, "Done", "", maya.sprint(), null);
    status(maya, done, "DONE");
    finish(maya.sprint(), "{}");

    String uri = "/api/v1/stories/" + done;
    List<Answer> tries =
        List.of(
            call(HttpMethod.PUT, uri, "{\"version\": 0, \"title\": \"X\"}", maya.session()),
            patch(uri + "/status", "{\"status\": \"TODO\"}"),
            patch(uri + "/position", "{\"status\": \"DONE\"}"),
            patch(uri + "/place", "{\"sprintId\": null}"),
            patch(uri + "/assignee", "{\"assigneeId\": %d}".formatted(maya.id())),
            post(uri + "/archive", null, maya.session()),
            post(
                "/api/v1/stories",
                "{\"projectId\": %d, \"sprintId\": %d, \"title\": \"Late\"}"
                    .formatted(maya.project(), maya.sprint()),
                maya.session()),
            call(HttpMethod.PUT, sprint(maya.sprint()), "{\"name\": \"X\"}", maya.session()),
            start(maya.sprint()),
            call(HttpMethod.DELETE, sprint(maya.sprint()), null, maya.session()));

    assertThat(tries).extracting(Answer::status).containsOnly(409);
    JsonNode detail = get(uri, maya.session()).body();
    assertThat(detail.get("storySprint").get("status").asString()).isEqualTo("CLOSED");
    assertThat(detail.get("openSprints")).isEmpty();
    assertThat(stories(maya.sprint()).findValuesAsString("title")).containsExactly("Done");
  }

  @Test
  void itsReport_neverChanges_evenIfWhatItLeftDoes() {
    Long done = story(maya, "Done", "", maya.sprint(), maya.id());
    status(maya, done, "DONE");
    Long left = story(maya, "Left", "", maya.sprint(), maya.id());
    status(maya, left, "IN_PROGRESS");
    finish(maya.sprint(), "{}");
    JsonNode before = report(maya.sprint());

    patch("/api/v1/stories/" + left + "/assignee", "{\"assigneeId\": null}");
    Long next = planned("Sprint 2");
    start(next);
    patch(
        "/api/v1/stories/" + left + "/place",
        "{\"sprintId\": %d, \"status\": \"DONE\"}".formatted(next));

    assertThat(report(maya.sprint())).isEqualTo(before);
    assertThat(before.get("totals").toString())
        .isEqualTo("{\"total\":2,\"todo\":0,\"inProgress\":1,\"done\":1}");
    assertThat(before.get("byAssignee")).hasSize(1);
    assertThat(before.get("pending").get(0).get("status").asString()).isEqualTo("IN_PROGRESS");
    assertThat(sprints().get(1).get("totals")).isEqualTo(before.get("totals"));
    assertThat(sprints().get(0).get("totals").get("done").asInt()).isEqualTo(1);
  }

  @Test
  void inAPlannedSprint_nothingIsStarted_andStartingAStoryTakesItToTheBoard() {
    Long next = planned("Sprint 2");
    Long a = story(maya, "A", "", next, null);
    Long b = story(maya, "B", "", next, null);

    patch("/api/v1/stories/" + b + "/position", "{\"status\": \"TODO\"}");
    assertThat(stories(next).findValuesAsString("title")).containsExactly("B", "A");
    patch(
        "/api/v1/stories/" + a + "/place",
        "{\"sprintId\": %d, \"status\": \"DONE\"}".formatted(next));
    assertThat(stories(next).findValuesAsString("status")).containsOnly("TODO");

    status(maya, a, "IN_PROGRESS");
    assertThat(board().get("stories").findValuesAsString("title")).containsExactly("A");

    finish(maya.sprint(), "{}");
    Answer started = patch("/api/v1/stories/" + b + "/status", "{\"status\": \"DONE\"}");
    assertThat(started.status()).isEqualTo(409);
    assertThat(started.text()).contains("no active sprint");
  }

  @Test
  void deleting_isOnlyForAPlannedOne_andItsStoriesGoToTheBacklog() {
    Long next = planned("Sprint 2");
    story(maya, "Planned", "", next, null);
    propose("Refund by email", next);
    Long archived = story(maya, "Archived", "", next, null);
    post("/api/v1/stories/" + archived + "/archive", null, maya.session());

    assertThat(call(HttpMethod.DELETE, sprint(maya.sprint()), null, maya.session()).text())
        .contains("Only a planned sprint can be deleted");
    assertThat(call(HttpMethod.DELETE, sprint(next), null, maya.session()).status())
        .isEqualTo(204);

    assertThat(backlog().findValuesAsString("title"))
        .containsExactly("Planned", "Refund by email");
    assertThat(call(HttpMethod.DELETE, sprint(next), null, maya.session()).status())
        .isEqualTo(404);
    Answer back = post("/api/v1/stories/" + archived + "/restore", null, maya.session());
    assertThat(back.body().get("sprintId").isNull()).isTrue();
  }

  @Test
  void anArchivedStory_comesBackToItsPlannedSprint() {
    Long next = planned("Sprint 2");
    Long story = story(maya, "Planned", "", next, null);
    post("/api/v1/stories/" + story + "/archive", null, maya.session());
    Answer back = post("/api/v1/stories/" + story + "/restore", null, maya.session());
    assertThat(back.body().get("sprintId").asLong()).isEqualTo(next);
  }

  @Test
  void everythingStaysInTheHistoryOfTheProject_andMovesTheOpenBoards() {
    long before = board().get("lastChange").asLong();
    Long next = planned("Sprint 2");
    String edited = "{\"name\": \"Refunds\", \"startsOn\": \"2027-01-04\"}";
    call(HttpMethod.PUT, sprint(next), edited, maya.session());
    call(HttpMethod.PUT, sprint(next), edited, maya.session());
    finish(maya.sprint(), "{}");
    start(next);
    Long other = planned("Sprint 3");
    call(HttpMethod.DELETE, sprint(other), null, maya.session());

    assertThat(board().get("lastChange").asLong()).isGreaterThan(before);
    JsonNode history =
        get("/api/v1/projects/" + maya.project() + "/history", maya.session()).items();
    assertThat(
            history.valueStream()
                .map(c -> c.get("type").asString() + " " + c.get("subject").asString()))
        .containsExactly(
            "SPRINT_DELETED Sprint 3",
            "SPRINT_CREATED Sprint 3",
            "SPRINT_STARTED Refunds",
            "SPRINT_FINISHED Sprint 1",
            "SPRINT_EDITED Refunds",
            "SPRINT_CREATED Sprint 2");
    JsonNode fields = history.get(4).get("fields");
    assertThat(fields.findValuesAsString("field")).containsExactly("name", "startsOn");
    assertThat(fields.get(0).get("from").asString()).isEqualTo("Sprint 2");
    assertThat(history.get(0).get("author").get("user").get("id").asLong()).isEqualTo(maya.id());
  }

  private Answer create(String body) {
    return post("/api/v1/projects/" + maya.project() + "/sprints", body, maya.session());
  }

  private Long planned(String name) {
    return create("{\"name\": \"%s\"}".formatted(name)).body().get("id").asLong();
  }

  private Answer start(Long id) {
    return post(sprint(id) + "/start", null, maya.session());
  }

  private Answer finish(Long id, String body) {
    return post(sprint(id) + "/finish", body, maya.session());
  }

  private Answer patch(String uri, String body) {
    return call(HttpMethod.PATCH, uri, body, maya.session());
  }

  private void propose(String title, Long sprint) {
    post(
        "/api/v1/stories",
        "{\"projectId\": %d, \"sprintId\": %d, \"title\": \"%s\"}"
            .formatted(maya.project(), sprint, title),
        claude);
  }

  private String statusIn(Long sprint, Long story) {
    return stories(sprint)
        .valueStream()
        .filter(found -> found.get("id").asLong() == story)
        .findFirst()
        .orElseThrow()
        .get("status")
        .asString();
  }

  private JsonNode board() {
    return get("/api/v1/projects/" + maya.project() + "/board", maya.session()).body();
  }

  private JsonNode backlog() {
    return get("/api/v1/projects/" + maya.project() + "/backlog", maya.session())
        .body()
        .get("stories");
  }

  private JsonNode sprints() {
    return get("/api/v1/projects/" + maya.project() + "/sprints", maya.session()).items();
  }

  private JsonNode stories(Long id) {
    return get(sprint(id) + "/stories", maya.session()).body().get("stories");
  }

  private JsonNode report(Long id) {
    return get(sprint(id) + "/report", maya.session()).body();
  }

  private static String sprint(Long id) {
    return "/api/v1/sprints/" + id;
  }
}
