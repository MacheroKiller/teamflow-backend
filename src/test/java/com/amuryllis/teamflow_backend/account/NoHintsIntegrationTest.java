package com.amuryllis.teamflow_backend.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * Whether an email or a username has an account must not show: not in the answer and not in how long
 * it takes. The times are the medians of requests that alternate, after some that warm up.
 */
class NoHintsIntegrationTest extends EmailTest {

  private static final int WARM_UP = 40;
  private static final int SAMPLES = 60;
  // Under a real network nobody can see less. And a busy machine must not fail the test.
  private static final double SMALL_MILLIS = 4;

  private static final String HASH = new BCryptPasswordEncoder().encode(PASSWORD);

  private record Login(String username, String password) {}

  @Test
  void askingForACode() {
    List<String> real = some(this::account);
    List<String> fake = some(i -> newName("nobody" + i) + "@example.com");
    compare("Ask for a code", real, fake, this::ask);
  }

  @Test
  void checkingACode() {
    List<String> real = some(this::account);
    List<String> fake = some(i -> newName("nobody" + i) + "@example.com");
    jdbc.sql("DELETE FROM email_codes").update();
    real.forEach(this::ask);
    fake.forEach(this::ask);
    // Each of them has a code, also the ones without an account.
    var codes = jdbc.sql("SELECT count(*) FROM email_codes").query(Integer.class);
    for (int i = 0; i < 100 && codes.single() < real.size() + fake.size(); i++) {
      pause(50);
    }
    assertThat(codes.single()).isEqualTo(real.size() + fake.size());
    compare("Check a wrong code", real, fake, email -> recover(email, "000000"));
  }

  @Test
  void loggingIn() {
    List<String> real = some(i -> account(i).split("@")[0]);
    List<String> fake = some(i -> newName("nobody" + i));
    compare(
        "Log in",
        real,
        fake,
        name -> send(HttpMethod.POST, "/api/v1/auth/login", new Login(name, "not this one"), null));
  }

  /** An account that confirmed its email. */
  private String account(int i) {
    String username = newName("real" + i);
    jdbc.sql("INSERT INTO app_users (username, password_hash, email) VALUES (?, ?, ?)")
        .params(username, HASH, username + "@example.com")
        .update();
    return username + "@example.com";
  }

  private static List<String> some(Function<Integer, String> create) {
    return IntStream.range(0, WARM_UP + SAMPLES).mapToObj(create::apply).toList();
  }

  private void compare(
      String step, List<String> real, List<String> fake, Function<String, Answer> request) {
    List<Double> ofReal = new ArrayList<>();
    List<Double> ofFake = new ArrayList<>();
    for (int i = 0; i < real.size(); i++) {
      // Each one goes first half of the times.
      boolean realFirst = i % 2 == 0;
      Answer first = timed(realFirst ? real.get(i) : fake.get(i), request, realFirst ? ofReal : ofFake);
      Answer second = timed(realFirst ? fake.get(i) : real.get(i), request, realFirst ? ofFake : ofReal);
      assertThat(second.status()).isEqualTo(first.status());
      assertThat(second.text()).isEqualTo(first.text());
      assertThat(headers(second)).isEqualTo(headers(first));
    }
    double a = median(ofReal);
    double b = median(ofFake);
    System.out.printf("TIMES | %s | real %.2f ms | fake %.2f ms%n", step, a, b);
    assertThat(Math.abs(a - b)).as(step).isLessThan(Math.max(SMALL_MILLIS, 0.2 * Math.max(a, b)));
  }

  private static Answer timed(String who, Function<String, Answer> request, List<Double> times) {
    long start = System.nanoTime();
    Answer answer = request.apply(who);
    times.add((System.nanoTime() - start) / 1e6);
    return answer;
  }

  private static Map<String, List<String>> headers(Answer answer) {
    Map<String, List<String>> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    answer.headers().forEach(headers::put);
    headers.remove("Date");
    // Tomcat closes each connection after 100 requests, whoever they are about.
    headers.remove("Connection");
    return headers;
  }

  private static double median(List<Double> times) {
    List<Double> sorted = times.subList(WARM_UP, times.size()).stream().sorted().toList();
    return (sorted.get(SAMPLES / 2 - 1) + sorted.get(SAMPLES / 2)) / 2;
  }
}
