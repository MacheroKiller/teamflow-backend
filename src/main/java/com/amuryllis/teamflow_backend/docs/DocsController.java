package com.amuryllis.teamflow_backend.docs;

import com.amuryllis.teamflow_backend.error.NotFoundException;
import io.swagger.v3.oas.annotations.Hidden;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Swagger UI at /api/docs. Its files have no extension in their address because the nginx of the
 * web looks for any .js or .css among its own files, even under /api.
 */
@Hidden
@RestController
public class DocsController {

  private static final String FILES = "classpath*:META-INF/resources/webjars/swagger-ui/*/";

  private static final String PAGE =
      """
      <!doctype html>
      <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1" />
          <title>TeamFlow API</title>
          <link rel="icon" href="data:," />
          <link rel="stylesheet" href="/api/docs/files/styles" />
        </head>
        <body>
          <div id="docs"></div>
          <script src="/api/docs/files/script"></script>
          <script>
            SwaggerUIBundle({
              url: '/api/v1/openapi',
              dom_id: '#docs',
              deepLinking: true,
              displayRequestDuration: true,
              tryItOutEnabled: true,
              operationsSorter: 'alpha',
              validatorUrl: null,
            });
          </script>
        </body>
      </html>
      """;

  private final Map<String, ResponseEntity<Resource>> files;

  public DocsController() throws IOException {
    files =
        Map.of(
            "styles", file("swagger-ui.css", "text/css"),
            "script", file("swagger-ui-bundle.js", "text/javascript"));
  }

  @GetMapping("/api/docs")
  public ResponseEntity<String> page() {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/html;charset=UTF-8"))
        .body(PAGE);
  }

  @GetMapping("/api/docs/files/{name}")
  public ResponseEntity<Resource> file(@PathVariable String name) {
    ResponseEntity<Resource> file = files.get(name);
    if (file == null) {
      throw new NotFoundException("File", name);
    }
    return file;
  }

  private static ResponseEntity<Resource> file(String name, String type) throws IOException {
    Resource[] found = new PathMatchingResourcePatternResolver().getResources(FILES + name);
    if (found.length != 1) {
      throw new IllegalStateException("Expected one " + name + " and found " + found.length);
    }
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(type + ";charset=UTF-8"))
        .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic())
        .body(found[0]);
  }
}
