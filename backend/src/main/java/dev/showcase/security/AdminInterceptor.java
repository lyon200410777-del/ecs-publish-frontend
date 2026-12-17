package dev.showcase.security;

import dev.showcase.entity.AdminSession;
import dev.showcase.service.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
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

    public AdminInterceptor(SessionStore sessions, RateLimiter limiter, @Value("${app.origin}") String origin,
                            @Value("${app.require-https-origin}") boolean requireHttpsOrigin) {
        if (requireHttpsOrigin && !isHttpsOrigin(origin)) {
            throw new IllegalStateException("APP_ORIGIN must be an HTTPS origin such as https://example.org");
        }
        this.sessions = sessions;
        this.limiter = limiter;
        this.origin = origin;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 未匹配的后台路径不能回退到静态资源或 SPA。
        if (!(handler instanceof HandlerMethod)) throw new ApiException(HttpStatus.NOT_FOUND, "Not found");
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if ("/api/v1/admin/login".equals(pattern)) {
            verifyOrigin(request);
            if (!limiter.tryAcquire(request.getRemoteAddr())) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many login attempts");
            }
            return true;
        }
        if (request.getAttribute("admin") instanceof AdminSession) return true;
        // 浏览器同源读取可能省略 Origin，写请求和 multipart 始终要求精确匹配。
        boolean read = "GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod());
        if (!read || request.getHeader("Origin") != null) verifyOrigin(request);
        requireSession(request);
        return true;
    }

    void requireSession(HttpServletRequest request) {
        var cookie = WebUtils.getCookie(request, COOKIE);
        if (cookie == null) throw unauthorized();
        var session = sessions.find(Digests.hex(cookie.getValue()));
        if (session == null) throw unauthorized();
        request.setAttribute("admin", session);
    }

    void verifyOrigin(HttpServletRequest request) {
        String supplied = request.getHeader("Origin");
        String expected = origin;
        if (expected.isBlank()) {
            expected = ServletUriComponentsBuilder.fromContextPath(request).replacePath(null).toUriString();
        }
        if (!expected.equalsIgnoreCase(supplied)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Invalid origin");
        }
    }

    private static boolean isHttpsOrigin(String origin) {
        try {
            URI uri = URI.create(origin);
            boolean httpsHost = "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null;
            if (!httpsHost || uri.getRawUserInfo() != null) return false;
            if (uri.getRawAuthority().endsWith(":") || uri.getPort() > 65535) return false;
            return uri.getRawPath().isEmpty() && uri.getRawQuery() == null && uri.getRawFragment() == null;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private ApiException unauthorized() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
}
