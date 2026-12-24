package com.amuryllis.teamflow_backend.error;

/** A value that is well formed but means nothing here. */
public class InvalidRequestException extends RuntimeException {

  private final String field;

  public InvalidRequestException(String field, String message) {
    super(message);
    this.field = field;
  }

  public String field() {
    return field;
  }
}
