package com.yulinlin.data.mcp.tools.data;

import jakarta.validation.constraints.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code yulinlin.mcp.tools.data.*}。groups / write-groups 只是上限：调用方还必须拥有对应的
 * {@code data:<group>:read} / {@code data:<group>:write} 权限（令牌 scope 覆盖且账号拥有）。
 */
@Validated
@ConfigurationProperties("yulinlin.mcp.tools.data")
public class DataToolsProperties {
    /** 对 AI 可见的数据源组；{@code *} 表示项目中全部受支持的数据源组。为空时不启用数据工具。 */
    private List<@NotBlank String> groups = new ArrayList<>();
    /** 允许 data.execute / data.analyze 写入的数据源组（只支持 JDBC）；为空时不注册 data.execute。 */
    private List<@NotBlank String> writeGroups = new ArrayList<>();
    /** data.query 单次最多返回的行数。 */
    @Min(1) @Max(100_000)
    private int maxRows = 1000;
    /** 单次调用的总时长上限（含事务）。 */
    @NotNull
    private Duration timeout = Duration.ofSeconds(30);
    /** 同时执行的数据工具调用数，超出时返回 RATE_LIMITED。 */
    @Min(1) @Max(1000)
    private int maxConcurrency = 8;
    /** requestId 幂等记录保留时长（需要 IdempotencyStore），过期后同一编号可以再次执行。 */
    @NotNull
    private Duration requestIdRetention = Duration.ofDays(7);

    public List<String> getGroups() { return groups; }
    public void setGroups(List<String> groups) { this.groups = groups == null ? new ArrayList<>() : groups; }
    public List<String> getWriteGroups() { return writeGroups; }
    public void setWriteGroups(List<String> writeGroups) { this.writeGroups = writeGroups == null ? new ArrayList<>() : writeGroups; }
    public int getMaxRows() { return maxRows; }
    public void setMaxRows(int maxRows) { this.maxRows = maxRows; }
    public Duration getTimeout() { return timeout; }
    public void setTimeout(Duration timeout) { this.timeout = timeout; }
    public int getMaxConcurrency() { return maxConcurrency; }
    public void setMaxConcurrency(int maxConcurrency) { this.maxConcurrency = maxConcurrency; }
    public Duration getRequestIdRetention() { return requestIdRetention; }
    public void setRequestIdRetention(Duration requestIdRetention) { this.requestIdRetention = requestIdRetention; }

    /** 超时秒数（至少 1 秒）。 */
    public int timeoutSeconds() { return (int) Math.max(1, timeout.toSeconds()); }
}
