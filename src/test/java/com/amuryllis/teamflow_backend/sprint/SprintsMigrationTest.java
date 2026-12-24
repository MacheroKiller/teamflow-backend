package com.amuryllis.teamflow_backend.sprint;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class SprintsMigrationTest {

  private static final String OLD_COLUMNS =
      """
      SELECT string_agg(concat_ws('|', id, project_id, assignee_id, title, description, status,
          created_at, updated_at), E'\\n' ORDER BY id) FROM stories
      """;

  @Container
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

  private JdbcClient jdbc;
  private String storiesBefore;

  @BeforeEach
  void migrateADatabaseWithData() {
    var dataSource =
        new DriverManagerDataSource(
            postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    jdbc = JdbcClient.create(dataSource);

    var flyway = Flyway.configure().dataSource(dataSource).cleanDisabled(false);
    flyway.load().clean();
    flyway.target("5").load().migrate();
    jdbc.sql(
            """
            INSERT INTO app_users (username, password_hash) VALUES ('alice', 'x');
            INSERT INTO workspaces (name) VALUES ('One');
            INSERT INTO projects (workspace_id, name) VALUES (1, 'P1'), (1, 'P2'), (1, 'Empty');
            INSERT INTO stories (project_id, assignee_id, title, description, status) VALUES
              (1, 1, 'A', 'text', 'TODO'),
              (2, NULL, 'B', NULL, 'TODO'),
              (1, NULL, 'C', NULL, 'DONE'),
              (1, NULL, 'D', NULL, 'TODO');
            """)
        .update();
    storiesBefore = jdbc.sql(OLD_COLUMNS).query(String.class).single();

    flyway.target("latest").load().migrate();
  }

  @Test
  void existingStories_goToTheFirstSprint_inTheirOrder_andKeepTheirData() {
    assertThat(jdbc.sql(OLD_COLUMNS).query(String.class).single()).isEqualTo(storiesBefore);
    assertThat(
            list(
                """
                SELECT s.title || ' #' || s.ref || ' ' || s.status || ' ' || s.position
                    || ' ' || p.name || ' ' || sp.name || ' ' || sp.status
                FROM stories s
                JOIN sprints sp ON sp.id = s.sprint_id AND sp.project_id = s.project_id
                JOIN projects p ON p.id = s.project_id
                ORDER BY s.id
                """))
        .containsExactly(
            "A #1 TODO 0 P1 Sprint 1 ACTIVE",
            "B #1 TODO 0 P2 Sprint 1 ACTIVE",
            "C #2 DONE 0 P1 Sprint 1 ACTIVE",
            "D #3 TODO 1 P1 Sprint 1 ACTIVE");
    assertThat(list("SELECT name FROM sprints WHERE starts_on IS NULL AND ends_on IS NULL"))
        .hasSize(3);
  }

  /** The previous backend knows none of the new columns: it must be able to come back. */
  @Test
  void previousBackend_canStillInsert() {
    jdbc.sql("INSERT INTO app_users (username, password_hash) VALUES ('old', 'x')").update();
    jdbc.sql("INSERT INTO projects (workspace_id, name) VALUES (1, 'Old')").update();
    jdbc.sql("INSERT INTO stories (project_id, title, status) VALUES (1, 'E', 'TODO')").update();
    jdbc.sql("INSERT INTO stories (project_id, title, status) VALUES (3, 'F', 'TODO')").update();

    assertThat(list("SELECT title || ' #' || ref FROM stories WHERE title IN ('E', 'F')"))
        .containsExactlyInAnyOrder("E #4", "F #1");
  }

  private List<String> list(String sql) {
    return jdbc.sql(sql).query(String.class).list();
  }
}
