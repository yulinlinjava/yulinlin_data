package com.yulinlin.data.mcp.api.contract;

import com.yulinlin.data.mcp.api.error.McpToolException;
import com.yulinlin.data.mcp.api.prompt.PromptArgument;
import com.yulinlin.data.mcp.api.prompt.PromptProvider;
import com.yulinlin.data.mcp.api.security.Subject;
import org.junit.jupiter.api.Test;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link PromptProvider} 契约：名称合法且不重复、列出的模板都能处理、填齐必填参数即可生成非空消息、
 * 缺少必填参数时报参数错误、不认识的名称不处理。
 */
public abstract class PromptProviderContract {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_.-]{1,128}");

    protected abstract PromptProvider provider();

    /** 用于 list / get 的调用方。 */
    protected abstract Subject subject();

    /** 必填参数的示例值，默认 {@code "example"}；参数有格式要求时覆盖。 */
    protected String sample(String prompt, PromptArgument argument) { return "example"; }

    @Test void namesAreValidUniqueAndHandled() {
        var provider = provider();
        var names = new HashSet<String>();
        var prompts = provider.list(subject());
        assertFalse(prompts.isEmpty(), "至少提供一个模板");
        for (var prompt : prompts) {
            assertTrue(NAME.matcher(prompt.name()).matches(), "名称不合法: " + prompt.name());
            assertTrue(names.add(prompt.name()), "名称重复: " + prompt.name());
            assertTrue(provider.handles(prompt.name()), "列出的模板必须能处理: " + prompt.name());
            assertNotNull(prompt.description(), prompt.name());
            assertFalse(prompt.description().isBlank(), "缺少说明: " + prompt.name());
            assertNotNull(provider.requiredTools(prompt.name()));
            var argumentNames = new HashSet<String>();
            for (var argument : prompt.arguments()) assertTrue(argumentNames.add(argument.name()), "参数重复: " + argument.name());
        }
        assertFalse(provider.handles("contract.unknown-prompt"));
    }

    @Test void requiredArgumentsProduceMessages() throws Exception {
        var provider = provider();
        for (var prompt : provider.list(subject())) {
            var arguments = new LinkedHashMap<String, String>();
            for (var argument : prompt.arguments()) if (argument.required()) arguments.put(argument.name(), sample(prompt.name(), argument));
            var result = provider.get(subject(), prompt.name(), arguments);
            assertNotNull(result, prompt.name());
            assertFalse(result.messages().isEmpty(), "模板没有生成消息: " + prompt.name());
            for (var message : result.messages()) assertFalse(message.text().isBlank(), "空消息: " + prompt.name());
        }
    }

    @Test void missingRequiredArgumentIsAnArgumentError() {
        var provider = provider();
        for (var prompt : provider.list(subject())) {
            if (prompt.arguments().stream().noneMatch(PromptArgument::required)) continue;
            var error = assertThrows(Exception.class, () -> provider.get(subject(), prompt.name(), Map.of()), prompt.name());
            assertTrue(error instanceof IllegalArgumentException || error instanceof McpToolException,
                    () -> prompt.name() + " 缺少必填参数时应抛 IllegalArgumentException 或 McpToolException，实际: " + error);
        }
    }
}
