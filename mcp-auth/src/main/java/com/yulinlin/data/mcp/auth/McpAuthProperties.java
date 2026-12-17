package com.yulinlin.data.mcp.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** {@code yulinlin.mcp.auth.*}：令牌策略与认证缓存。 */
@Validated
@ConfigurationProperties("yulinlin.mcp.auth")
public class McpAuthProperties {
    @Valid
    private Token token = new Token();
    @Valid
    private OAuth oauth = new OAuth();

    public static class Token {
        /** 非管理员签发 / 续期的最长有效天数，0 表示不限（也允许永久令牌）。 */
        @Min(0) @Max(36500)
        private int maxTtlDays = 0;
        /** 每个账号未撤销令牌的数量上限，0 表示不限。 */
        @Min(0) @Max(100_000)
        private int maxPerOwner = 50;
        /**
         * 令牌、账号快照、全局开关的缓存秒数；令牌缓存在后台按 updatedAt 增量刷新，本实例修改立即生效，
         * 其他实例最多延迟这么久（或收到失效广播立即生效）。0 表示不缓存、每次查库。
         */
        @Min(0) @Max(300)
        private int cacheSeconds = 10;
        /** 轮换时旧令牌宽限期上限（秒）。 */
        @Min(0) @Max(30 * 86400)
        private int maxRotateGraceSeconds = 7 * 86400;

        public int getMaxTtlDays() { return maxTtlDays; }
        public void setMaxTtlDays(int maxTtlDays) { this.maxTtlDays = maxTtlDays; }
        public int getMaxPerOwner() { return maxPerOwner; }
        public void setMaxPerOwner(int maxPerOwner) { this.maxPerOwner = maxPerOwner; }
        public int getCacheSeconds() { return cacheSeconds; }
        public void setCacheSeconds(int cacheSeconds) { this.cacheSeconds = cacheSeconds; }
        public int getMaxRotateGraceSeconds() { return maxRotateGraceSeconds; }
        public void setMaxRotateGraceSeconds(int maxRotateGraceSeconds) { this.maxRotateGraceSeconds = maxRotateGraceSeconds; }
    }

    /** OAuth 认证器（第四阶段）。 */
    public static class OAuth {
        private String issuer;
        private String audience;

        public String getIssuer() { return issuer; }
        public void setIssuer(String issuer) { this.issuer = issuer; }
        public String getAudience() { return audience; }
        public void setAudience(String audience) { this.audience = audience; }
    }

    public Token getToken() { return token; }
    public void setToken(Token token) { this.token = token; }
    public OAuth getOauth() { return oauth; }
    public void setOauth(OAuth oauth) { this.oauth = oauth; }
}
