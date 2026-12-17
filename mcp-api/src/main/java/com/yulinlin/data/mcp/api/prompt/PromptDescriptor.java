package com.yulinlin.data.mcp.api.prompt;

import java.util.List;
import java.util.Objects;

/**
 * prompts/list 中的一项。获取需要权限 {@code prompt:<name>:get}。
 * @param title 可选的展示名称，可以为 null
 */
public record PromptDescriptor(String name, String title, String description, List<PromptArgument> arguments) {
    public PromptDescriptor {
        Objects.requireNonNull(name, "name");
        arguments = arguments == null ? List.of() : List.copyOf(arguments);
    }

    public PromptDescriptor(String name, String description, List<PromptArgument> arguments) { this(name, null, description, arguments); }
}
