package com.amuryllis.teamflow_backend.mail;

import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * Sends the emails apart from the requests. Whoever asks for a code gets the same answer, just as
 * fast, whether the email has an account or not: finding it out happens here, once they left.
 *
 * <p>The logs never have an address. The errors of the mail server do, so only their kind is kept.
 */
@Component
public class Mailer {

  private static final Logger log = LoggerFactory.getLogger(Mailer.class);
  // Far above what a day allows: only a flood fills it.
  private static final int MAX_WAITING = 200;

  private final MailSettings settings;
  private final ObjectProvider<JavaMailSender> sender;
  private final JdbcClient jdbc;
  private final String webUrl;
  private final ThreadPoolExecutor worker =
      new ThreadPoolExecutor(
          1,
          1,
          0,
          TimeUnit.SECONDS,
          new ArrayBlockingQueue<>(MAX_WAITING),
          Thread.ofPlatform().name("mailer").factory());

  Mailer(
      MailSettings settings,
      ObjectProvider<JavaMailSender> sender,
      JdbcClient jdbc,
      @Value("${app.web-url}") String webUrl) {
    this.settings = settings;
    this.sender = sender;
    this.jdbc = jdbc;
    this.webUrl = webUrl;
  }

  /** Decides what to send, and sends it, once the request has its answer. */
  public void later(Runnable work) {
    if (!settings.isReady()) {
      return;
    }
    try {
      worker.execute(() -> run(work));
    } catch (RejectedExecutionException e) {
      log.warn("Too many emails are waiting: one was dropped");
    }
  }

  /** Only inside `later`. */
  public void send(String to, Mail mail) {
    if (!takeOneOfToday(mail.kind())) {
      log.warn("No emails left today for {}: one was not sent", mail.kind());
      return;
    }
    JavaMailSender server = sender.getObject();
    MimeMessage message = server.createMimeMessage();
    try {
      var helper = new MimeMessageHelper(message, true, "UTF-8");
      helper.setFrom(new InternetAddress(settings.from(), "TeamFlow", "UTF-8"));
      helper.setTo(to);
      helper.setSubject(mail.subject());
      helper.setText(MailPage.text(mail, webUrl), MailPage.html(mail, webUrl));
      // So that no "out of office" answers it.
      message.setHeader("Auto-Submitted", "auto-generated");
      server.send(message);
      log.info("Email sent: {}", mail.kind());
    } catch (Exception e) {
      log.warn("Could not send an email of {}: {}", mail.kind(), causes(e));
    }
  }

  private void run(Runnable work) {
    try {
      work.run();
    } catch (RuntimeException e) {
      log.error("Could not prepare an email: {}", causes(e));
    }
  }

  /** Counted in the database, before sending: a restart does not start the day again. */
  private boolean takeOneOfToday(MailKind kind) {
    return jdbc.sql(
                """
                INSERT INTO mail_days (day, sent) VALUES ((now() AT TIME ZONE 'UTC')::date, 1)
                ON CONFLICT (day) DO UPDATE SET sent = mail_days.sent + 1
                WHERE mail_days.sent < :ceiling
                """)
            .param("ceiling", kind.dailyCeiling())
            .update()
        == 1;
  }

  private static String causes(Throwable error) {
    StringBuilder names = new StringBuilder(error.getClass().getSimpleName());
    for (Throwable cause = error.getCause(); cause != null; cause = cause.getCause()) {
      names.append(" < ").append(cause.getClass().getSimpleName());
    }
    return names.toString();
  }

  /** What is already waiting still goes out. */
  @EventListener(ContextClosedEvent.class)
  void close() throws InterruptedException {
    worker.shutdown();
    worker.awaitTermination(10, TimeUnit.SECONDS);
  }
}
