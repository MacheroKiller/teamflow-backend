package com.amuryllis.teamflow_backend.error;

/** The user is known, but may not do this in this way. */
public class ForbiddenException extends RuntimeException {

  public ForbiddenException(String message) {
    super(message);
  }
}
