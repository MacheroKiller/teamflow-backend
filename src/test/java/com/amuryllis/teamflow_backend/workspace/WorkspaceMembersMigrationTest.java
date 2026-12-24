package com.amuryllis.teamflow_backend.workspace;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class WorkspaceMembersMigrationTest {

  @Container
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

  @Test
  void existingUsers_keepEveryWorkspace_andNoDataChanges() {
    var dataSource =
        new DriverManagerDataSource(
            postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    var jdbc = JdbcClient.create(dataSource);

    Flyway.configure().dataSource(dataSource).target("4").load().migrate();
    jdbc.sql(
            """
            INSERT INTO app_users (username, password_hash)
            VALUES ('alice', 'x'), ('bob', 'x'), ('carol', 'x');
            INSERT INTO workspaces (name) VALUES ('One'), ('Two');
            INSERT INTO projects (workspace_id, name) VALUES (1, 'P1'), (2, 'P2');
            INSERT INTO stories (project_id, assignee_id, title, status)
            VALUES (1, 1, 'S1', 'TODO'), (2, 3, 'S2', 'DONE');
            """)
        .update();
    String storiesBefore = stories(jdbc);

    Flyway.configure().dataSource(dataSource).target("5").load().migrate();

    assertThat(
            jdbc.sql(
                    """
                    SELECT u.username || ':' || w.name || ':' || m.role
                    FROM workspace_members m
                    JOIN app_users u ON u.id = m.user_id
                    JOIN workspaces w ON w.id = m.workspace_id
                    """)
                .query(String.class)
                .list())
        .containsExactlyInAnyOrder(
            "alice:One:OWNER",
            "alice:Two:OWNER",
            "bob:One:OWNER",
            "bob:Two:OWNER",
            "carol:One:OWNER",
            "carol:Two:OWNER");
    assertThat(stories(jdbc)).isEqualTo(storiesBefore);
  }

  private static String stories(JdbcClient jdbc) {
    return jdbc.sql("SELECT string_agg(s::text, '|' ORDER BY id) FROM stories s")
        .query(String.class)
        .single();
  }
}
