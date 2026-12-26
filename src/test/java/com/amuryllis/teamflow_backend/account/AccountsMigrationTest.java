package com.amuryllis.teamflow_backend.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** From V9, with the users that are already there. */
@Testcontainers
class AccountsMigrationTest {

  @Container
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

  private JdbcClient jdbc;
  private FluentConfiguration flyway;

  @BeforeEach
  void createADatabaseWithUsers() {
    var dataSource =
        new DriverManagerDataSource(
            postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    jdbc = JdbcClient.create(dataSource);
    flyway = Flyway.configure().dataSource(dataSource).cleanDisabled(false);
    flyway.load().clean();
    flyway.target("9").load().migrate();
    insert("Alice");
    insert("bob");
  }

  @Test
  void theUsersStayAsTheyWere_andTheirSessionsToo() {
    flyway.target("latest").load().migrate();
    assertThat(
            jdbc.sql("SELECT username || password_hash || session_version FROM app_users ORDER BY id")
                .query(String.class)
                .list())
        .containsExactly("Alicex0", "bobx0");
    assertThatThrownBy(() -> insert("ALICE")).hasMessageContaining("any_case");
    insert("carol");
  }

  @Test
  void twoNamesThatOnlyDifferInCapitals_stopIt_withoutTouchingAnything() {
    insert("ALICE");
    assertThatThrownBy(() -> flyway.target("latest").load().migrate())
        .hasMessageContaining("uq_app_users_username_any_case");
    assertThat(
            jdbc.sql(
                    "SELECT count(*) FROM information_schema.columns WHERE column_name = 'session_version'")
                .query(Integer.class)
                .single())
        .isZero();
  }

  private void insert(String username) {
    jdbc.sql("INSERT INTO app_users (username, password_hash) VALUES (?, 'x')")
        .param(username)
        .update();
  }
}
