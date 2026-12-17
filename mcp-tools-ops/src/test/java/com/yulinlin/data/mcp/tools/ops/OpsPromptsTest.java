package com.yulinlin.data.mcp.tools.ops;

import com.yulinlin.data.mcp.api.contract.PromptProviderContract;
import com.yulinlin.data.mcp.api.prompt.PromptProvider;
import com.yulinlin.data.mcp.api.security.Account;
import com.yulinlin.data.mcp.api.security.Credential;
import com.yulinlin.data.mcp.api.security.Subject;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

/** 内置运维模板：契约、要求的工具、内容只读且变更需确认。 */
class OpsPromptsTest extends PromptProviderContract {
    @Override protected PromptProvider provider() { return new OpsPrompts("node-7"); }

    @Override protected Subject subject() {
        return new Subject(new Credential("token", "c", "c", "admin", null, Map.of(), 0), Account.of("admin"));
    }

    @Test void diagnoseLoadIsReadOnlyFirst() {
        var prompts = new OpsPrompts("node-7");
        assertEquals(List.of("server_info", "process_list"), prompts.requiredTools(OpsPrompts.DIAGNOSE_LOAD));
        String text = prompts.get(subject(), OpsPrompts.DIAGNOSE_LOAD, Map.of("symptom", "CPU 100%")).messages().get(0).text();
        for (String part : List.of("node-7", "CPU 100%", "server_info", "process_list", "stopIdentity", "等我明确同意"))
            assertTrue(text.contains(part), part);
        assertTrue(prompts.get(subject(), OpsPrompts.DIAGNOSE_LOAD, Map.of()).messages().get(0).text().contains("全面"));
    }
}
