package com.amuryllis.teamflow_backend.live;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.support.ApiTest;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.TestPropertySource;

@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = "app.live.heartbeat-seconds=1")
class LiveIntegrationTest extends ApiTest {

  @LocalServerPort private int port;
  private Person maya;

  @BeforeEach
  void setUp() {
    maya = person("maya");
  }

  @Test
  void aChange_reachesTheOtherBoardsOfTheProject_andNobodyElse() throws Exception {
    Person bob = person("bob");
    try (Board colleague = open(maya, colleagueSession("tomas", maya));
        Board stranger = open(bob, bob.session())) {
      assertThat(colleague.next()).isEqualTo("id:0");
      assertThat(colleague.next()).isEqualTo("data:{}");
      assertThat(stranger.next()).isEqualTo("id:0");
      assertThat(stranger.next()).isEqualTo("data:{}");

      Long story = story(maya, "Export invoices", "", maya.sprint(), null);
      assertThat(colleague.next()).isEqualTo("id:" + lastChange());
      assertThat(colleague.next()).isEqualTo("data:{\"storyId\":" + story + "}");
      assertThat(stranger.lines.poll(1500, TimeUnit.MILLISECONDS)).isNull();
      assertThat(stranger.heartbeats).isPositive();
    }
  }

  /** Any story can look different then, so the event names none: the boards read all again. */
  @Test
  void aSprint_reachesTheOpenBoards() throws Exception {
    try (Board colleague = open(maya, colleagueSession("tomas", maya))) {
      colleague.next();
      colleague.next();

      post("/api/v1/projects/" + maya.project() + "/sprints", "{\"name\": \"Next\"}", maya.session());
      assertThat(colleague.next()).isEqualTo("id:" + lastChange());
      assertThat(colleague.next()).isEqualTo("data:{}");
    }
  }

  @Test
  void aNewProject_reachesWhoeverHasAnotherOneOpen_onlyInItsWorkspace() throws Exception {
    Person bob = person("bob");
    try (Board colleague = open(maya, colleagueSession("tomas", maya));
        Board stranger = open(bob, bob.session())) {
      for (int i = 0; i < 2; i++) {
        colleague.next();
        stranger.next();
      }
      post(
          "/api/v1/projects",
          "{\"workspaceId\": %d, \"name\": \"Refunds\"}".formatted(maya.workspace().getId()),
          maya.session());
      // Older than any change: the stories of the open project are still the same.
      assertThat(colleague.next()).isEqualTo("id:0");
      assertThat(colleague.next()).isEqualTo("data:{}");
      assertThat(stranger.lines.poll(1500, TimeUnit.MILLISECONDS)).isNull();
    }
  }

  @Test
  void openingItAgain_tellsWhatTheLastChangeIs() throws Exception {
    story(maya, "Export invoices", "", maya.sprint(), null);
    try (Board board = open(maya, maya.session())) {
      assertThat(board.next()).isEqualTo("id:" + lastChange());
    }
  }

  @Test
  void itsHeaders_avoidTheBufferOfTheProxy() throws Exception {
    try (Board board = open(maya, maya.session())) {
      var headers = board.response.headers();
      assertThat(headers.firstValue("X-Accel-Buffering")).hasValue("no");
      assertThat(headers.firstValue("Content-Type").orElseThrow()).startsWith("text/event-stream");
      assertThat(headers.firstValue("Cache-Control").orElseThrow()).contains("no-store");
    }
  }

  @Test
  void onlyMembers_fromTheWeb_canOpenIt() {
    String uri = "/api/v1/projects/" + maya.project() + "/events";
    assertThat(get(uri, null).status()).isEqualTo(401);
    assertThat(get(uri, person("bob").session()).status()).isEqualTo(404);
    assertThat(get(uri, token(maya.session(), "PROGRAM", "Script")).status()).isEqualTo(403);
  }

  @Test
  void aBoardThatCloses_isNotAnError(CapturedOutput output) throws Exception {
    open(maya, maya.session()).close();
    story(maya, "Export invoices", "", maya.sprint(), null);
    // Two heartbeats: the first can still be written to a closed connection.
    TimeUnit.MILLISECONDS.sleep(2500);
    assertThat(output).doesNotContain("ERROR").doesNotContain("Exception");
  }

  @Test
  void whoLeavesTheWorkspace_isTold_andHearsNothingElse() throws Exception {
    Person tomas = person("tomas");
    String members = "/api/v1/workspaces/" + maya.workspace().getId() + "/members";
    post(members, "{\"username\": \"%s\"}".formatted(tomas.username()), maya.session());
    try (Board board = open(maya, tomas.session())) {
      board.next();
      board.next();
      call(HttpMethod.DELETE, members + "/" + tomas.id(), null, maya.session());
      assertThat(board.next()).isEqualTo("id:0");
      assertThat(board.next()).isEqualTo("data:{}");
      story(maya, "Private", "", maya.sprint(), null);
      assertThat(board.lines.poll(1, TimeUnit.SECONDS)).isNull();
    }
  }

  @Test
  void changingThePassword_endsTheOpenBoards_onceTheNewSessionIsThere() throws Exception {
    try (Board board = open(maya, maya.session())) {
      String body =
          "{\"currentPassword\": \"pw\", \"newPassword\": \"correct horse battery\"}";
      assertThat(call(HttpMethod.PUT, "/api/v1/me/password", body, maya.session()).status())
          .isEqualTo(200);
      assertThat(board.ended.await(2, TimeUnit.SECONDS)).isFalse();
      assertThat(board.ended.await(6, TimeUnit.SECONDS)).isTrue();
    }
  }

  private long lastChange() {
    return get("/api/v1/projects/" + maya.project() + "/board", maya.session())
        .body()
        .get("lastChange")
        .asLong();
  }

  private Board open(Person owner, String session) throws Exception {
    var client = HttpClient.newHttpClient();
    var request =
        HttpRequest.newBuilder(
                URI.create(
                    "http://localhost:%d/api/v1/projects/%d/events"
                        .formatted(port, owner.project())))
            .header("Authorization", "Bearer " + session)
            .build();
    return new Board(client, client.send(request, HttpResponse.BodyHandlers.ofInputStream()));
  }

  /** Reads an open board in the background. */
  private static final class Board implements AutoCloseable {
    private final HttpClient client;
    private final HttpResponse<InputStream> response;
    private final BlockingQueue<String> lines = new LinkedBlockingQueue<>();
    private final CountDownLatch ended = new CountDownLatch(1);
    private volatile int heartbeats;

    Board(HttpClient client, HttpResponse<InputStream> response) {
      this.client = client;
      this.response = response;
      Thread.ofVirtual().start(this::read);
    }

    private void read() {
      try (var reader = new BufferedReader(new InputStreamReader(response.body()))) {
        for (String line; (line = reader.readLine()) != null; ) {
          if (line.startsWith(":")) heartbeats++;
          else if (!line.isEmpty()) lines.add(line);
        }
      } catch (IOException e) {
        // The test closed it.
      }
      ended.countDown();
    }

    String next() throws InterruptedException {
      return lines.poll(5, TimeUnit.SECONDS);
    }

    @Override
    public void close() {
      client.shutdownNow();
    }
  }
}
