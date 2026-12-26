package com.amuryllis.teamflow_backend.account;

/** This server has no way to send emails. */
public class EmailOffException extends RuntimeException {

  public EmailOffException() {
    super("This server does not send emails");
  }
}
