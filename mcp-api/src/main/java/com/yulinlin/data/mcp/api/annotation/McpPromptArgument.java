package com.yulinlin.data.mcp.api.annotation;

import com.yulinlin.data.mcp.api.McpSpi;

import java.lang.annotation.*;

/** {@link McpPrompt} 方法参数（或 record 组件）的说明。 */
@Target({ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@McpSpi
public @interface McpPromptArgument {
    /** 参数名；为空时取 Java 参数名 / 组件名。 */
    String name() default "";

    String description() default "";

    boolean required() default true;
}
