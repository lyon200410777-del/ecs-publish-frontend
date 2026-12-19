package dev.showcase.security;

import dev.showcase.service.AccessLogStore;
import dev.showcase.vo.MonitorViews.AccessEntry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 记录每个请求的状态、耗时与脱敏后的来源信息；外层过滤器顺序保证早退的 401/403 也能被统计。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class AccessLogFilter extends OncePerRequestFilter {
    private static final Set<String> QUIET_SUCCESS_PATHS = Set.of(
            "/healthz", "/api/v1/readyz", "/api/v1/admin/monitor", "/api/v1/admin/access-logs");
    private static final int MAX_METHOD_LENGTH = 16;
    private static final int MAX_IP_LENGTH = 64;
    private static final int MAX_PATH_LENGTH = 256;
    private static final int MAX_USER_AGENT_LENGTH = 256;

    private final AccessLogStore store;

    public AccessLogFilter(AccessLogStore store) {
        this.store = store;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        long started = System.nanoTime();
        boolean unhandled = false;
        try {
            chain.doFilter(request, response);
        } catch (IOException | ServletException | RuntimeException | Error error) {
            // 响应未提交就抛出异常时按 500 记录，随后原样抛给容器处理。
            unhandled = !response.isCommitted();
            throw error;
        } finally {
            recordSafely(request, response, started, unhandled);
        }
    }

    private void recordSafely(HttpServletRequest request, HttpServletResponse response,
                              long started, boolean unhandled) {
        try {
            long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            int status = unhandled ? 500 : response.getStatus();
            String path = normalizePath(request.getRequestURI());
            if (status < 400 && QUIET_SUCCESS_PATHS.contains(path)) return;

            // 仅记录方法、路径、状态、耗时、来源地址与 UA；查询串、Cookie、鉴权头和请求体永不落日志。
            String method = truncate(stripControl(request.getMethod()), MAX_METHOD_LENGTH);
            String ip = truncate(stripControl(request.getRemoteAddr()), MAX_IP_LENGTH);
            String userAgent = truncate(stripControl(request.getHeader("User-Agent")), MAX_USER_AGENT_LENGTH);
            store.record(new AccessEntry(Instant.now(), method, path, status, durationMs, ip, userAgent));
        } catch (RuntimeException ignored) {
            // 日志采集属于旁路能力，任何异常都不能影响正常响应。
        }
    }

    private static String normalizePath(String rawPath) {
        if (rawPath == null) return "";
        String cleaned = stripControl(rawPath);
        String[] segments = cleaned.split("/", -1);
        StringBuilder normalized = new StringBuilder(cleaned.length());
        for (int i = 0; i < segments.length; i++) {
            if (i > 0) normalized.append('/');
            String segment = segments[i];
            // 去掉矩阵参数，避免 ;jsessionid=... 之类客户端可控片段进入统计口径。
            int matrix = segment.indexOf(';');
            if (matrix >= 0) segment = segment.substring(0, matrix);
            normalized.append(segment);
        }
        return truncate(normalized.toString(), MAX_PATH_LENGTH);
    }

    private static String stripControl(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch < 0x20 || ch == 0x7f) continue;
            out.append(ch);
        }
        return out.toString();
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) return "";
        if (value.length() <= maxLength) return value;
        return value.substring(0, maxLength);
    }
}
