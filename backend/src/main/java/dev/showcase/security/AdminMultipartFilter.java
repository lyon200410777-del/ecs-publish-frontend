package dev.showcase.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 3)
public class AdminMultipartFilter extends OncePerRequestFilter {
    private final AdminInterceptor admin;
    private final HandlerExceptionResolver errors;

    public AdminMultipartFilter(AdminInterceptor admin,
                                @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) {
        this.admin = admin;
        this.errors = errors;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String type = request.getContentType();
        return type == null || !type.toLowerCase(Locale.ROOT).startsWith("multipart/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        // MVC 在匹配路由前就可能解析 multipart，所有路径都要先凭请求头和 Cookie 鉴权。
        try {
            admin.verifyOrigin(request);
            admin.requireSession(request);
        } catch (RuntimeException error) {
            if (errors.resolveException(request, response, null, error) == null) throw error;
            return;
        }
        chain.doFilter(request, response);
    }
}
