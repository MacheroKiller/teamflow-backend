package com.amuryllis.teamflow_backend.error;

/** It does not exist, or the user must not know that it does: both answer the same. */
public class NotFoundException extends RuntimeException {

  public NotFoundException(String what, Object id) {
    super("%s %s does not exist".formatted(what, id));
  }
}
