package com.yulinlin.data.mcp.server;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;
import java.util.LinkedHashSet;
import java.util.Set;

/** {@code yulinlin.mcp.*}：服务开关、应用标识与传输层限制。 */
@Validated
@ConfigurationProperties("yulinlin.mcp")
public class McpServerProperties {
    private boolean enabled;
    /** 稳定的应用标识，所有存储按它隔离。 */
    @NotNull @Pattern(regexp = "[A-Za-z0-9_-]{1,64}", message = "必须为 1–64 位字母、数字、_ 或 -")
    private String applicationId;
    /** 当前实例标识，写入审计。 */
    @NotNull @Pattern(regexp = "[A-Za-z0-9_-]{1,64}", message = "必须为 1–64 位字母、数字、_ 或 -")
    private String instanceId = "local";
    /** initialize 返回给模型的服务说明；不配时按当前可见能力生成。 */
    @Size(max = 8000)
    private String instructions;
    @Valid
    private Transport transport = new Transport();

    public static class Transport {
        @NotNull @Pattern(regexp = "/[A-Za-z0-9/_-]+")
        private String path = "/mcp";
        /** 允许的浏览器 Origin（同源始终允许），例如 https://claude.ai。 */
        private Set<String> allowedOrigins = new LinkedHashSet<>();
        @NotNull
        private DataSize maxRequestBytes = DataSize.ofMegabytes(4);
        /** 为 true 时远程访问必须使用 HTTPS（本机回环地址不受限制）；默认 false，允许内网管理系统用 HTTP 接入。 */
        private boolean requireHttps = false;

        @AssertTrue(message = "max-request-bytes 范围 1B–64MB")
        public boolean isMaxRequestBytesValid() {
            return maxRequestBytes != null && maxRequestBytes.toBytes() >= 1 && maxRequestBytes.toBytes() <= 64L * 1024 * 1024;
        }

        public String getPath() { return path; }
        public void setPath(String path) { this.path = path; }
        public Set<String> getAllowedOrigins() { return allowedOrigins; }
        public void setAllowedOrigins(Set<String> allowedOrigins) { this.allowedOrigins = allowedOrigins; }
        public DataSize getMaxRequestBytes() { return maxRequestBytes; }
        public void setMaxRequestBytes(DataSize maxRequestBytes) { this.maxRequestBytes = maxRequestBytes; }
        public boolean isRequireHttps() { return requireHttps; }
        public void setRequireHttps(boolean requireHttps) { this.requireHttps = requireHttps; }
    }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getApplicationId() { return applicationId; }
    public void setApplicationId(String applicationId) { this.applicationId = applicationId; }
    public String getInstanceId() { return instanceId; }
    public void setInstanceId(String instanceId) { this.instanceId = instanceId; }
    public String getInstructions() { return instructions; }
    public void setInstructions(String instructions) { this.instructions = instructions; }
    public Transport getTransport() { return transport; }
    public void setTransport(Transport transport) { this.transport = transport; }
}
