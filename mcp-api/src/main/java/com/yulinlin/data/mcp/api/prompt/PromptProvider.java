package com.yulinlin.data.mcp.api.prompt;

import com.yulinlin.data.mcp.api.McpSpi;
import com.yulinlin.data.mcp.api.security.Subject;
import java.util.List;
import java.util.Map;

/**
 * 提示词模板（prompts/list、prompts/get）。也可以直接在 Spring Bean 方法上用
 * {@link com.yulinlin.data.mcp.api.annotation.McpPrompt} 声明，由 starter 注册。
 * <p>
 * 服务端统一授权：调用方需要 {@code prompt:<name>:get}（凭证 scope 覆盖且账号拥有），并且能调用
 * {@link #requiredTools(String)} 列出的每个工具（工具已注册、对调用方可见）；不满足时列表里看不到，获取返回 403。
 */
@McpSpi
public interface PromptProvider {
    /** 本 Provider 的全部模板；服务端再按权限过滤。 */
    List<PromptDescriptor> list(Subject subject);

    /** 是否由本 Provider 处理该名称。 */
    boolean handles(String name);

    /**
     * 生成模板内容。缺少必填参数或参数不合法时抛 IllegalArgumentException
     * （或 McpToolException），服务端返回 JSON-RPC -32602。
     */
    PromptResult get(Subject subject, String name, Map<String, String> arguments) throws Exception;

    /** 模板引导 AI 使用的工具；调用方必须都能调用，模板才可见。默认无要求。 */
    default List<String> requiredTools(String name) { return List.of(); }
}
