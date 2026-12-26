package com.amuryllis.teamflow_backend.support;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A mail server that sends nothing: it keeps what it receives. It only listens on this machine, and
 * only uses the JDK, so that it also runs on its own to see the emails while working:
 *
 * <pre>java src/test/java/com/amuryllis/teamflow_backend/support/Mailbox.java</pre>
 *
 * Each email becomes two files in `target/mail`: the `.html` opens in the browser.
 */
public class Mailbox {

  public record Letter(String to, String subject, String text, String html) {

    /** Its 6 digits, or null. */
    public String code() {
      Matcher found = Pattern.compile("(?m)^ {4}(\\d{6})$").matcher(text);
      return found.find() ? found.group(1) : null;
    }
  }

  private final List<Letter> letters = new CopyOnWriteArrayList<>();
  private final ServerSocket server;
  private final Consumer<Letter> onLetter;

  public Mailbox(int port, Consumer<Letter> onLetter) {
    try {
      this.server = new ServerSocket(port, 50, InetAddress.getLoopbackAddress());
    } catch (IOException e) {
      throw new IllegalStateException("Port " + port + " is not free", e);
    }
    this.onLetter = onLetter;
    Thread.ofPlatform().name("mailbox").daemon().start(this::listen);
  }

  public static void main(String[] args) throws Exception {
    Path folder = Files.createDirectories(Path.of("target", "mail"));
    int port = args.length > 0 ? Integer.parseInt(args[0]) : 1025;
    int[] count = {0};
    new Mailbox(
        port,
        letter -> {
          try {
            String name = "%03d".formatted(++count[0]);
            Path html = folder.resolve(name + ".html");
            Files.writeString(html, letter.html());
            Files.writeString(
                folder.resolve(name + ".txt"),
                "To: %s\nSubject: %s\n\n%s".formatted(letter.to(), letter.subject(), letter.text()));
            System.out.printf(
                "%s | %s | %s | %s%n",
                letter.to(),
                letter.subject(),
                letter.code() == null ? "-" : letter.code(),
                html.toUri());
          } catch (IOException e) {
            e.printStackTrace();
          }
        });
    System.out.printf("Waiting for emails on localhost:%d. Ctrl+C ends it.%n", port);
    Thread.currentThread().join();
  }

  public int port() {
    return server.getLocalPort();
  }

  public List<Letter> to(String email) {
    return letters.stream().filter(letter -> letter.to().equals(email)).toList();
  }

  private void listen() {
    while (!server.isClosed()) {
      try (Socket client = server.accept()) {
        talk(client);
      } catch (IOException e) {
        // One bad visitor does not close the server.
      }
    }
  }

  private void talk(Socket client) throws IOException {
    var in =
        new BufferedReader(
            new InputStreamReader(client.getInputStream(), StandardCharsets.ISO_8859_1));
    var out = new PrintStream(client.getOutputStream(), true, StandardCharsets.US_ASCII);
    String to = "";
    out.print("220 mailbox\r\n");
    for (String line = in.readLine(); line != null; line = in.readLine()) {
      String order = line.toUpperCase();
      if (order.startsWith("RCPT TO:")) {
        to = line.substring(line.indexOf('<') + 1, line.indexOf('>'));
        out.print("250 ok\r\n");
      } else if (order.equals("DATA")) {
        out.print("354 go on\r\n");
        StringBuilder message = new StringBuilder();
        for (line = in.readLine(); line != null && !line.equals("."); line = in.readLine()) {
          message.append(line.startsWith("..") ? line.substring(1) : line).append("\n");
        }
        Letter letter = read(to, message.toString());
        letters.add(letter);
        onLetter.accept(letter);
        out.print("250 kept\r\n");
      } else if (order.equals("QUIT")) {
        out.print("221 bye\r\n");
        return;
      } else {
        out.print("250 ok\r\n");
      }
    }
  }

  private static Letter read(String to, String message) {
    Matcher subject = Pattern.compile("(?m)^Subject: (.*(?:\n[ \t].*)*)").matcher(message);
    String title = subject.find() ? subject.group(1).replaceAll("\n[ \t]", " ") : "";
    return new Letter(to, title, part(message, "text/plain"), part(message, "text/html"));
  }

  private static String part(String message, String type) {
    int start = message.indexOf("Content-Type: " + type);
    if (start < 0) {
      return "";
    }
    int body = message.indexOf("\n\n", start) + 2;
    int end = message.indexOf("\n--", body);
    // The signature of the text also starts with two hyphens, but not with those of the parts.
    while (end >= 0 && !message.startsWith("\n------=_Part", end)) {
      end = message.indexOf("\n--", end + 1);
    }
    String content = message.substring(body, end < 0 ? message.length() : end);
    String headers = message.substring(start, body).toLowerCase();
    if (headers.contains("quoted-printable")) {
      return quotedPrintable(content);
    }
    return headers.contains("base64")
        ? new String(Base64.getMimeDecoder().decode(content), StandardCharsets.UTF_8)
        : content;
  }

  private static String quotedPrintable(String content) {
    var bytes = new ByteArrayOutputStream();
    String joined = content.replace("=\n", "");
    for (int i = 0; i < joined.length(); i++) {
      if (joined.charAt(i) == '=' && i + 2 < joined.length()) {
        bytes.write(Integer.parseInt(joined.substring(i + 1, i + 3), 16));
        i += 2;
      } else {
        bytes.write(joined.charAt(i));
      }
    }
    return bytes.toString(StandardCharsets.UTF_8);
  }
}
