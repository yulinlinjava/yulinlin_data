package com.yulinlin.data.mcp.api.annotation;

import com.yulinlin.data.mcp.api.McpSpi;

import java.lang.annotation.*;

/**
 * 把 Spring Bean 的 public 方法暴露为 MCP 提示词模板（prompts/get）。
 * <p>
 * 方法参数（模板参数都是字符串）：
 * <ul>
 *   <li>任意个 {@code String} 参数，每个是一个模板参数，名称取 {@link McpPromptArgument#name()} 或参数名；</li>
 *   <li>或者一个 record，每个 {@code String} 组件是一个模板参数；</li>
 *   <li>另可声明一个 {@link com.yulinlin.data.mcp.api.McpCallContext}。</li>
 * </ul>
 * 没有 {@link McpPromptArgument} 的参数默认必填。返回值：{@code String}（一条 user 消息）、
 * {@link com.yulinlin.data.mcp.api.prompt.PromptMessage}、{@code List<PromptMessage>} 或
 * {@link com.yulinlin.data.mcp.api.prompt.PromptResult}。
 * <p>
 * 获取需要 {@code prompt:<name>:get}，并且调用方要能调用 {@link #tools()} 中的每个工具。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@McpSpi
public @interface McpPrompt {
    /** 模板名，1–128 位字母、数字或 {@code _.-}。 */
    String name();

    String description();

    /** 可选的展示名称。 */
    String title() default "";

    /** 模板引导 AI 使用的工具名；调用方必须都能调用，模板才会出现在列表里。 */
    String[] tools() default {};
}
