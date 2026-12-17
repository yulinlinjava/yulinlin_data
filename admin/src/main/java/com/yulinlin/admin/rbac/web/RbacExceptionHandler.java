package com.yulinlin.admin.rbac.web;

import com.yulinlin.data.security.auth.LoginException;
import com.yulinlin.data.security.auth.LoginLockedException;
import com.yulinlin.data.starter.domain.R;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 只处理业务登录拒绝，基础设施异常继续交给 StarterExceptionHandler。 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackageClasses = AuthController.class)
public class RbacExceptionHandler {
    /** 登录失败次数过多被暂时锁定：429 + Retry-After，前端可据此提示倒计时。 */
    @ExceptionHandler(LoginLockedException.class)
    public ResponseEntity<R<Void>> loginLocked(LoginLockedException error) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(error.getRetryAfterSeconds()))
                .body(R.fail(429, error.getMessage()));
    }

    @ExceptionHandler(LoginException.class)
    public ResponseEntity<R<Void>> loginRejected(LoginException error) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(R.fail(401, error.getMessage()));
    }
}
