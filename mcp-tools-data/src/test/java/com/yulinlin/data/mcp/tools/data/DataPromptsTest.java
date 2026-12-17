package com.yulinlin.data.mcp.tools.data;

import com.yulinlin.data.mcp.api.contract.PromptProviderContract;
import com.yulinlin.data.mcp.api.prompt.PromptProvider;
import com.yulinlin.data.mcp.api.security.Account;
import com.yulinlin.data.mcp.api.security.Credential;
import com.yulinlin.data.mcp.api.security.Subject;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

/** 内置数据模板：契约、要求的工具、生成内容包含关键安全步骤。 */
class DataPromptsTest extends PromptProviderContract {
    @Override protected PromptProvider provider() { return new DataPrompts(); }

    @Override protected Subject subject() {
        return new Subject(new Credential("token", "c", "c", "admin", null, Map.of(), 0), Account.of("admin"));
    }

    @Test void requiredToolsMatchWhatTheTemplateUses() {
        var prompts = new DataPrompts();
        assertEquals(List.of("data.schema", "data.query", "data.execute"), prompts.requiredTools(DataPrompts.SAFE_MODIFY));
        assertEquals(List.of("data.schema", "data.query"), prompts.requiredTools(DataPrompts.ANALYZE_TABLE));
    }

    @Test void safeModifyKeepsTheConfirmationFlow() {
        String text = new DataPrompts().get(subject(), DataPrompts.SAFE_MODIFY, Map.of("group", "biz", "change", "关闭过期订单"))
                .messages().get(0).text();
        for (String step : List.of("biz", "关闭过期订单", "data.schema", "dryRun=true", "totalAffectedRows", "等我明确同意", "expectAffectedRows", "OUTCOME_UNKNOWN"))
            assertTrue(text.contains(step), step);
        String analyze = new DataPrompts().get(subject(), DataPrompts.ANALYZE_TABLE, Map.of("group", "biz", "table", "orders", "question", "退款率"))
                .messages().get(0).text();
        assertTrue(analyze.contains("orders") && analyze.contains("退款率") && analyze.contains("truncated"));
    }
}
