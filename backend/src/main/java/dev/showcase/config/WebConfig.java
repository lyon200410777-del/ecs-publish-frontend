package dev.showcase.config;

import dev.showcase.security.AdminInterceptor;
import dev.showcase.security.DeployInterceptor;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    private final AdminInterceptor admin;
    private final DeployInterceptor deploy;
    private final Path uploads;

    public WebConfig(AdminInterceptor admin, DeployInterceptor deploy, @Value("${app.upload-dir}") Path uploads) {
        this.admin = admin;
        this.deploy = deploy;
        this.uploads = uploads;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(admin).addPathPatterns("/api/v1/admin/**");
        registry.addInterceptor(deploy).addPathPatterns("/api/v1/internal/releases");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = uploads.toAbsolutePath().normalize().toUri().toString();
        if (!location.endsWith("/")) location += "/";
        registry.addResourceHandler("/uploads/**").addResourceLocations(location)
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        registry.addResourceHandler("/**").addResourceLocations("classpath:/static/")
                .resourceChain(false).addResolver(new SpaResolver());
    }

    private static class SpaResolver extends PathResourceResolver {
        @Override
        protected Resource getResource(String path, Resource location) throws IOException {
            if (path.equals("api") || path.startsWith("api/")) return null;
            Resource file = super.getResource(path, location);
            if (file != null) return file;
            // 仅页面路由回退，资源丢失和接口拼写错误要保留真实 404。
            if (path.contains(".") || path.startsWith("assets/") || path.startsWith("uploads/")) return null;
            return super.getResource("index.html", location);
        }
    }
}
