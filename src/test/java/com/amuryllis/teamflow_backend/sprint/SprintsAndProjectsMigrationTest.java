package com.amuryllis.teamflow_backend.sprint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** From V8, what is in production, with its data. */
@Testcontainers
class SprintsAndProjectsMigrationTest {

  private static final List<String> TABLES =
      List.of("projects", "sprints", "stories", "story_changes", "personal_access_tokens");

  @Container
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

  private JdbcClient jdbc;
  private List<String> before;

  @BeforeEach
  void migrateADatabaseWithData() {
    var dataSource =
        new DriverManagerDataSource(
            postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    jdbc = JdbcClient.create(dataSource);
    var flyway = Flyway.configure().dataSource(dataSource).cleanDisabled(false);
    flyway.load().clean();
    flyway.target("8").load().migrate();
    jdbc.sql(
            """
            INSERT INTO app_users (username, password_hash) VALUES ('alice', 'x');
            INSERT INTO workspaces (name) VALUES ('One');
            INSERT INTO workspace_members (workspace_id, user_id, role) VALUES (1, 1, 'OWNER');
            INSERT INTO projects (workspace_id, name) VALUES (1, 'P1'), (1, 'P2');
            INSERT INTO sprints (project_id, name, status, starts_on, ends_on) VALUES
              (1, 'Sprint 1', 'ACTIVE', '2026-12-14', '2026-12-28'),
              (2, 'Sprint 1', 'ACTIVE', NULL, NULL);
            INSERT INTO personal_access_tokens
              (user_id, name, token_hash, last_characters, scope, kind, expires_at)
              VALUES (1, 'Claude', 'h', 'abcd', 'READ_WRITE', 'ASSISTANT', now());
            INSERT INTO stories (project_id, sprint_id, title, status, position) VALUES
              (1, 1, 'A', 'DONE', 0), (1, 1, 'B', 'TODO', 0), (1, NULL, 'C', 'TODO', 0);
            INSERT INTO stories
              (project_id, sprint_id, title, proposed_by_token_id, proposed_batch_id)
              VALUES (1, 1, 'D', 1, gen_random_uuid());
            INSERT INTO story_changes (project_id, story_id, author_id, type, fields) VALUES
              (1, 1, 1, 'CREATED', '[]'), (1, 1, 1, 'EDITED', '[{"field": "title"}]');
            """)
        .update();
    before = TABLES.stream().map(this::rows).toList();

    flyway.target("latest").load().migrate();
  }

  @Test
  void nothingIsLost_andTheCurrentSprintIsStillTheActiveOne() {
    jdbc.sql("ALTER TABLE sprints DROP COLUMN goal, DROP COLUMN finished_at").update();
    jdbc.sql("ALTER TABLE story_changes DROP COLUMN subject").update();
    assertThat(TABLES.stream().map(this::rows).toList()).isEqualTo(before);
    assertThat(jdbc.sql("SELECT status FROM sprints").query(String.class).list())
        .containsExactly("ACTIVE", "ACTIVE");
  }

  /** The previous backend knows none of the new columns: it must be able to come back. */
  @Test
  void previousBackend_canStillInsert() {
    jdbc.sql("INSERT INTO projects (workspace_id, name) VALUES (1, 'Old')").update();
    jdbc.sql(
            "INSERT INTO sprints (project_id, name, status) VALUES (3, 'Sprint 1', 'ACTIVE')")
        .update();
    jdbc.sql(
            """
            INSERT INTO story_changes (project_id, story_id, author_id, type, fields)
            VALUES (1, 2, 1, 'MOVED', '[]')
            """)
        .update();
  }

  @Test
  void aChange_isOfAStoryOrHasASubject() {
    String insert =
        """
        INSERT INTO story_changes (project_id, story_id, subject, author_id, type, fields)
        VALUES (1, %s, %s, 1, 'EDITED', '[]')
        """;
    jdbc.sql(insert.formatted("NULL", "'Sprint 2'")).update();
    for (String wrong :
        List.of(insert.formatted("NULL", "NULL"), insert.formatted("1", "'Sprint 2'"))) {
      assertThatThrownBy(() -> jdbc.sql(wrong).update())
          .hasMessageContaining("chk_story_change_subject");
    }
  }

  private String rows(String table) {
    return jdbc.sql("SELECT string_agg(t::text, E'\\n' ORDER BY t.id) FROM " + table + " t")
        .query(String.class)
        .single();
  }
}
