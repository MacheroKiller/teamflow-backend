package com.amuryllis.teamflow_backend.workspace;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.support.ApiTest;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

class MemberIntegrationTest extends ApiTest {

  private Person maya;
  private Person tomas;
  private String members;

  @BeforeEach
  void setUp() {
    maya = person("maya");
    tomas = person("tomas");
    members = "/api/v1/workspaces/" + maya.workspace().getId() + "/members";
  }

  @Test
  void theOwnerAddsWhoeverHasAnAccount_byTheirUsername() {
    Answer added = add(" " + tomas.username().toUpperCase() + " ", maya.session());
    assertThat(added.status()).isEqualTo(201);
    assertThat(added.body().get("role").asString()).isEqualTo("MEMBER");

    JsonNode list = get(members, tomas.session()).items();
    assertThat(list.findValuesAsString("username"))
        .containsExactly(maya.username(), tomas.username());
    assertThat(list.findValuesAsString("role")).containsExactly("OWNER", "MEMBER");
    assertThat(get("/api/v1/projects/" + maya.project(), tomas.session()).status()).isEqualTo(200);

    assertThat(add(tomas.username(), maya.session()).status()).isEqualTo(409);
    assertThat(add("nobody", maya.session()).status()).isEqualTo(404);
    assertThat(add(" ", maya.session()).status()).isEqualTo(400);
  }

  @Test
  void onlyAnOwnerDecides_andNeverAProgram() {
    Person eve = person("eve");
    assertThat(add(eve.username(), tomas.session()).status()).as("a stranger").isEqualTo(404);
    add(tomas.username(), maya.session());
    add(eve.username(), maya.session());

    assertThat(remove(eve, tomas.session()).status()).isEqualTo(403);
    assertThat(remove(maya, tomas.session()).status()).isEqualTo(403);
    assertThat(add(person("ana").username(), tomas.session()).status()).isEqualTo(403);
    for (String kind : List.of("PROGRAM", "ASSISTANT")) {
      String token = token(maya.session(), kind, "Script");
      assertThat(add(person("ana").username(), token).status()).isEqualTo(403);
      assertThat(remove(tomas, token).status()).isEqualTo(403);
      assertThat(get(members, token).items()).hasSize(3);
    }
  }

  @Test
  void whoLeaves_seesNothingAnyMore_andTheirStoriesWaitForSomebody() {
    add(tomas.username(), maya.session());
    String program = token(tomas.session(), "PROGRAM", "Script");
    Long done = story(maya, "Done", "", maya.sprint(), tomas.id());
    status(maya, done, "DONE");
    call(
        HttpMethod.POST,
        "/api/v1/sprints/" + maya.sprint() + "/finish",
        "{}",
        maya.session());
    Long open = story(maya, "Open", "", null, tomas.id());
    Long archived = story(maya, "Archived", "", null, tomas.id());
    post("/api/v1/stories/" + archived + "/archive", null, maya.session());
    Long own = story(tomas, "Of the other workspace", "", null, tomas.id());

    assertThat(remove(tomas, maya.session()).status()).isEqualTo(204);

    String project = "/api/v1/projects/" + maya.project();
    assertThat(get(project, tomas.session()).status()).isEqualTo(404);
    assertThat(get(project, program).status()).isEqualTo(404);
    assertThat(assignee(open, maya)).isTrue();
    post("/api/v1/stories/" + archived + "/restore", null, maya.session());
    assertThat(assignee(archived, maya)).isTrue();
    assertThat(assignee(done, maya)).as("a finished sprint does not change").isFalse();
    assertThat(assignee(own, tomas)).isFalse();
    JsonNode change = get("/api/v1/stories/" + open + "/history", maya.session()).items().get(0);
    assertThat(change.get("fields").get(0).get("field").asString()).isEqualTo("assignee");
    assertThat(remove(tomas, maya.session()).status()).isEqualTo(404);
  }

  @Test
  void anybodyCanLeave_exceptTheLastOwner() {
    add(tomas.username(), maya.session());
    Answer last = remove(maya, maya.session());
    assertThat(last.status()).isEqualTo(409);
    assertThat(last.text()).contains("cannot be left without one");
    assertThat(remove(tomas, tomas.session()).status()).isEqualTo(204);
    assertThat(get(members, maya.session()).items()).hasSize(1);
  }

  @Test
  void twoOwnersAtOnce_cannotLeaveItWithoutAny() {
    // The old workspaces have several owners.
    Person first = person("first");
    String uri = "/api/v1/workspaces/" + first.workspace().getId() + "/members/";
    Long second = colleague("second", first);
    String secondSession = colleagueSession("third", first);
    remove(uri + second, first.session());
    JsonNode owners =
        get("/api/v1/workspaces/" + first.workspace().getId() + "/members", first.session())
            .items();
    assertThat(owners.findValuesAsString("role")).containsExactly("OWNER", "OWNER");

    List<Integer> results =
        List.of(
                CompletableFuture.supplyAsync(
                    () -> remove(uri + owners.get(1).get("id").asLong(), first.session())),
                CompletableFuture.supplyAsync(() -> remove(uri + first.id(), secondSession)))
            .stream()
            .map(answer -> answer.join().status())
            .toList();
    assertThat(results).containsOnlyOnce(204);
  }

  private boolean assignee(Long story, Person reader) {
    return get("/api/v1/stories/" + story, reader.session())
        .body()
        .get("story")
        .get("assigneeId")
        .isNull();
  }

  private Answer add(String username, String token) {
    return post(members, "{\"username\": \"%s\"}".formatted(username), token);
  }

  private Answer remove(Person member, String token) {
    return remove(members + "/" + member.id(), token);
  }

  private Answer remove(String uri, String token) {
    return call(HttpMethod.DELETE, uri, null, token);
  }
}
