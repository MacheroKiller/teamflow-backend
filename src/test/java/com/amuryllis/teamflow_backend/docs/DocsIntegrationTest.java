package com.amuryllis.teamflow_backend.docs;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.support.ApiTest;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class DocsIntegrationTest extends ApiTest {

  @Test
  void page_opensWithoutLogin_andItsFilesHaveNoExtension() {
    Answer page = get("/api/docs", null);
    assertThat(page.status()).isEqualTo(200);
    assertThat(page.headers().getContentType().toString()).startsWith("text/html");

    var urls =
        Pattern.compile("(?:src|href)=\"(/[^\"]+)\"|url: '([^']+)'")
            .matcher(page.text())
            .results()
            .map(found -> found.group(1) == null ? found.group(2) : found.group(1))
            .toList();
    assertThat(urls).hasSize(3);
    assertThat(urls)
        .allSatisfy(
            url -> {
              assertThat(url).startsWith("/api/").doesNotContain(".");
              assertThat(get(url, null).status()).isEqualTo(200);
            });
    assertThat(get("/api/docs/files/other", null).status()).isEqualTo(404);
  }

  @Test
  void onlyTheVersionedApi_isDocumented() {
    JsonNode api = get("/api/v1/openapi", null).body();
    assertThat(api.get("paths").propertyNames()).allMatch(path -> path.startsWith("/api/v1/"));
    assertThat(api.get("tags").get(0).get("name").asString()).isEqualTo("Stories");
    assertThat(api.toString()).doesNotContain("*/*");
    assertThat(api.get("servers").get(0).get("url").asString()).isEqualTo("/");
  }

  /** An example that is not real sends people the wrong way: every value must have its own. */
  @Test
  void everyOperation_hasExamples() {
    JsonNode api = get("/api/v1/openapi", null).body();
    List<String> missing = new ArrayList<>();
    int operations = 0;

    for (var path : api.get("paths").properties()) {
      for (var method : path.getValue().properties()) {
        operations++;
        String name = method.getKey() + " " + path.getKey();
        JsonNode operation = method.getValue();
        assertThat(operation.path("summary").asString()).as(name).isNotBlank();
        for (JsonNode parameter : operation.path("parameters")) {
          if (!parameter.has("example") && !parameter.path("schema").has("example")) {
            missing.add(name + " ?" + parameter.get("name").asString());
          }
        }
        assertThat(operation.get("responses").propertyNames()).as(name).contains("429");
        assertThat(operation.get("responses").has("401"))
            .as(name)
            .isEqualTo(!path.getKey().matches(".*/auth/(signup|options|recovery.*)"));
      }
    }
    for (var schema : api.get("components").get("schemas").properties()) {
      for (var property : schema.getValue().path("properties").properties()) {
        JsonNode value = property.getValue();
        boolean isOther = value.toString().contains("$ref");
        if (!isOther && !value.has("example")) {
          missing.add(schema.getKey() + "." + property.getKey());
        }
      }
    }
    assertThat(missing).isEmpty();
    assertThat(operations).isEqualTo(51);
  }
}
