package com.amuryllis.teamflow_backend.story;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.support.ApiTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class StorySearchIntegrationTest extends ApiTest {

  private static final String STORIES = "/api/v1/stories";

  @Autowired private JdbcTemplate jdbc;

  private Person alice;
  private Long sam;
  private Long refund;
  private Long webhook;
  private Long export;

  @BeforeEach
  void setUp() {
    alice = person("alice");
    sam = colleague("sam", alice);
    refund = story(alice, "Refund as store credit", "Shown at once", alice.sprint(), alice.id());
    webhook = story(alice, "Retry webhooks", "Payment events, 100% of them", alice.sprint(), sam);
    export = story(alice, "Export invoices", "As CSV_file", null, null);
    status(alice, webhook, "DONE");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "''                               | Export invoices;Retry webhooks;Refund as store credit",
        "status=TODO                      | Export invoices;Refund as store credit",
        "status=DONE                      | Retry webhooks",
        "status=DONE&status=TODO          | Export invoices;Retry webhooks;Refund as store credit",
        "status=IN_PROGRESS,DONE          | Retry webhooks",
        "sprint=active                    | Retry webhooks;Refund as store credit",
        "sprint={sprint}                  | Retry webhooks;Refund as store credit",
        "sprint=backlog                   | Export invoices",
        "assignee=me                      | Refund as store credit",
        "assignee={sam}                   | Retry webhooks",
        "assignee=none                    | Export invoices",
        "search=REFUND                    | Refund as store credit",
        "search=payment                   | Retry webhooks",
        "search=3                         | Export invoices",
        "search=%231                      | Refund as store credit",
        "search=%25                       | Retry webhooks",
        "search=v_f                       | Export invoices",
        "search=nothing                   | ''",
        "sprint=active&assignee=me&status=TODO&search=credit | Refund as store credit",
        "archived=true                    | ''"
      })
  void filters(String query, String expected) {
    String filled =
        query.replace("{sprint}", alice.sprint().toString()).replace("{sam}", sam.toString());
    Answer answer =
        get(STORIES + "?projectId=" + alice.project() + "&" + filled, alice.session());

    assertThat(answer.status()).isEqualTo(200);
    assertThat(String.join(";", answer.titles())).isEqualTo(expected);
  }

  @Test
  void pages() {
    Answer first = get(STORIES + "?size=2", alice.session());
    Answer second = get(STORIES + "?size=2&page=2", alice.session());

    assertThat(first.titles()).containsExactly("Export invoices", "Retry webhooks");
    assertThat(second.titles()).containsExactly("Refund as store credit");
    assertThat(first.body().get("totalItems").asInt()).isEqualTo(3);
    assertThat(first.body().get("totalPages").asInt()).isEqualTo(2);
    assertThat(second.body().get("page").asInt()).isEqualTo(2);
    assertThat(get(STORIES + "?page=9", alice.session()).items()).isEmpty();
  }

  @ParameterizedTest
  @CsvSource({
    "size=101,size",
    "size=0,size",
    "page=0,page",
    "page=x,page",
    "status=LATER,status",
    "sprint=next,sprint",
    "assignee=sam,assignee",
    "projectId=x,projectId"
  })
  void wrongFilters_nameTheField(String query, String field) {
    Answer answer = get(STORIES + "?" + query, alice.session());
    assertThat(answer.status()).isEqualTo(400);
    assertThat(answer.body().get("fields").get(0).get("field").asString()).startsWith(field);
  }

  @Test
  void archived_areListedApart_andComeBackToTheirColumn() {
    archive(refund);
    archive(webhook);
    assertThat(get(STORIES + "?archived=true", alice.session()).titles())
        .as("the last archived first")
        .containsExactly("Retry webhooks", "Refund as store credit");
    assertThat(get(STORIES, alice.session()).titles()).containsExactly("Export invoices");

    Long other = story(alice, "Other", "", alice.sprint(), null);
    status(alice, other, "DONE");
    Answer restored = post(STORIES + "/" + webhook + "/restore", null, alice.session());

    assertThat(restored.status()).isEqualTo(200);
    assertThat(restored.body().get("status").asString()).isEqualTo("DONE");
    assertThat(restored.body().get("archivedAt").isNull()).isTrue();
    assertThat(get("/api/v1/projects/" + alice.project() + "/board", alice.session()).titles())
        .containsExactly("Other", "Retry webhooks");
    assertThat(post(STORIES + "/" + webhook + "/restore", null, alice.session()).status())
        .as("again")
        .isEqualTo(200);
  }

  @Test
  void restoringFromAFinishedSprint_goesToTheBacklog() {
    archive(webhook);
    jdbc.update("UPDATE sprints SET status = 'CLOSED' WHERE id = ?", alice.sprint());

    Answer restored = post(STORIES + "/" + webhook + "/restore", null, alice.session());

    assertThat(restored.body().get("sprintId").isNull()).isTrue();
    assertThat(restored.body().get("status").asString()).isEqualTo("TODO");
    assertThat(get("/api/v1/projects/" + alice.project() + "/backlog", alice.session()).titles())
        .containsExactly("Export invoices", "Retry webhooks");
  }

  @Test
  void sprintReport_countsByStatusAndByPerson_withoutTheArchived() {
    Long extra = story(alice, "Extra", "", alice.sprint(), null);
    Long started = story(alice, "Started", "", alice.sprint(), alice.id());
    status(alice, started, "IN_PROGRESS");
    archive(extra);
    story(alice, "Nobody has it", "", alice.sprint(), null);

    var report = get("/api/v1/sprints/" + alice.sprint() + "/report", alice.session()).body();

    assertThat(report.get("sprint").get("status").asString()).isEqualTo("ACTIVE");
    assertThat(report.get("project").get("name").asString()).isEqualTo("Payments");
    assertThat(report.get("totals").toString())
        .isEqualTo("{\"total\":4,\"todo\":2,\"inProgress\":1,\"done\":1}");
    assertThat(report.get("done").findValuesAsString("title")).containsExactly("Retry webhooks");
    assertThat(report.get("pending").findValuesAsString("title"))
        .containsExactly("Started", "Refund as store credit", "Nobody has it");

    var people = report.get("byAssignee");
    assertThat(people).hasSize(3);
    assertThat(people.get(0).get("assignee").get("id").asLong()).isEqualTo(alice.id());
    assertThat(people.get(0).get("totals").get("total").asInt()).isEqualTo(2);
    assertThat(people.get(1).get("totals").get("done").asInt()).isEqualTo(1);
    assertThat(people.get(2).get("assignee").isNull()).isTrue();
  }

  private void archive(Long story) {
    assertThat(post(STORIES + "/" + story + "/archive", null, alice.session()).status())
        .isEqualTo(204);
  }
}
