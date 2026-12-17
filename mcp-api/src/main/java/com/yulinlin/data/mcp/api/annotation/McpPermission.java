package com.yulinlin.data.mcp.api.annotation;

import com.yulinlin.data.mcp.api.McpSpi;

import java.lang.annotation.*;

/**
 * 工具调用除 {@code tool:<name>:invoke} 外还需要的权限，写法 {@code type:id:action}。
 * id 中可以用 {@code {json-pointer}} 引用参数，例如 {@code @McpPermission("data:{/group}:read")}；
 * 引用的参数缺失或不是标量时调用被拒绝（INVALID_ARGUMENT）。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Repeatable(McpPermission.List.class)
@McpSpi
public @interface McpPermission {
    String value();

    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @Documented
    @interface List {
        McpPermission[] value();
    }
}
