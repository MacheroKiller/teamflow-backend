package com.amuryllis.teamflow_backend.mcp;

import com.amuryllis.teamflow_backend.auth.CurrentUser;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.function.BiFunction;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;
import org.springframework.ai.mcp.annotation.method.tool.AbstractSyncMcpToolMethodCallback;
import org.springframework.ai.mcp.annotation.method.tool.ReturnMode;

/** Runs a tool. Checks the permission of the token, and turns every failure into advice. */
class ToolCall extends AbstractSyncMcpToolMethodCallback<McpTransportContext, McpSyncRequestContext>
    implements BiFunction<McpTransportContext, CallToolRequest, CallToolResult> {

  private final Tool tool;
  private final CurrentUser currentUser;
  private final ToolErrors toolErrors;

  ToolCall(
      Tool tool, Method method, Object tools, CurrentUser currentUser, ToolErrors toolErrors) {
    super(ReturnMode.TEXT, method, tools);
    this.tool = tool;
    this.currentUser = currentUser;
    this.toolErrors = toolErrors;
  }

  static boolean isAllowed(Tool tool, CurrentUser currentUser) {
    return tool.annotations().readOnlyHint() || currentUser.canWrite();
  }

  @Override
  public CallToolResult apply(McpTransportContext context, CallToolRequest request) {
    if (!isAllowed(tool, currentUser)) {
      return error(
          "This token can only read. To change something, a person has to create another one with"
              + " permission to read and write, in TeamFlow, under API tokens.");
    }
    try {
      Map<String, Object> values = request.arguments() == null ? Map.of() : request.arguments();
      return processResult(callMethod(buildMethodArguments(context, values, request)));
    } catch (RuntimeException failure) {
      return error(toolErrors.explain(tool.name(), failure));
    }
  }

  // No tool asks for the context of the request.

  @Override
  protected boolean isExchangeOrContextType(Class<?> type) {
    return McpTransportContext.class.isAssignableFrom(type);
  }

  @Override
  protected McpSyncRequestContext createRequestContext(
      McpTransportContext context, CallToolRequest request) {
    throw new UnsupportedOperationException();
  }

  @Override
  protected McpTransportContext resolveTransportContext(McpTransportContext context) {
    return context;
  }

  private static CallToolResult error(String text) {
    return CallToolResult.builder().isError(true).addTextContent(text).build();
  }
}
