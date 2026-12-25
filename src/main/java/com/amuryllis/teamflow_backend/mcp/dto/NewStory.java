package com.amuryllis.teamflow_backend.mcp.dto;

import org.springframework.ai.mcp.annotation.McpToolParam;

public record NewStory(
    @McpToolParam(
            description =
                "What has to be done, in one short sentence that starts with a verb. Up to 200"
                    + " characters.")
        String title,
    @McpToolParam(
            required = false,
            description = "Why it matters and when it is done. Plain text, up to 5000 characters.")
        String description,
    @McpToolParam(
            required = false,
            description = "The id of a member of the project. Leave it out for nobody.")
        Long assigneeId) {}
