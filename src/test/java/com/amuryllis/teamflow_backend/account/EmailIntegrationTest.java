package com.amuryllis.teamflow_backend.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.support.Mailbox.Letter;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

class EmailIntegrationTest extends EmailTest {

  private static final String EMAIL = "/api/v1/me/email";

  @Test
  void aSignUpWithEmail_goesStraightIn_andConfirmsItLater() {
    String email = newName("Maya") + "@Example.com";
    Account maya = signUp(email);
    JsonNode before = get(EMAIL, maya.session()).body();
    assertThat(before.get("email").isNull()).isTrue();
    assertThat(before.get("pendingEmail").asString()).isEqualTo(email.toLowerCase());
    assertThat(before.get("available").asBoolean()).isTrue();

    Letter letter = letter(email.toLowerCase(), 1);
    assertThat(letter.subject()).isEqualTo("Confirm your email for TeamFlow");
    assertThat(letter.text() + letter.html()).doesNotContain(maya.username());
    assertInvalid(confirm(maya, wrong(letter.code())));
    Answer confirmed = confirm(maya, letter.code());
    assertThat(confirmed.status()).isEqualTo(200);
    assertThat(confirmed.body().get("email").asString()).isEqualTo(email.toLowerCase());
    assertThat(confirmed.body().get("pendingEmail").isNull()).isTrue();
    assertInvalid(confirm(maya, letter.code()));
  }

  @Test
  void theWebOfToday_signsUpWithoutEmail() {
    Account maya = signUp(null);
    JsonNode email = get(EMAIL, maya.session()).body();
    assertThat(email.get("email").isNull() && email.get("pendingEmail").isNull()).isTrue();
  }

  @Test
  void anEmailOfAnotherAccount_looksTheSame_andItsOwnerIsWarned() {
    Account owner = confirmed();
    Account other = signUp(owner.email().toUpperCase());
    Account free = signUp(newName("free") + "@example.com");

    Letter warning = letter(owner.email(), 1);
    assertThat(warning.subject()).isEqualTo("You already have a TeamFlow account");
    assertThat(warning.text()).contains(owner.username()).doesNotContain(other.username());
    assertThat(warning.code()).isNull();

    codeFor(free.email(), 1);
    assertThat(shape(get(EMAIL, other.session()))).isEqualTo(shape(get(EMAIL, free.session())));
    Answer again = send(HttpMethod.POST, EMAIL + "/code", null, other.session());
    assertThat(again.status())
        .isEqualTo(send(HttpMethod.POST, EMAIL + "/code", null, free.session()).status())
        .isEqualTo(429);
    assertInvalid(confirm(other, "123456"));
    assertThat(get(EMAIL, owner.session()).body().get("email").asString()).isEqualTo(owner.email());
  }

  @Test
  void twoAccountsWithTheSameEmail_onlyOneConfirmsIt() {
    String email = newName("shared") + "@example.com";
    Account first = signUp(email);
    String ofFirst = codeFor(email, 1);
    Account second = signUp(null);
    aMinutePasses("receives:" + email);
    send(HttpMethod.PUT, EMAIL, new Change(email, PASSWORD), second.session());
    String ofSecond = codeFor(email, 2);

    List<Answer> answers =
        Stream.of(
                CompletableFuture.supplyAsync(() -> confirm(first, ofFirst)),
                CompletableFuture.supplyAsync(() -> confirm(second, ofSecond)))
            .toList()
            .stream()
            .map(CompletableFuture::join)
            .toList();
    assertThat(answers.stream().map(Answer::status)).containsExactlyInAnyOrder(200, 400);
    answers.stream().filter(answer -> answer.status() == 400).forEach(EmailTest::assertInvalid);
    assertThat(
            jdbc.sql("SELECT count(*) FROM app_users WHERE email = :email")
                .param("email", email)
                .query(Integer.class)
                .single())
        .isEqualTo(1);
  }

  @Test
  void changingIt_asksForThePassword_andWarnsThePreviousOne() {
    Account maya = confirmed();
    String next = maya.username() + "@example.org";
    Answer wrong = send(HttpMethod.PUT, EMAIL, new Change(next, "not this one"), maya.session());
    assertThat(wrong.status()).isEqualTo(400);
    assertThat(wrong.text()).contains("currentPassword");
    assertThat(send(HttpMethod.PUT, EMAIL, new Change(maya.email(), PASSWORD), maya.session()).text())
        .contains("already the one");

    Answer asked = send(HttpMethod.PUT, EMAIL, new Change(next, PASSWORD), maya.session());
    assertThat(asked.status()).isEqualTo(200);
    assertThat(asked.body().get("email").asString()).as("until the code").isEqualTo(maya.email());
    assertThat(asked.body().get("pendingEmail").asString()).isEqualTo(next);

    assertThat(confirm(maya, codeFor(next, 1)).body().get("email").asString()).isEqualTo(next);
    Letter warning = letter(maya.email(), 1);
    assertThat(warning.subject()).isEqualTo("The email of your TeamFlow account changed");
    assertThat(warning.text() + warning.html()).contains(maya.username()).doesNotContain(next);
  }

  @Test
  void theCodeComesAgain_andCancelsTheOneFromBefore() {
    String email = newName("again") + "@example.com";
    Account maya = signUp(email);
    String first = codeFor(email, 1);
    assertThat(send(HttpMethod.POST, EMAIL + "/code", null, maya.session()).status()).isEqualTo(429);
    aMinutePasses("confirm:" + maya.username());
    aMinutePasses("receives:" + email);
    assertThat(send(HttpMethod.POST, EMAIL + "/code", null, maya.session()).status()).isEqualTo(202);
    String second = codeFor(email, 2);
    if (!first.equals(second)) {
      assertInvalid(confirm(maya, first));
    }
    assertThat(confirm(maya, second).status()).isEqualTo(200);
  }

  @Test
  void nobodyElse_seesTheEmail() {
    Person owner = person("owner");
    Account maya = confirmed();
    jdbc.sql(
            """
            INSERT INTO workspace_members (workspace_id, user_id, role)
            SELECT :workspace, id, 'MEMBER' FROM app_users WHERE username = :username
            """)
        .param("workspace", owner.workspace().getId())
        .param("username", maya.username())
        .update();
    String program = token(maya.session(), "PROGRAM", "Import");
    String assistant = token(maya.session(), "ASSISTANT", "Claude");

    for (String token : List.of(program, assistant)) {
      assertThat(get(EMAIL, token).status()).isEqualTo(403);
      assertThat(
              send(HttpMethod.PUT, EMAIL, new Change("a@example.com", PASSWORD), token).status())
          .isEqualTo(403);
      assertThat(send(HttpMethod.POST, EMAIL + "/code", null, token).status()).isEqualTo(403);
      assertThat(send(HttpMethod.POST, EMAIL + "/confirm", new Code("123456"), token).status())
          .isEqualTo(403);
    }
    String everything =
        Stream.of(
                "/api/v1/me",
                "/api/v1/workspaces/" + owner.workspace().getId() + "/members",
                "/api/v1/projects/" + owner.project() + "/board",
                "/api/v1/projects/" + owner.project() + "/history")
            .flatMap(uri -> Stream.of(get(uri, owner.session()), get(uri, program)))
            .map(Answer::text)
            .reduce("", String::concat);
    assertThat(everything).contains(maya.username()).doesNotContain("@example", "\"email\"");
    String projects =
        """
        {"jsonrpc": "2.0", "id": 1, "method": "tools/call",
         "params": {"name": "list_projects", "arguments": {}}}
        """;
    String[] accept = {"Accept", "application/json, text/event-stream"};
    Answer mcp = call(HttpMethod.POST, "/api/mcp", projects, assistant, accept);
    assertThat(mcp.status()).isEqualTo(200);
    assertThat(mcp.text()).contains("Payments").doesNotContain("@example");
  }

  private static String shape(Answer answer) {
    return answer.status() + answer.text().replaceAll("[a-z0-9-]+@example.com", "EMAIL");
  }
}
