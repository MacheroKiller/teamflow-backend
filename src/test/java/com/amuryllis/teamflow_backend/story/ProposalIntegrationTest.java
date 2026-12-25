package com.amuryllis.teamflow_backend.story;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.support.ApiTest;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

class ProposalIntegrationTest extends ApiTest {

  private static final String STORIES = "/api/v1/stories";

  private Person maya;
  private String claude;
  private String script;

  @BeforeEach
  void setUp() {
    maya = person("maya");
    claude = token(maya.session(), "ASSISTANT", "Claude");
    script = token(maya.session(), "PROGRAM", "Import");
  }

  @Test
  void whatAnAssistantCreates_isAlwaysAProposal() {
    Answer one = post(STORIES, storyBody("Refund by email"), claude);
    Answer several = batch(claude, "Export invoices", "Retry webhooks");

    assertThat(one.status()).isEqualTo(201);
    assertThat(one.body().get("proposal").get("author").asString()).isEqualTo("Claude");
    assertThat(one.body().get("proposal").get("userId").asLong()).isEqualTo(maya.id());
    assertThat(several.status()).isEqualTo(201);
    String batchId = several.body().get("batchId").asString();
    assertThat(several.body().get("stories"))
        .allSatisfy(
            story ->
                assertThat(story.get("proposal").get("batchId").asString()).isEqualTo(batchId));
    assertThat(post(STORIES, storyBody("From a script"), script).body().get("proposal").isNull())
        .isTrue();
    assertThat(batch(maya.session(), "From the web").body().at("/stories/0/proposal").isNull())
        .isTrue();
  }

  @Test
  void batch_createsAllOrNone_andTwentyAtMost() {
    assertThat(batch(claude, titles(20)).body().get("stories")).hasSize(20);
    assertThat(batch(claude, titles(21)).status()).isEqualTo(400);
    assertThat(batch(claude).status()).isEqualTo(400);

    Answer blank = batch(claude, "Good", " ");
    assertThat(blank.status()).isEqualTo(400);
    assertThat(blank.text()).contains("stories[1].title");

    String strangers =
        """
        {"projectId": %d, "sprintId": %d, "stories": [
          {"title": "Good one"}, {"title": "Bad one", "assigneeId": %d}]}
        """
            .formatted(maya.project(), maya.sprint(), person("bob").id());
    assertThat(post(STORIES + "/batch", strangers, claude).status()).isEqualTo(404);
    assertThat(board().titles()).hasSize(20).doesNotContain("Good", "Good one");
  }

  @Test
  void onlyAPersonFromTheWeb_decides() {
    Answer proposed = batch(claude, "Export invoices");
    long id = first(proposed);
    String batch = "/api/v1/batches/" + proposed.body().get("batchId").asString();

    for (String token : List.of(claude, script)) {
      for (String uri :
          List.of(
              STORIES + "/" + id + "/accept",
              STORIES + "/" + id + "/discard",
              batch + "/accept",
              batch + "/undo")) {
        Answer answer = post(uri, null, token);
        assertThat(answer.status()).as(uri).isEqualTo(403);
        assertThat(answer.text()).contains("Only a person can do this, from the web");
      }
    }
    String stranger = person("bob").session();
    assertThat(post(STORIES + "/" + id + "/accept", null, stranger).status()).isEqualTo(404);
    assertThat(post(batch + "/accept", null, stranger).status()).isEqualTo(404);
    assertThat(post(batch + "/undo", null, stranger).status()).isEqualTo(404);
    assertThat(board().body().at("/stories/0/proposal").isNull()).isFalse();
  }

  @Test
  void aProposal_cannotMove_untilItIsAccepted() {
    long id = first(batch(claude, "Export invoices"));
    String uri = STORIES + "/" + id;

    for (String token : List.of(claude, maya.session())) {
      assertThat(patch(uri + "/status", "{\"status\":\"DONE\"}", token).status()).isEqualTo(409);
      assertThat(patch(uri + "/position", "{\"status\":\"TODO\"}", token).status()).isEqualTo(409);
      assertThat(patch(uri + "/place", "{\"sprintId\":null}", token).status()).isEqualTo(409);
      assertThat(post(uri + "/archive", null, token).status()).isEqualTo(409);
    }

    Answer accepted = post(uri + "/accept", null, maya.session());
    assertThat(accepted.body().get("proposal").isNull()).isTrue();
    // Two people can press it at once.
    assertThat(post(uri + "/accept", null, maya.session()).status()).isEqualTo(200);
    assertThat(patch(uri + "/status", "{\"status\":\"DONE\"}", claude).status()).isEqualTo(200);
  }

  @Test
  void proposals_doNotCount_inReportsNorSearches() {
    story(maya, "Accepted long ago", "", maya.sprint(), null);
    batch(claude, "Export invoices", "Retry webhooks");
    String report = "/api/v1/sprints/" + maya.sprint() + "/report";

    assertThat(get(report, claude).text()).doesNotContain("Export invoices");
    assertThat(get(STORIES, claude).titles()).containsExactly("Accepted long ago");
    assertThat(get(STORIES + "?proposed=true", claude).titles())
        .containsExactly("Retry webhooks", "Export invoices");
    assertThat(board().titles()).hasSize(3);
  }

  @Test
  void acceptBatch_takesWhatIsLeft_andADiscardedOneIsGone() {
    Answer proposed = batch(claude, "Export invoices", "Retry webhooks", "Audit log");
    long discarded = first(proposed);
    assertThat(post(STORIES + "/" + discarded + "/discard", null, maya.session()).status())
        .isEqualTo(204);

    String uri = "/api/v1/batches/" + proposed.body().get("batchId").asString() + "/accept";
    assertThat(post(uri, null, maya.session()).body().get("stories")).hasSize(2);
    assertThat(post(uri, null, maya.session()).body().get("stories")).isEmpty();

    assertThat(board().titles()).containsExactly("Retry webhooks", "Audit log");
    assertThat(get(STORIES + "?archived=true", maya.session()).titles()).isEmpty();
    assertThat(post(STORIES + "/" + discarded + "/restore", null, maya.session()).status())
        .isEqualTo(404);
    long accepted = proposed.body().at("/stories/1/id").asLong();
    assertThat(post(STORIES + "/" + accepted + "/discard", null, maya.session()).status())
        .isEqualTo(409);
  }

  @Test
  void editingAProposal_keepsItAProposal() {
    long id = first(batch(claude, "Export invoices"));
    Answer edited =
        call(
            HttpMethod.PUT,
            STORIES + "/" + id,
            "{\"version\": 0, \"title\": \"Export invoices as CSV\"}",
            maya.session());

    assertThat(edited.status()).isEqualTo(200);
    assertThat(edited.body().get("proposal").isNull()).isFalse();
  }

  private Answer batch(String token, String... titles) {
    String items =
        String.join(
            ",", List.of(titles).stream().map(t -> "{\"title\": \"" + t + "\"}").toList());
    String body =
        "{\"projectId\": %d, \"sprintId\": %d, \"stories\": [%s]}"
            .formatted(maya.project(), maya.sprint(), items);
    return post(STORIES + "/batch", body, token);
  }

  private String storyBody(String title) {
    return "{\"projectId\": %d, \"sprintId\": %d, \"title\": \"%s\"}"
        .formatted(maya.project(), maya.sprint(), title);
  }

  private static String[] titles(int count) {
    return IntStream.rangeClosed(1, count).mapToObj(i -> "Story " + i).toArray(String[]::new);
  }

  private static long first(Answer batch) {
    return batch.body().at("/stories/0/id").asLong();
  }

  private Answer patch(String uri, String body, String token) {
    return call(HttpMethod.PATCH, uri, body, token);
  }

  private Answer board() {
    return get("/api/v1/projects/" + maya.project() + "/board", maya.session());
  }
}
