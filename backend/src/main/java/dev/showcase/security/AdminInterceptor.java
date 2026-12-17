package dev.showcase.security;

import dev.showcase.service.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.util.WebUtils;

@Component
public class AdminInterceptor implements HandlerInterceptor {
    public static final String COOKIE = "admin_session";
    private final SessionStore sessions;
    private final RateLimiter limiter;
    private final String origin;

    public AdminInterceptor(SessionStore sessions, RateLimiter limiter, @Value("${app.origin}") String origin) {
        this.sessions = sessions;
        this.limiter = limiter;
        this.origin = origin;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod)) return true;
        verifyOrigin(request);
        String pattern = (String) request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if ("/api/v1/admin/login".equals(pattern)) {
            if (!limiter.tryAcquire(request.getRemoteAddr())) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many login attempts");
            }
            return true;
        }
        var cookie = WebUtils.getCookie(request, COOKIE);
        if (cookie == null) throw unauthorized();
        var session = sessions.find(Digests.hex(cookie.getValue()));
        if (session == null) throw unauthorized();
        request.setAttribute("admin", session);
        return true;
    }

    private void verifyOrigin(HttpServletRequest request) {
        String supplied = request.getHeader("Origin");
        // 浏览器同源 GET 常省略 Origin，所有写请求（含登录）必须携带且精确匹配。
        boolean read = "GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod());
        if (read && supplied == null) return;
        String expected = origin;
        if (expected.isBlank()) {
            expected = ServletUriComponentsBuilder.fromContextPath(request).replacePath(null).toUriString();
        }
        if (!expected.equalsIgnoreCase(supplied)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Invalid origin");
        }
    }

    private ApiException unauthorized() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
}
