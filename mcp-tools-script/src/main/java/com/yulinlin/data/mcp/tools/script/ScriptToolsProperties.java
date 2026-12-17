package com.yulinlin.data.mcp.tools.script;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** {@code yulinlin.mcp.tools.script.*}。总时长沿用 {@code yulinlin.mcp.tools.data.timeout}。 */
@Validated
@ConfigurationProperties("yulinlin.mcp.tools.script")
public class ScriptToolsProperties {
    /** data.analyze 脚本内所有查询合计最多读取的行数，超出报错（不截断）。 */
    @Min(1) @Max(10_000_000)
    private int rowBudget = 200_000;

    public int getRowBudget() { return rowBudget; }
    public void setRowBudget(int rowBudget) { this.rowBudget = rowBudget; }
}
