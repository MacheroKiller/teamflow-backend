package com.amuryllis.teamflow_backend.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.support.ApiTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(
    properties = {
      "app.limits.workspaces=2",
      "app.limits.projects=2",
      "app.limits.sprints=3",
      "app.limits.stories=4"
    })
class AccountLimitsIntegrationTest extends ApiTest {

  private Person maya;

  @BeforeEach
  void setUp() {
    maya = person("maya");
  }

  @Test
  void workspacesAndProjects_countInTheWholeAccount() {
    Answer other = workspace("Other");
    assertThat(other.status()).isEqualTo(201);
    assertThat(workspace("Third").text()).contains("An account can have 2 workspaces at most");

    long second = other.body().get("id").asLong();
    assertThat(project(second).status()).isEqualTo(201);
    assertThat(project(second).status()).isEqualTo(409);
    assertThat(project(maya.workspace().getId()).text()).contains("2 projects at most");
  }

  @Test
  void whatAMemberCreates_countsForTheOwner() {
    Person bob = person("bob");
    String add = "{\"username\": \"%s\"}".formatted(bob.username());
    String members = "/api/v1/workspaces/" + maya.workspace().getId() + "/members";
    assertThat(post(members, add, maya.session()).status()).isEqualTo(201);
    for (int i = 0; i < 4; i++) {
      assertThat(createStory(maya.project(), bob.session()).status()).isEqualTo(201);
    }

    assertThat(createStory(maya.project(), bob.session()).status()).isEqualTo(409);
    assertThat(createStory(bob.project(), bob.session()).status()).isEqualTo(201);
  }

  @Test
  void stories_countAlsoArchivedAndProposed_andABatchEntersWholeOrNotAtAll() {
    String claude = token(maya.session(), "ASSISTANT", "Claude");
    Long first = story(maya, "One", "", null, null);
    post("/api/v1/stories/" + first + "/archive", null, maya.session());
    assertThat(createStory(maya.project(), claude).status()).isEqualTo(201);

    String three =
        """
        {"projectId": %d, "stories": [{"title": "A"}, {"title": "B"}, {"title": "C"}]}
        """
            .formatted(maya.project());
    assertThat(post("/api/v1/stories/batch", three, claude).text()).contains("4 stories at most");
    assertThat(createStory(maya.project(), maya.session()).status()).isEqualTo(201);
    assertThat(createStory(maya.project(), maya.session()).status()).isEqualTo(201);
    assertThat(createStory(maya.project(), maya.session()).status()).isEqualTo(409);
  }

  @Test
  void sprints_stopToo_andDeletingOneMakesRoom() {
    assertThat(sprint().status()).isEqualTo(201);
    Answer last = sprint();
    assertThat(sprint().text()).contains("3 sprints at most");
    String uri = "/api/v1/sprints/" + last.body().get("id").asLong();
    assertThat(call(HttpMethod.DELETE, uri, null, maya.session()).status()).isEqualTo(204);
    assertThat(sprint().status()).isEqualTo(201);
  }

  private Answer workspace(String name) {
    return post("/api/v1/workspaces", "{\"name\": \"%s\"}".formatted(name), maya.session());
  }

  private Answer project(long workspace) {
    String body = "{\"workspaceId\": %d, \"name\": \"P\"}".formatted(workspace);
    return post("/api/v1/projects", body, maya.session());
  }

  private Answer sprint() {
    String uri = "/api/v1/projects/" + maya.project() + "/sprints";
    return post(uri, "{\"name\": \"S\"}", maya.session());
  }

  private Answer createStory(Long project, String token) {
    return post(
        "/api/v1/stories", "{\"projectId\": %d, \"title\": \"S\"}".formatted(project), token);
  }
}
