package com.amuryllis.teamflow_backend.change;

import java.util.Objects;

/**
 * A value before and after. The assignee and the sprint are kept by id, to undo the change, and by
 * the name they had, to tell it.
 */
public record FieldChange(String field, String from, String to, String fromName, String toName) {

  public static final String TITLE = "title";
  public static final String DESCRIPTION = "description";
  public static final String ASSIGNEE = "assignee";
  public static final String STATUS = "status";
  public static final String SPRINT = "sprint";
  public static final String POSITION = "position";
  public static final String NAME = "name";
  public static final String GOAL = "goal";
  public static final String STARTS_ON = "startsOn";
  public static final String ENDS_ON = "endsOn";

  public static FieldChange of(String field, Object from, Object to) {
    return named(field, from, to, null, null);
  }

  public static FieldChange named(
      String field, Object from, Object to, String fromName, String toName) {
    return new FieldChange(
        field, Objects.toString(from, null), Objects.toString(to, null), fromName, toName);
  }

  /** The status, the sprint and the position are one thing: where the story is. */
  public static boolean isPlace(String field) {
    return STATUS.equals(field) || SPRINT.equals(field) || POSITION.equals(field);
  }

  public boolean differs() {
    return !Objects.equals(from, to);
  }

  public FieldChange reversed() {
    return new FieldChange(field, to, from, toName, fromName);
  }
}
