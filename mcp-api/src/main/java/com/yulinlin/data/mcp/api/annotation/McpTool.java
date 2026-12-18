package com.yulinlin.data.mcp.api.annotation;

import com.yulinlin.data.mcp.api.McpSpi;

import java.lang.annotation.*;

/**
 * 把 Spring Bean 的 public 方法暴露为 MCP 工具。方法参数：至多一个请求 DTO，另可声明一个
 * {@link com.yulinlin.data.mcp.api.McpCallContext}。调用权限固定包含 {@code tool:<name>:invoke}，
 * 按参数追加的权限用 {@link McpPermission} 声明，审计记录的参数字段用 {@link McpAudit} 声明。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@McpSpi
public @interface McpTool {
    /** 工具名，1–128 位字母、数字或 {@code _.-}。 */
    String name();

    String description();

    /** 可选的展示名称。 */
    String title() default "";

    /** 只读工具：审计异步写入、可被 {@code @readonly} scope 覆盖。 */
    boolean readOnly() default false;

    /** 是否可能破坏性修改；只读工具忽略此值。 */
    boolean destructive() default true;

    /** 相同参数重复调用是否没有额外影响。 */
    boolean idempotent() default false;

    /** 是否与外部世界交互（网络、外部系统）。 */
    boolean openWorld() default false;

    /**
     * 手写的参数 JSON Schema，留空则从方法参数自动生成。可以直接写 JSON，或写 {@code classpath:} 开头的资源路径。
     * 根必须是 {@code "type": "object"}。
     */
    String inputSchema() default "";

    /**
     * 手写的返回值 JSON Schema（只描述返回值本身，框架会包装成 {@code {data, warning}}），留空则从返回类型自动生成。
     * 可以直接写 JSON，或写 {@code classpath:} 开头的资源路径；引用请写成 {@code #/$defs/...}。
     */
    String outputSchema() default "";
}
