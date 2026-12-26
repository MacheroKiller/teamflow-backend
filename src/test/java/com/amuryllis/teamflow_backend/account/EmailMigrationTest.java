package com.amuryllis.teamflow_backend.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** From V10, with the accounts that are already there. */
@Testcontainers
class EmailMigrationTest {

  @Container
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

  @Test
  void theAccountsStayAsTheyWere_withoutEmail() {
    var dataSource =
        new DriverManagerDataSource(
            postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    JdbcClient jdbc = JdbcClient.create(dataSource);
    var flyway = Flyway.configure().dataSource(dataSource);
    flyway.target("10").load().migrate();
    jdbc.sql(
            "INSERT INTO app_users (username, password_hash, session_version)"
                + " VALUES ('Alice', 'x', 3), ('bob', 'y', 0)")
        .update();
    flyway.target("latest").load().migrate();

    assertThat(
            jdbc.sql(
                    "SELECT concat_ws(' ', username, password_hash, session_version, email,"
                        + " pending_email) FROM app_users ORDER BY id")
                .query(String.class)
                .list())
        .containsExactly("Alice x 3", "bob y 0");
    jdbc.sql("UPDATE app_users SET pending_email = 'a@example.com'").update();
    jdbc.sql("UPDATE app_users SET email = 'a@example.com' WHERE username = 'bob'").update();
    assertThatThrownBy(
            () -> jdbc.sql("UPDATE app_users SET email = 'a@example.com'").update())
        .hasMessageContaining("uq_app_users_email");
    assertThatThrownBy(
            () ->
                jdbc.sql("UPDATE app_users SET email = 'A@example.com' WHERE username = 'bob'")
                    .update())
        .hasMessageContaining("ck_app_users_email_case");
  }
}
