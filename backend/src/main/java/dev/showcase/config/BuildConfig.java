package dev.showcase.config;

import dev.showcase.vo.SiteViews.BuildInfo;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

@Configuration
public class BuildConfig {
    @Bean
    BuildInfo buildInfo(@Value("${app.version}") String version, @Value("${app.repository}") String repository,
                        @Value("${app.commit}") String commit, @Value("${app.build-time}") String buildTime,
                        ObjectProvider<BuildProperties> metadata) throws IOException {
        if (version.isBlank()) {
            version = new ClassPathResource("VERSION").getContentAsString(StandardCharsets.UTF_8).strip();
        }
        // 仅公开镜像名和提交哈希，避免把私库链接或提交消息带到前台。
        if (!repository.matches("[a-zA-Z0-9._-]+(:[0-9]+)?(/[a-zA-Z0-9._-]+)+")) repository = "";
        if (!commit.matches("[a-fA-F0-9]{7,64}")) commit = "unknown";
        BuildProperties build = metadata.getIfAvailable();
        if (buildTime.isBlank() && build != null && build.getTime() != null) {
            buildTime = build.getTime().toString();
        }
        return new BuildInfo(version, repository, commit, buildTime, "Java " + Runtime.version());
    }
}
