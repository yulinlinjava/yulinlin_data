package com.yulinlin.data.mcp.tools.script;

import tools.jackson.databind.ObjectMapper;
import com.yulinlin.data.mcp.tools.data.DataService;
import com.yulinlin.data.mcp.tools.data.DataToolsAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/** 引入 mcp-tools-script 即启用 data.analyze；前提是数据工具已启用（配置了 yulinlin.mcp.tools.data.groups）。 */
@AutoConfiguration(after = DataToolsAutoConfiguration.class)
@ConditionalOnBean(DataService.class)
@EnableConfigurationProperties(ScriptToolsProperties.class)
public class ScriptToolsAutoConfiguration {
    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    public ScriptSandbox mcpScriptSandbox(ObjectMapper json) { return new ScriptSandbox(json); }

    @Bean
    @ConditionalOnMissingBean
    public AnalyzeTool mcpAnalyzeTool(DataService data, ScriptSandbox sandbox, ScriptToolsProperties properties, ObjectMapper json) {
        return new AnalyzeTool(data, sandbox, properties, json);
    }
}
