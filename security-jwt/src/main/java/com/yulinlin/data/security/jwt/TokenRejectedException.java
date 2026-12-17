package com.yulinlin.data.security.jwt;

import com.yulinlin.data.security.auth.LoginException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.Objects;

/**
 * Token 签名有效，但绑定校验或 refresh 轮换未通过。继承 LoginException：
 * 受保护接口返回 401，公开接口按匿名处理；业务可按 {@link #reason()} 给出不同提示。
 * 消息和日志不包含 Token、CSRF 值或环境的具体值。业务刷新接口直接抛出且没有异常处理器接管时，MVC 返回 401。
 */
@ResponseStatus(HttpStatus.UNAUTHORIZED)
public class TokenRejectedException extends LoginException {
    public enum Reason {
        /** 国家、语言或时区与签发时不同。 */
        ENVIRONMENT_CHANGED("登录环境已变化，请重新登录"),
        /** Cookie 方式的写请求缺少或带错了 CSRF Token。 */
        CSRF_INVALID("CSRF 校验失败，请刷新页面后重试"),
        /** Token 的传递方式与该端配置不符，例如 Cookie 端的 Token 放进了请求头。 */
        TOKEN_SOURCE_MISMATCH("登录凭证的传递方式不正确，请重新登录"),
        /** 所属登录已注销、被撤销，或 Token 签发于开启 refresh 之前。 */
        SESSION_REVOKED("登录已失效，请重新登录"),
        /** refresh token 不存在、格式错误或与当前端不符。 */
        REFRESH_INVALID("登录已失效，请重新登录"),
        /** refresh token 超过最长有效期或闲置时间。 */
        REFRESH_EXPIRED("登录已过期，请重新登录"),
        /** 已使用过的 refresh token 被再次使用，该设备的全部 Token 已作废。 */
        REFRESH_REUSED("登录凭证疑似泄露，已退出该设备的登录，请重新登录");

        private final String message;
        Reason(String message) { this.message = message; }
        public String message() { return message; }
    }

    private final Reason reason;
    private final String detail;

    public TokenRejectedException(Reason reason) { this(reason, null); }

    /** detail 只用于定位（如变化的是哪一项），不得包含 Token 或具体环境值。 */
    public TokenRejectedException(Reason reason, String detail) {
        super(Objects.requireNonNull(reason, "reason").message());
        this.reason = reason;
        this.detail = detail;
    }

    public Reason reason() { return reason; }

    /** 例如环境变化时为 country / language / timeZone；其他情况可能为 null。 */
    public String detail() { return detail; }
}
