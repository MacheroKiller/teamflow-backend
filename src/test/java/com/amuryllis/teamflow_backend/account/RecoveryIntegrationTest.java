package com.amuryllis.teamflow_backend.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.amuryllis.teamflow_backend.support.Mailbox.Letter;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;

@ExtendWith(OutputCaptureExtension.class)
class RecoveryIntegrationTest extends EmailTest {

  @Test
  void aCode_changesThePassword_closesEverySession_andWarnsByEmail() {
    Account maya = confirmed();
    String script = token(maya.session(), "PROGRAM", "Import");

    Answer asked = ask(maya.email().toUpperCase());
    assertThat(asked.status()).isEqualTo(202);
    assertThat(asked.body().get("message").asString())
        .isEqualTo("If that email belongs to an account, we sent a code");
    Letter letter = letter(maya.email(), 1);
    assertThat(letter.text()).contains(maya.username());
    assertThat(letter.html()).contains(letter.code());

    Answer changed = recover(maya.email(), letter.code());
    assertThat(changed.status()).isEqualTo(200);
    String session = changed.body().get("token").asString();
    assertThat(get("/api/v1/me", session).body().get("username").asString())
        .isEqualTo(maya.username());
    assertThat(get("/api/v1/me", maya.session()).status()).isEqualTo(401);
    assertThat(get("/api/v1/me", script).status()).isEqualTo(200);
    assertThat(login(maya.username(), PASSWORD).status()).isEqualTo(401);
    assertThat(login(maya.username(), NEXT).status()).isEqualTo(200);

    Letter warning = letter(maya.email(), 2);
    assertThat(warning.subject()).isEqualTo("Your TeamFlow password changed");
    assertThat(warning.text() + warning.html())
        .contains(maya.username(), "/forgot-password")
        .doesNotContain(PASSWORD, NEXT);
  }

  @Test
  void itCanRevokeTheApiTokensToo() {
    Account maya = confirmed();
    String script = token(maya.session(), "PROGRAM", "Import");
    ask(maya.email());
    var request = new Recover(maya.email(), codeFor(maya.email(), 1), NEXT, true);
    assertThat(send(HttpMethod.POST, "/api/v1/auth/recovery/password", request, null).status())
        .isEqualTo(200);
    assertThat(get("/api/v1/me", script).status()).isEqualTo(401);
    assertThat(letter(maya.email(), 2).text()).contains("tokens were revoked");
  }

  @Test
  void aWrongCode_isRejected_andTheFifthIsTheLast() {
    Account maya = confirmed();
    ask(maya.email());
    String code = codeFor(maya.email(), 1);
    for (int i = 0; i < 5; i++) {
      assertInvalid(recover(maya.email(), wrong(code)));
    }
    assertInvalid(recover(maya.email(), code));
    assertThat(login(maya.username(), PASSWORD).status()).isEqualTo(200);
  }

  @Test
  void manyAttemptsAtOnce_areStillFive() {
    Account maya = confirmed();
    ask(maya.email());
    String code = codeFor(maya.email(), 1);
    IntStream.range(0, 20)
        .mapToObj(i -> CompletableFuture.supplyAsync(() -> recover(maya.email(), wrong(code))))
        .toList()
        .forEach(CompletableFuture::join);
    assertThat(jdbc.sql("SELECT max(attempts) FROM email_codes").query(Integer.class).single())
        .isEqualTo(5);
    assertInvalid(recover(maya.email(), code));
  }

  @Test
  void anExpiredCode_isRejected() {
    Account maya = confirmed();
    ask(maya.email());
    String code = codeFor(maya.email(), 1);
    assertThat(
            jdbc.sql(
                    """
                    SELECT extract(epoch FROM expires_at - now()) FROM email_codes
                    WHERE user_id = (SELECT id FROM app_users WHERE username = :username)
                    """)
                .param("username", maya.username())
                .query(Double.class)
                .single())
        .isBetween(590.0, 600.0);
    jdbc.sql("UPDATE email_codes SET expires_at = now() - interval '1 second'").update();
    assertInvalid(recover(maya.email(), code));
  }

  @Test
  void aUsedCode_isRejected_alsoTwiceAtOnce() {
    Account maya = confirmed();
    ask(maya.email());
    String code = codeFor(maya.email(), 1);
    List<Integer> results =
        IntStream.range(0, 4)
            .mapToObj(i -> CompletableFuture.supplyAsync(() -> recover(maya.email(), code)))
            .toList()
            .stream()
            .map(answer -> answer.join().status())
            .toList();
    assertThat(results).containsOnly(200, 400).containsOnlyOnce(200);
    assertInvalid(recover(maya.email(), code));
  }

  @Test
  void anotherCode_cancelsTheOneFromBefore() {
    Account maya = confirmed();
    ask(maya.email());
    String first = codeFor(maya.email(), 1);
    aMinutePasses("recovery:" + maya.email());
    ask(maya.email());
    String second = codeFor(maya.email(), 2);
    if (!first.equals(second)) {
      assertInvalid(recover(maya.email(), first));
    }
    assertThat(recover(maya.email(), second).status()).isEqualTo(200);
  }

  @Test
  void theCodeOfAnotherAccount_isRejected() {
    Account maya = confirmed();
    Account tomas = confirmed();
    ask(maya.email());
    ask(tomas.email());
    String ofTomas = codeFor(tomas.email(), 1);
    codeFor(maya.email(), 1);
    assertInvalid(recover(maya.email(), ofTomas));
    assertThat(recover(tomas.email(), ofTomas).status()).isEqualTo(200);
  }

  @Test
  void theCodeToConfirmAnEmail_doesNotRecoverAPassword_norTheOtherWayAround() {
    Account maya = confirmed();
    String next = maya.username() + "@example.org";
    send(HttpMethod.PUT, "/api/v1/me/email", new Change(next, PASSWORD), maya.session());
    String toConfirm = codeFor(next, 1);
    ask(maya.email());
    String toRecover = codeFor(maya.email(), 1);
    if (!toConfirm.equals(toRecover)) {
      assertInvalid(recover(maya.email(), toConfirm));
      assertInvalid(confirm(maya, toRecover));
    }
    assertInvalid(recover(next, toConfirm));
    assertThat(confirm(maya, toConfirm).status()).isEqualTo(200);
  }

  @Test
  void anEmailWithoutConfirming_recoversNothing_andNobodyIsTold() {
    String email = newName("waiting") + "@example.com";
    signUp(email);
    codeFor(email, 1);
    Answer asked = ask(email);
    assertThat(asked.status()).isEqualTo(202);
    nothingElseArrives(email, 1);
    assertInvalid(recover(email, "123456"));
  }

  @Test
  void aCodeFromBeforeAnotherPasswordOrEmail_isRejected() {
    Account maya = confirmed();
    ask(maya.email());
    String code = codeFor(maya.email(), 1);
    String body =
        "{\"currentPassword\": \"%s\", \"newPassword\": \"a third password\"}".formatted(PASSWORD);
    call(HttpMethod.PUT, "/api/v1/me/password", body, maya.session());
    assertInvalid(recover(maya.email(), code));

    Account tomas = confirmed();
    ask(tomas.email());
    String other = codeFor(tomas.email(), 1);
    jdbc.sql("UPDATE app_users SET email = :next WHERE email = :email")
        .param("next", "other-" + tomas.email())
        .param("email", tomas.email())
        .update();
    assertInvalid(recover(tomas.email(), other));
  }

  @Test
  void aBadPassword_saysSo_withoutUsingTheCode() {
    Account maya = confirmed();
    ask(maya.email());
    String code = codeFor(maya.email(), 1);
    var common = new Recover(maya.email(), code, "password123", false);
    for (int i = 0; i < 6; i++) {
      Answer rejected = send(HttpMethod.POST, "/api/v1/auth/recovery/password", common, null);
      assertThat(rejected.text()).contains("newPassword", "most common");
    }
    assertThat(recover(maya.email(), code).status()).isEqualTo(200);
  }

  @Test
  void theLimits_areTheSameWithAndWithoutAnAccount() {
    for (String email : List.of(confirmed().email(), newName("nobody") + "@example.com")) {
      assertThat(ask(email).status()).isEqualTo(202);
      Answer tooSoon = ask(email);
      assertThat(tooSoon.status()).isEqualTo(429);
      assertThat(Integer.parseInt(tooSoon.headers().getFirst("Retry-After"))).isBetween(55, 61);
      for (int i = 0; i < 4; i++) {
        aMinutePasses("recovery:" + email);
        assertThat(ask(email).status()).isEqualTo(202);
      }
      aMinutePasses("recovery:" + email);
      Answer hour = ask(email);
      assertThat(hour.status()).isEqualTo(429);
      assertThat(Integer.parseInt(hour.headers().getFirst("Retry-After"))).isBetween(600, 721);
      for (int i = 0; i < 7; i++) {
        assertInvalid(recover(email, "000000"));
      }
    }
  }

  @Test
  void anAddress_hasItsOwnLimits() {
    String[] here = {"CF-Connecting-IP", "192.0.2.200"};
    String uri = "/api/v1/auth/recovery";
    for (int i = 0; i < 10; i++) {
      String body = json.writeValueAsString(new Ask(newName("x" + i) + "@example.com"));
      assertThat(call(HttpMethod.POST, uri, body, null, here).status()).isEqualTo(202);
    }
    String one = json.writeValueAsString(new Ask(newName("x") + "@example.com"));
    assertThat(call(HttpMethod.POST, uri, one, null, here).status()).isEqualTo(429);

    String check = json.writeValueAsString(new Recover("x@example.com", "123456", NEXT, null));
    for (int i = 0; i < 30; i++) {
      assertInvalid(call(HttpMethod.POST, uri + "/password", check, null, here));
    }
    assertThat(call(HttpMethod.POST, uri + "/password", check, null, here).status()).isEqualTo(429);
  }

  @Test
  void theDay_hasATop_andKeepsRoomForTheWarnings() {
    Account maya = confirmed();
    ask(maya.email());
    String code = codeFor(maya.email(), 1);
    jdbc.sql("UPDATE mail_days SET sent = 70").update();

    Account tomas = confirmed();
    assertThat(ask(tomas.email()).status()).as("nobody is told").isEqualTo(202);
    assertThat(recover(maya.email(), code).status()).isEqualTo(200);
    assertThat(letter(maya.email(), 2).subject()).contains("password changed");
    assertThat(mailbox.to(tomas.email())).isEmpty();
    assertThat(jdbc.sql("SELECT sent FROM mail_days").query(Integer.class).single()).isEqualTo(71);
  }

  @Test
  void theDatabaseAndTheLogs_haveNeitherTheCodeNorTheEmail(CapturedOutput output) {
    Account maya = confirmed();
    String next = maya.username() + "@example.org";
    send(HttpMethod.PUT, "/api/v1/me/email", new Change(next, PASSWORD), maya.session());
    confirm(maya, codeFor(next, 1));
    ask(next);
    String code = codeFor(next, 2);
    String saved =
        jdbc.sql("SELECT string_agg(c::text, ' ') FROM email_codes c").query(String.class).single();
    assertThat(saved).doesNotContain(code, next, "@");
    recover(next, wrong(code));
    recover(next, code);
    letter(next, 3);
    assertThat(output.getAll()).doesNotContain(maya.username() + "@", " " + code, NEXT);
  }

  @Test
  void aWrongRequest_tellsTheField() {
    for (String email : List.of("maya", "maya@example", "ma ya@example.com", "a@b.co\r\nBcc: x@y.co")) {
      Answer rejected = ask(email);
      assertThat(rejected.status()).as(email).isEqualTo(400);
      assertThat(rejected.body().get("fields").findValuesAsString("field")).containsExactly("email");
    }
    assertThat(recover("maya@example.com", "12345").text()).contains("must have 6 digits");
  }

  private Answer login(String username, String password) {
    String body = "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password);
    return post("/api/v1/auth/login", body, null);
  }
}
