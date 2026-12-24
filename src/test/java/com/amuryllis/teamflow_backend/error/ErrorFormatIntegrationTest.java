package com.amuryllis.teamflow_backend.error;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.support.ApiTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/** Wherever a request fails, the answer has the same shape. */
class ErrorFormatIntegrationTest extends ApiTest {

  private Person alice;

  @BeforeEach
  void setUp() {
    alice = person("alice");
  }

  @Test
  void everyError_hasTheSameShape() {
    String session = alice.session();
    String stories = "/api/v1/stories";

    expect(get(stories, null), 401, "unauthorized");
    expect(get(stories, "tf_pat_wrong"), 401, "unauthorized");
    expect(get("/api/v1/nope", session), 404, "not_found");
    expect(get("/api/v1/stories/999999", session), 404, "not_found");
    expect(get("/api/v1/stories/abc", session), 400, "bad_request");
    expect(post(stories, "{", session), 400, "bad_request");
    expect(post(stories, null, session), 400, "bad_request");
    expect(call(HttpMethod.DELETE, stories, null, session), 405, "method_not_allowed");
    expect(
        call(HttpMethod.GET, stories, null, session, "Accept", "application/xml"),
        406,
        "not_acceptable");
    expect(
        post("/api/v1/auth/login", "{\"username\":\"a\",\"password\":\"b\"}", null),
        401,
        "unauthorized");
    expect(get("/api/v1/stories;x=1", session), 400, "bad_request");
  }

  @Test
  void wrongValues_areNamedOneByOne() {
    Answer answer = post("/api/v1/stories", "{\"title\":\"\"}", alice.session());
    assertThat(answer.body().get("fields").findValuesAsString("field"))
        .containsExactlyInAnyOrder("projectId", "title");

    Long story = story(alice, "S", "", null, null);
    Answer status =
        call(
            HttpMethod.PATCH,
            "/api/v1/stories/" + story + "/status",
            "{\"status\":\"LATER\"}",
            alice.session());
    assertThat(status.body().get("fields").toString())
        .isEqualTo(
            "[{\"field\":\"status\",\"message\":\"must be one of TODO, IN_PROGRESS, DONE\"}]");
  }

  @Test
  void staleEdit_answers409() {
    Long story = story(alice, "S", "", null, null);
    expect(
        call(
            HttpMethod.PUT,
            "/api/v1/stories/" + story,
            "{\"version\":99,\"title\":\"T\"}",
            alice.session()),
        409,
        "conflict");
  }

  private static void expect(Answer answer, int status, String code) {
    assertThat(answer.status()).isEqualTo(status);
    assertThat(answer.body()).as("body of a %d", status).isNotNull();
    assertThat(answer.body().get("status").asInt()).isEqualTo(status);
    assertThat(answer.body().get("code").asString()).isEqualTo(code);
    assertThat(answer.body().get("message").asString()).isNotBlank();
    assertThat(answer.text())
        .doesNotContain("Exception", "org.", "java", "tools.", "SQL", "trace", "timestamp");
  }
}
