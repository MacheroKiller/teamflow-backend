package com.amuryllis.teamflow_backend.mail;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Without all of them the server works the same, but it offers nothing that needs an email. */
@Component
public class MailSettings {

  private static final Logger log = LoggerFactory.getLogger(MailSettings.class);
  private static final int MIN_KEY = 32;

  private final String from;
  private final String codeKey;
  private final boolean isReady;

  MailSettings(
      @Value("${spring.mail.host}") String host,
      @Value("${spring.mail.username}") String username,
      @Value("${spring.mail.password}") String password,
      @Value("${app.mail.from}") String from,
      @Value("${app.mail.code-key}") String codeKey) {
    this.from = from.strip();
    this.codeKey = codeKey.strip();

    Map<String, Boolean> set = new LinkedHashMap<>();
    set.put("MAIL_HOST", !host.isBlank());
    set.put("MAIL_USERNAME", !username.isBlank());
    set.put("MAIL_PASSWORD", !password.isBlank());
    set.put("MAIL_FROM", !this.from.isEmpty());
    set.put("MAIL_CODE_KEY (32 characters or more)", this.codeKey.length() >= MIN_KEY);
    this.isReady = !set.containsValue(false);
    if (isReady) {
      log.info("Email is on");
    } else if (set.containsValue(true)) {
      // Only the names: a value here would end in the logs.
      log.warn("Email is off. Missing: {}", set.keySet().stream().filter(n -> !set.get(n)).toList());
    } else {
      log.info("Email is off: no account can confirm its email or recover its password");
    }
  }

  public boolean isReady() {
    return isReady;
  }

  /** Only for the codes: whoever steals the database cannot try the million that exist. */
  public String codeKey() {
    return codeKey;
  }

  String from() {
    return from;
  }
}
