package com.amuryllis.teamflow_backend.story;

import com.amuryllis.teamflow_backend.error.InvalidRequestException;
import com.amuryllis.teamflow_backend.sprint.enums.SprintStatus;
import com.amuryllis.teamflow_backend.story.dto.StoryQuery;
import com.amuryllis.teamflow_backend.workspace.WorkspaceMember;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.data.jpa.domain.Specification;

/** The filters of the list of stories. */
final class StorySpecifications {

  private static final Pattern REF = Pattern.compile("#?(\\d{1,9})");
  private static final char ESCAPE = '!';

  private StorySpecifications() {}

  static Specification<Story> visibleTo(String username) {
    return (story, query, cb) -> {
      var members = query.subquery(Long.class);
      var member = members.from(WorkspaceMember.class);
      members
          .select(member.get("id"))
          .where(
              cb.equal(member.get("workspace"), story.get("project").get("workspace")),
              cb.equal(member.get("user").get("username"), username));
      return cb.exists(members);
    };
  }

  static Specification<Story> matching(StoryQuery filters, String username) {
    return (story, query, cb) -> {
      List<Predicate> all = new ArrayList<>();
      boolean isArchived = Boolean.TRUE.equals(filters.archived());
      all.add(isArchived ? story.get("archivedAt").isNotNull() : story.get("archivedAt").isNull());
      boolean isProposed = Boolean.TRUE.equals(filters.proposed());
      all.add(
          isProposed ? story.get("proposedBy").isNotNull() : story.get("proposedBy").isNull());
      if (filters.projectId() != null) {
        all.add(cb.equal(story.get("project").get("id"), filters.projectId()));
      }
      if (filters.status() != null && !filters.status().isEmpty()) {
        all.add(story.get("status").in(filters.status()));
      }
      if (hasText(filters.sprint())) {
        all.add(sprint(filters.sprint().strip(), story, cb));
      }
      if (hasText(filters.assignee())) {
        all.add(assignee(filters.assignee().strip(), username, story, cb));
      }
      if (hasText(filters.search())) {
        all.add(text(filters.search().strip(), story, cb));
      }
      return cb.and(all.toArray(Predicate[]::new));
    };
  }

  private static Predicate sprint(String value, Root<Story> story, CriteriaBuilder cb) {
    return switch (value) {
      case "backlog" -> story.get("sprint").isNull();
      case "active" ->
          cb.equal(story.join("sprint", JoinType.LEFT).get("status"), SprintStatus.ACTIVE);
      default -> cb.equal(story.get("sprint").get("id"), id("sprint", value, "active, backlog"));
    };
  }

  private static Predicate assignee(
      String value, String username, Root<Story> story, CriteriaBuilder cb) {
    return switch (value) {
      case "none" -> story.get("assignee").isNull();
      case "me" -> cb.equal(story.join("assignee", JoinType.LEFT).get("username"), username);
      default -> cb.equal(story.get("assignee").get("id"), id("assignee", value, "me, none"));
    };
  }

  private static Predicate text(String value, Root<Story> story, CriteriaBuilder cb) {
    String pattern =
        "%" + value.toLowerCase(Locale.ROOT).replaceAll("[!%_]", ESCAPE + "$0") + "%";
    List<Predicate> any = new ArrayList<>();
    any.add(cb.like(cb.lower(story.get("title")), pattern, ESCAPE));
    any.add(cb.like(cb.lower(story.get("description")), pattern, ESCAPE));
    Matcher ref = REF.matcher(value);
    if (ref.matches()) {
      any.add(cb.equal(story.get("ref"), Integer.valueOf(ref.group(1))));
    }
    return cb.or(any.toArray(Predicate[]::new));
  }

  private static Long id(String field, String value, String words) {
    try {
      return Long.valueOf(value);
    } catch (NumberFormatException e) {
      throw new InvalidRequestException(field, "must be an id or one of: " + words);
    }
  }

  private static boolean hasText(String value) {
    return value != null && !value.isBlank();
  }
}
