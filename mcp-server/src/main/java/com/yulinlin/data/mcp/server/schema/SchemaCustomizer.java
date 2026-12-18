package com.yulinlin.data.mcp.server.schema;

import com.github.victools.jsonschema.generator.SchemaGeneratorConfigBuilder;
import tools.jackson.databind.node.ObjectNode;

/**
 * 业务方调整自动生成的工具 Schema 的扩展点；注册为 Spring Bean 即生效（多个时按 {@code @Order} 执行）。
 * <ul>
 *   <li>{@link #configure}：在生成器创建时调用一次，可追加 victools 模块、为特定类型提供自定义定义等，对所有工具生效。</li>
 *   <li>{@link #customize}：每个工具的 input / output Schema 生成后调用，可按工具名直接修改 JSON。</li>
 * </ul>
 * 在 {@code @McpTool(inputSchema / outputSchema)} 里手写的 Schema 不经过这里，原样使用。
 */
public interface SchemaCustomizer {
    enum Direction { INPUT, OUTPUT }

    /** 调整生成器配置（同一配置同时用于 input 与 output）。 */
    default void configure(SchemaGeneratorConfigBuilder builder) { }

    /**
     * 调整单个工具的 Schema。output 时传入的是业务返回值部分（即 {@code structuredContent.data} 的 Schema），
     * 外层的 {@code data / warning} 包装由框架负责。
     */
    default void customize(String tool, Direction direction, ObjectNode schema) { }
}
