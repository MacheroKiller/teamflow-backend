package com.amuryllis.teamflow_backend.account;

/**
 * The same one for a code that is wrong, expired, used, of another account or of an email without
 * one. Nobody learns which.
 */
public class InvalidCodeException extends RuntimeException {

  public InvalidCodeException() {
    super("That code is not valid or has expired");
  }
}
