package com.amuryllis.teamflow_backend.page;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/** One page of a list. Every list of the API has this shape. */
public record PageResponse<T>(
    List<T> items,
    @Schema(example = "1") int page,
    @Schema(example = "20") int size,
    @Schema(example = "1") long totalItems,
    @Schema(example = "1") int totalPages) {

  public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> toItem) {
    return new PageResponse<>(
        page.getContent().stream().map(toItem).toList(),
        page.getNumber() + 1,
        page.getSize(),
        page.getTotalElements(),
        page.getTotalPages());
  }
}
