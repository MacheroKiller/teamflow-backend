package com.amuryllis.teamflow_backend.page;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Which part of a list. The first page is 1. */
public record PageQuery(
    @Schema(example = "1", defaultValue = "1") @Min(1) @Max(100_000) Integer page,
    @Schema(example = "20", defaultValue = "20") @Min(1) @Max(100) Integer size) {

  public PageQuery {
    page = page == null ? 1 : page;
    size = size == null ? 20 : size;
  }

  public Pageable pageable() {
    return pageable(Sort.unsorted());
  }

  public Pageable pageable(Sort sort) {
    return PageRequest.of(page - 1, size, sort);
  }
}
