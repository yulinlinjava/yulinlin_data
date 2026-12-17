package com.yulinlin.data.mcp.api.prompt;

import java.util.List;

public record PromptResult(String description, List<PromptMessage> messages) {
    public PromptResult { messages = messages == null ? List.of() : List.copyOf(messages); }
}
