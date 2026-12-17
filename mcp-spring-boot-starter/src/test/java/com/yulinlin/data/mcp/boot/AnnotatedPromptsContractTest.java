package com.yulinlin.data.mcp.boot;

import com.yulinlin.data.mcp.api.contract.PromptProviderContract;
import com.yulinlin.data.mcp.api.prompt.PromptProvider;
import com.yulinlin.data.mcp.api.security.Credential;
import com.yulinlin.data.mcp.api.security.Subject;
import com.yulinlin.data.mcp.boot.annotation.AnnotatedPrompts;
import com.yulinlin.data.mcp.api.annotation.McpPrompt;
import java.util.Map;

/** 注解模板满足 PromptProvider 契约。 */
class AnnotatedPromptsContractTest extends PromptProviderContract {
    @Override protected PromptProvider provider() {
        var prompts = new AnnotatedPrompts();
        var bean = new McpPromptTest.Prompts();
        for (var method : McpPromptTest.Prompts.class.getMethods()) {
            var annotation = method.getAnnotation(McpPrompt.class);
            if (annotation != null) prompts.add(bean, McpPromptTest.Prompts.class, method, annotation);
        }
        return prompts;
    }

    @Override protected Subject subject() {
        return new Subject(new Credential("token", "credential", "c", "admin", null, Map.of(), 0), StarterTestSupport.admin());
    }
}
