package com.amuryllis.teamflow_backend.account;

import java.io.Console;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * For who forgot their password: there is no email to recover it. Whoever manages the server runs
 *
 * <pre>docker exec -it teamflow-backend java -jar app.jar reset-password USERNAME</pre>
 *
 * It asks for the password without showing it, so it never is in the history of the shell or in the
 * list of processes. It does not start the server.
 */
public final class ResetPassword {

  public static final String COMMAND = "reset-password";

  private ResetPassword() {}

  /** The exit code of the program. */
  public static int run(String... args) {
    Console console = System.console();
    if (args.length != 2 || console == null) {
      System.err.println(
          "Usage, from a terminal: docker exec -it teamflow-backend java -jar app.jar "
              + COMMAND
              + " USERNAME");
      return 2;
    }
    try (Connection connection = connect()) {
      String username = findUsername(connection, args[1]);
      if (username == null) {
        console.printf("There is no user %s%n", args[1]);
        return 1;
      }
      String password = ask(console, username);
      if (password == null) {
        return 1;
      }
      String answer = console.readLine("Revoke their API tokens too? [y/N] ");
      boolean revokeTokens = answer != null && answer.strip().equalsIgnoreCase("y");

      reset(connection, username, password, revokeTokens);
      console.printf("Done. %s has a new password, and their open sessions are closed.%n", username);
      return 0;
    } catch (SQLException e) {
      System.err.println("Nothing changed. The database answered: " + e.getMessage());
      return 1;
    }
  }

  /** Null when it is not good enough, or when both are not the same. */
  private static String ask(Console console, String username) {
    char[] first = console.readPassword("New password for %s: ", username);
    char[] second = console.readPassword("Write it again: ");
    if (first == null || !Arrays.equals(first, second)) {
      console.printf("They are not the same. Nothing changed.%n");
      return null;
    }
    String password = new String(first);
    String problem = new PasswordRules().problemOf(password).orElse(null);
    if (problem != null) {
      console.printf("The password %s. Nothing changed.%n", problem);
      return null;
    }
    return password;
  }

  static String findUsername(Connection connection, String username) throws SQLException {
    try (PreparedStatement query =
        connection.prepareStatement(
            "SELECT username FROM app_users WHERE lower(username) = lower(?)")) {
      query.setString(1, username);
      ResultSet found = query.executeQuery();
      return found.next() ? found.getString(1) : null;
    }
  }

  static void reset(Connection connection, String username, String password, boolean revokeTokens)
      throws SQLException {
    connection.setAutoCommit(false);
    update(
        connection,
        "UPDATE app_users SET password_hash = ?, session_version = session_version + 1"
            + " WHERE username = ?",
        new BCryptPasswordEncoder().encode(password),
        username);
    if (revokeTokens) {
      update(
          connection,
          "UPDATE personal_access_tokens SET revoked_at = now() WHERE revoked_at IS NULL"
              + " AND user_id = (SELECT id FROM app_users WHERE username = ?)",
          username);
    }
    connection.commit();
  }

  private static void update(Connection connection, String sql, String... values)
      throws SQLException {
    try (PreparedStatement update = connection.prepareStatement(sql)) {
      for (int i = 0; i < values.length; i++) {
        update.setString(i + 1, values[i]);
      }
      update.executeUpdate();
    }
  }

  /** With the same variables as the server, which its container already has. */
  private static Connection connect() throws SQLException {
    String url = System.getenv("SPRING_DATASOURCE_URL");
    if (url == null) {
      throw new SQLException("SPRING_DATASOURCE_URL is missing. Run it inside the container");
    }
    return DriverManager.getConnection(
        url,
        System.getenv("SPRING_DATASOURCE_USERNAME"),
        System.getenv("SPRING_DATASOURCE_PASSWORD"));
  }
}
