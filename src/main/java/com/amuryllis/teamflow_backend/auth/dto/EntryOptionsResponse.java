package com.amuryllis.teamflow_backend.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record EntryOptionsResponse(
    @Schema(
            example = "true",
            description = "Whether this server sends emails, and so can recover a password")
        boolean recovery) {}
