package dev.showcase.security;

import dev.showcase.service.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class DeployInterceptor implements HandlerInterceptor {
    private final byte[] expected;

    public DeployInterceptor(@Value("${app.deploy-token}") String token) {
        expected = token.isBlank() ? null : Digests.sha256(token);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (expected == null) throw new ApiException(HttpStatus.NOT_FOUND, "Not found");
        String token = request.getHeader("X-Deploy-Token");
        // 对固定长度摘要做常量时间比较，避免逐字符比较泄露令牌前缀。
        if (token == null || !MessageDigest.isEqual(expected, Digests.sha256(token))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Invalid deploy token");
        }
        return true;
    }
}
