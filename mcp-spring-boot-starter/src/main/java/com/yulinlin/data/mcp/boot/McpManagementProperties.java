package com.yulinlin.data.mcp.boot;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** {@code yulinlin.mcp.management.*}：管理 REST 接口。 */
@Validated
@ConfigurationProperties("yulinlin.mcp.management")
public class McpManagementProperties {
    @NotNull @Pattern(regexp = "/[A-Za-z0-9/_-]+")
    private String path = "/api/mcp";

    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }
}
