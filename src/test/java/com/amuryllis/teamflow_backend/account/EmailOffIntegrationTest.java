package com.amuryllis.teamflow_backend.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.TestPropertySource;

/** As the server starts without the variables: the compose file leaves them empty. */
@TestPropertySource(
    properties = {
      "spring.mail.host=",
      "spring.mail.username=",
      "spring.mail.password=",
      "app.mail.from=",
      "app.mail.code-key="
    })
class EmailOffIntegrationTest extends EmailTest {

  @Test
  void everythingElseWorks_andNothingOffersAnEmail() {
    assertThat(get("/api/v1/auth/options", null).body().get("recovery").asBoolean()).isFalse();
    String email = newName("maya") + "@example.com";
    Account maya = signUp(email);
    var answer = get("/api/v1/me/email", maya.session()).body();
    assertThat(answer.get("available").asBoolean()).isFalse();
    assertThat(answer.get("pendingEmail").isNull()).isTrue();

    assertThat(ask(email).status()).isEqualTo(409);
    assertThat(recover(email, "123456").status()).isEqualTo(409);
    assertThat(confirm(maya, "123456").status()).isEqualTo(409);
    assertThat(
            send(HttpMethod.PUT, "/api/v1/me/email", new Change(email, PASSWORD), maya.session())
                .status())
        .isEqualTo(409);
    assertThat(get("/actuator/health", null).text()).contains("UP");
    assertThat(mailbox.to(email)).isEmpty();
  }
}
