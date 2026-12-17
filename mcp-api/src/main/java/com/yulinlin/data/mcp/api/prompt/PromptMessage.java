package com.yulinlin.data.mcp.api.prompt;

import java.util.Objects;

/** 模板中的一条文本消息；role 为 user 或 assistant。 */
public record PromptMessage(String role, String text) {
    public PromptMessage {
        if (!"user".equals(role) && !"assistant".equals(role)) throw new IllegalArgumentException("role 只能是 user 或 assistant: " + role);
        Objects.requireNonNull(text, "text");
    }

    public static PromptMessage user(String text) { return new PromptMessage("user", text); }

    public static PromptMessage assistant(String text) { return new PromptMessage("assistant", text); }
}
