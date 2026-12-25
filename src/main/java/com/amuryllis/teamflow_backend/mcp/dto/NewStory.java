package com.amuryllis.teamflow_backend.mcp.dto;

import org.springframework.ai.mcp.annotation.McpToolParam;

public record NewStory(
    @McpToolParam(
            description =
                "Short, and it starts with a verb. Up to 200 characters.")
        String title,
    @McpToolParam(
            required = false,
            description =
                "Who needs it and why. Then \"Done when:\" and from 2 to 4 criteria that can be"
                    + " checked, one per line. Plain text, up to 5000 characters.")
        String description,
    @McpToolParam(
            required = false,
            description = "The id of a member of the project. Leave it out for nobody.")
        Long assigneeId) {}
