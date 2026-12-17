package com.yulinlin.data.mcp.api;

import java.lang.annotation.*;

/**
 * 标记对外的扩展点（SPI）：外部项目实现或调用它们来接入 MCP。
 * <ul>
 *   <li>{@link Stability#STABLE}：语义与签名受兼容承诺，3.x 内只做向后兼容的增加（新增方法带默认实现）。</li>
 *   <li>{@link Stability#EXPERIMENTAL}：对应能力尚在后续阶段实现，签名可能调整。</li>
 * </ul>
 * 没有本注解的公开类型属于框架内部实现，外部项目不应依赖（另见 {@link McpInternal}）。
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface McpSpi {
    Stability value() default Stability.STABLE;

    enum Stability { STABLE, EXPERIMENTAL }
}
