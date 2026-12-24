package com.amuryllis.teamflow_backend.error;

/** The request is right, but not in the current state. */
public class ConflictException extends RuntimeException {

  public ConflictException(String message) {
    super(message);
  }
}
