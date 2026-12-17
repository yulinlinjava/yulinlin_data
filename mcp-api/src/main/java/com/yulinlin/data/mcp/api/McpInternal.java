package com.yulinlin.data.mcp.api;

import java.lang.annotation.*;

/** 标记因技术原因而公开的内部实现类：不受兼容承诺，随时可能修改或删除，外部项目不要直接使用。 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface McpInternal { }
