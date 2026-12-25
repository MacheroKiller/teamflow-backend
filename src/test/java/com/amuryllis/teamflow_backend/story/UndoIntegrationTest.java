package com.amuryllis.teamflow_backend.story;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.support.ApiTest;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

class UndoIntegrationTest extends ApiTest {

  private static final String STORIES = "/api/v1/stories/";

  private Person maya;
  private String claude;
  private Long webhooks;
  private Long invoices;

  @BeforeEach
  void setUp() {
    maya = person("maya");
    claude = token(maya.session(), "ASSISTANT", "Claude");
    webhooks = story(maya, "Retry webhooks", "Back off", maya.sprint(), maya.id());
    invoices = story(maya, "Export invoices", "As CSV", maya.sprint(), null);
  }

  @Test
  void history_tellsWhoChangedWhat() {
    edit(webhooks, 0, "Retry failed webhooks", "Back off", null, claude);
    status(maya, webhooks, "IN_PROGRESS");
    // Its order inside the column is not worth telling.
    patch(invoices, "position", "{\"status\":\"TODO\",\"afterId\":null}", maya.session());

    JsonNode changes = history(webhooks);
    assertThat(changes.findValuesAsString("type")).containsExactly("MOVED", "EDITED", "CREATED");

    JsonNode moved = changes.get(0);
    assertThat(moved.at("/author/program").isNull()).isTrue();
    assertThat(moved.at("/author/user/id").asLong()).isEqualTo(maya.id());
    assertThat(moved.get("canUndo").asBoolean()).isFalse();
    assertThat(moved.get("fields")).hasSize(1);
    assertThat(moved.at("/fields/0/to").asString()).isEqualTo("IN_PROGRESS");

    JsonNode edited = changes.get(1);
    assertThat(edited.at("/author/program").asString()).isEqualTo("Claude");
    assertThat(edited.at("/author/kind").asString()).isEqualTo("ASSISTANT");
    assertThat(edited.get("canUndo").asBoolean()).isTrue();
    assertThat(edited.get("fields").findValuesAsString("field"))
        .containsExactly("title", "assignee");
    assertThat(edited.at("/fields/1/from").asString()).isEqualTo(maya.username());

    assertThat(history(invoices).findValuesAsString("type")).containsExactly("CREATED");
    assertThat(get(STORIES + webhooks + "/history", person("bob").session()).status())
        .isEqualTo(404);
  }

  @Test
  void undo_putsBackWhatTheAssistantChanged() {
    edit(webhooks, 0, "Something else", null, null, claude);
    String batch = lastBatch(webhooks);

    Answer undone = undo(batch);
    assertThat(undone.body().get("undone").asInt()).isEqualTo(1);
    assertThat(undone.body().get("kept")).isEmpty();
    JsonNode story = read(webhooks);
    assertThat(story.get("title").asString()).isEqualTo("Retry webhooks");
    assertThat(story.get("description").asString()).isEqualTo("Back off");
    assertThat(story.get("assigneeId").asLong()).isEqualTo(maya.id());

    assertThat(undo(batch).status()).isEqualTo(409);
    assertThat(history(webhooks).findValuesAsString("type"))
        .containsExactly("UNDONE", "EDITED", "CREATED");
  }

  @Test
  void undo_keepsWhatAPersonChangedAfterwards_andListsIt() {
    edit(webhooks, 0, "Retry them", "Twice", maya.id(), claude);
    String batch = lastBatch(webhooks);
    edit(webhooks, 1, "Retry them today", "Twice", maya.id(), maya.session());

    Answer undone = undo(batch);
    assertThat(undone.body().get("undone").asInt()).isEqualTo(1);
    JsonNode kept = undone.body().at("/kept/0");
    assertThat(kept.get("id").asLong()).isEqualTo(webhooks);
    assertThat(kept.at("/changes/0/author/user/id").asLong()).isEqualTo(maya.id());
    assertThat(kept.at("/changes/0/fields/0/to").asString()).isEqualTo("Retry them today");

    JsonNode story = read(webhooks);
    assertThat(story.get("title").asString()).isEqualTo("Retry them today");
    assertThat(story.get("description").asString()).isEqualTo("Back off");
  }

  @Test
  void undo_ofAMove_goesBackToTheSamePlace_unlessItMovedAgain() {
    patch(webhooks, "status", "{\"status\":\"DONE\"}", claude);
    undo(lastBatch(webhooks));
    assertThat(board("TODO")).containsExactly("Retry webhooks", "Export invoices");

    patch(webhooks, "status", "{\"status\":\"DONE\"}", claude);
    String batch = lastBatch(webhooks);
    status(maya, webhooks, "IN_PROGRESS");
    Answer undone = undo(batch);
    assertThat(undone.body().get("undone").asInt()).isZero();
    assertThat(undone.body().get("kept")).hasSize(1);
    assertThat(board("IN_PROGRESS")).containsExactly("Retry webhooks");
  }

  @Test
  void undo_ofNewStories_takesAwayThoseNobodyWorkedOn() {
    String body =
        """
        {"projectId": %d, "sprintId": %d, "stories": [
          {"title": "Waiting"}, {"title": "Accepted"}, {"title": "Edited"}, {"title": "Discarded"}]}
        """
            .formatted(maya.project(), maya.sprint());
    Answer proposed = post(STORIES + "batch", body, claude);
    List<Long> ids =
        proposed.body().get("stories").findValuesAsString("id").stream().map(Long::valueOf).toList();
    post(STORIES + ids.get(1) + "/accept", null, maya.session());
    edit(ids.get(2), 0, "Edited by Maya", null, null, maya.session());
    post(STORIES + ids.get(3) + "/discard", null, maya.session());

    Answer undone = undo(proposed.body().get("batchId").asString());
    assertThat(undone.body().get("undone").asInt()).isEqualTo(2);
    assertThat(undone.body().get("kept").findValuesAsString("title"))
        .containsExactly("Edited by Maya");
    assertThat(board("TODO"))
        .containsExactly("Retry webhooks", "Export invoices", "Edited by Maya");
    // What was accepted was one more story: it can come back.
    assertThat(get("/api/v1/stories?archived=true", maya.session()).titles())
        .containsExactly("Accepted");
  }

  @Test
  void undo_ofAnArchive_bringsTheStoryBack() {
    post(STORIES + webhooks + "/archive", null, claude);
    assertThat(board("TODO")).containsExactly("Export invoices");
    undo(lastBatch(webhooks));
    assertThat(board("TODO")).containsExactlyInAnyOrder("Export invoices", "Retry webhooks");
  }

  @Test
  void undo_leavesAloneWhatWasAlreadyUndone() {
    edit(webhooks, 0, "Second title", "Back off", maya.id(), claude);
    String first = lastBatch(webhooks);
    edit(webhooks, 1, "Third title", "Back off", maya.id(), claude);
    String second = lastBatch(webhooks);

    undo(second);
    assertThat(read(webhooks).get("title").asString()).isEqualTo("Second title");
    assertThat(undo(first).body().get("undone").asInt()).isEqualTo(1);
    assertThat(read(webhooks).get("title").asString()).isEqualTo("Retry webhooks");
  }

  @Test
  void undo_leavesAClosedSprintAsItIs_andTellsIt() {
    edit(webhooks, 0, "Retry failed webhooks", "Back off", maya.id(), claude);
    String batch = lastBatch(webhooks);
    status(maya, webhooks, "DONE");
    post("/api/v1/sprints/" + maya.sprint() + "/finish", "{}", maya.session());

    JsonNode result = undo(batch).body();

    assertThat(result.get("undone").asInt()).isZero();
    assertThat(result.get("kept").get(0).get("id").asLong()).isEqualTo(webhooks);
    assertThat(read(webhooks).get("title").asString()).isEqualTo("Retry failed webhooks");
  }

  /** Nobody worked on them: they only moved with the rest of the sprint. */
  @Test
  void undo_takesAwayTheProposalsThatAFinishedSprintMoved() {
    String body =
        "{\"projectId\": %d, \"sprintId\": %d, \"stories\": [{\"title\": \"Refund by email\"}]}"
            .formatted(maya.project(), maya.sprint());
    String batch =
        post(STORIES + "batch", body, claude).body().get("batchId").asString();
    post(
        "/api/v1/sprints/" + maya.sprint() + "/finish",
        "{\"proposals\": \"KEEP\"}",
        maya.session());

    JsonNode result = undo(batch).body();

    assertThat(result.get("undone").asInt()).isEqualTo(1);
    assertThat(result.get("kept")).isEmpty();
  }

  @Test
  void anEditThatChangesNothing_leavesNoTrace() {
    long before = lastChange();
    Answer same = edit(webhooks, 0, "Retry webhooks", "Back off", maya.id(), maya.session());
    assertThat(same.body().get("version").asLong()).isZero();
    assertThat(lastChange()).isEqualTo(before);
  }

  private Answer edit(
      Long id, long version, String title, String description, Long assignee, String token) {
    String text = description == null ? "null" : "\"" + description + "\"";
    String body =
        "{\"version\": %d, \"title\": \"%s\", \"description\": %s, \"assigneeId\": %s}"
            .formatted(version, title, text, assignee);
    return call(HttpMethod.PUT, STORIES + id, body, token);
  }

  private void patch(Long id, String what, String body, String token) {
    assertThat(call(HttpMethod.PATCH, STORIES + id + "/" + what, body, token).status())
        .isEqualTo(200);
  }

  private Answer undo(String batch) {
    return post("/api/v1/batches/" + batch + "/undo", null, maya.session());
  }

  private String lastBatch(Long id) {
    return history(id).at("/0/batchId").asString();
  }

  private JsonNode history(Long id) {
    return get(STORIES + id + "/history", maya.session()).items();
  }

  private JsonNode read(Long id) {
    return get(STORIES + id, maya.session()).body().get("story");
  }

  private long lastChange() {
    return board().get("lastChange").asLong();
  }

  private List<String> board(String status) {
    return board().get("stories").valueStream()
        .filter(story -> story.get("status").asString().equals(status))
        .map(story -> story.get("title").asString())
        .toList();
  }

  private JsonNode board() {
    return get("/api/v1/projects/" + maya.project() + "/board", maya.session()).body();
  }
}
