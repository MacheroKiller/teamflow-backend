package com.amuryllis.teamflow_backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

class JwtServiceTest {

  private static final String PUBLIC_SECRET =
      "dev-only-insecure-default-secret-key-please-change-in-real-environments-1234567890";

  @ParameterizedTest
  @ValueSource(strings = {"", "   ", PUBLIC_SECRET, " " + PUBLIC_SECRET})
  void withoutPrivateSecret_doesNotStart(String secret) {
    assertThatIllegalStateException()
        .isThrownBy(() -> new JwtService(secret, 1, new MockEnvironment()))
        .withMessageContaining("JWT_SECRET");
  }

  @Test
  void publicSecret_inProductionProfile_doesNotStart() {
    var environment = new MockEnvironment();
    environment.setActiveProfiles("prod");

    assertThatIllegalStateException()
        .isThrownBy(() -> new JwtService(PUBLIC_SECRET, 1, environment));
  }

  @Test
  void publicSecret_inDevProfile_starts() {
    var environment = new MockEnvironment();
    environment.setActiveProfiles("dev");

    var service = new JwtService(PUBLIC_SECRET, 1, environment);

    assertThat(service.sessionOf(service.generateToken("alice", 3)))
        .contains(new JwtService.Session("alice", 3));
  }
}
