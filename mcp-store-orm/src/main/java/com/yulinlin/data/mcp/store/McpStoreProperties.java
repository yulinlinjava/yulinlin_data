package com.yulinlin.data.mcp.store;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** {@code yulinlin.mcp.store.*}：MCP 专用表所在的数据源组。 */
@Validated
@ConfigurationProperties("yulinlin.mcp.store")
public class McpStoreProperties {
    /** 数据源组；只有一个数据源时可以不配。 */
    private String group;

    public String getGroup() { return group; }
    public void setGroup(String group) { this.group = group; }
}
