package dev.showcase;

import dev.showcase.dto.ReleaseInput;
import dev.showcase.security.DeployInterceptor;
import dev.showcase.service.ApiException;
import dev.showcase.service.SiteService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.Part;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.HandlerMapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class OperationsTests extends ApiTest {
    private static final String INTERNAL = API + "/internal/releases";
    private static final String RELEASE = """
            {"version":"2.0.0","imageDigest":"sha256:deadbeef","status":"live","durationSec":23,"note":"deployed"}
            """;

    @Test
    void deployTokenRequiredAndDisabledByDefault() throws Exception {
        var disabled = new DeployInterceptor("");
        var request = new MockHttpServletRequest();
        request.addHeader("X-Deploy-Token", "");
        assertThatThrownBy(() -> disabled.preHandle(request, new MockHttpServletResponse(), this))
                .isInstanceOf(ApiException.class).hasMessage("Not found");
        api(body(post(INTERNAL), RELEASE), 403);
        api(body(post(INTERNAL), RELEASE).header("X-Deploy-Token", "wrong"), 403);
        var error = api(release(RELEASE.replace("deployed", "ghp_synthetic")), 400);
        assertThat(error.toString()).doesNotContain("ghp_synthetic");
        api(release(RELEASE.replace("live", "invalid")), 400);
        assertThat(ok(get(API + "/releases"))).hasSize(1);
    }

    @Test
    void newLiveRetiresPreviousReleaseButFailuresDoNot() throws Exception {
        ok(release(RELEASE));
        ok(release(RELEASE.replace("live", "failed")));
        var history = ok(get(API + "/releases?limit=100"));
        assertThat(history.at("/0/status").asText()).isEqualTo("failed");
        assertThat(history.at("/1/status").asText()).isEqualTo("live");
        assertThat(history.at("/2/status").asText()).isEqualTo("ok");
        assertThat(history.at("/1/durationSec").asInt()).isEqualTo(23);
        assertThat(ok(get(API + "/releases?limit=1"))).hasSize(1);
        for (int i = 0; i < 9; i++) ok(release(RELEASE.replace("live", "rolled_back")));
        assertThat(ok(get(API + "/overview")).get("releases")).hasSize(10);
        assertThat(ok(get(ADMIN + "/releases").cookie(login()))).hasSize(12);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void insertFailureRollsBackPreviousLive(@Autowired SiteService site) {
        var invalid = new ReleaseInput("2.0.0", "", "live", -1, "");
        assertThatThrownBy(() -> site.recordRelease(invalid)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(site.releases(10)).hasSize(1);
        assertThat(site.releases(1).getFirst().status()).isEqualTo("live");
    }

    @ParameterizedTest
    @CsvSource({"/api/v1/admin/uploads,http://localhost,401", "/api/v1/admin/uploads,https://other.test,403",
            "/api/v1/overview,http://localhost,401", "/api/v1/overview,https://other.test,403",
            "/api/v1/admin/login,http://localhost,401"})
    void rejectsMultipartBeforeDispatchOrParsing(String path, String origin, int expected) throws Exception {
        var request = new MockHttpServletRequest("POST", path) {
            @Override
            public Collection<Part> getParts() {
                throw new AssertionError("Multipart body was parsed before authentication");
            }
        };
        request.setContentType("MuLtIpArT/form-data; boundary=test");
        request.addHeader("Origin", origin);
        api(context -> request, expected);
        assertThat(request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE)).isNull();
    }

    @Test
    void multipartAlwaysRequiresBothOriginAndValidSession() throws Exception {
        var forged = new Cookie("admin_session", "forged");
        api(post(ADMIN + "/uploads").contentType("multipart/form-data").cookie(forged).header("Origin", ORIGIN), 401);
        api(post(ADMIN + "/uploads").contentType("multipart/form-data").cookie(login())
                .header("Origin", "https://other.test"), 403);
        api(get(API + "/posts").contentType("multipart/mixed").cookie(login()), 403);
    }

    @ParameterizedTest
    @CsvSource({"png,image/png,89504e470d0a1a0a", "jpg,image/jpeg,ffd8ffe0", "gif,image/gif,474946383961",
            "webp,image/webp,524946460000000057454250"})
    void uploadsUseUuidAndServeImmutableImages(String extension, String type, String magic) throws Exception {
        Cookie cookie = login();
        byte[] bytes = HexFormat.of().parseHex(magic);
        String url = ok(upload(cookie, "../../original." + extension, type, bytes)).get("url").asText();
        assertThat(url).matches("/uploads/[a-f0-9-]{36}[.]" + extension);
        try {
            mvc.perform(get(url)).andExpect(status().isOk()).andExpect(content().bytes(bytes))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(header().string("Cache-Control", containsString("immutable")));
            var logs = ok(get(ADMIN + "/audit-logs").cookie(cookie));
            assertThat(logs.at("/0/action").asText()).isEqualTo("upload.create");
            assertThat(logs.toString()).doesNotContain("original");
        } finally {
            Files.deleteIfExists(Path.of("target/test-uploads", url.substring("/uploads/".length())));
        }
    }

    @Test
    void rejectsDisguisedAndOversizedImagesBeforeStorage() throws Exception {
        Cookie cookie = login();
        byte[] png = HexFormat.of().parseHex("89504e470d0a1a0a");
        api(upload(cookie, "x.svg", "image/svg+xml", "<svg/>".getBytes()), 400);
        api(upload(cookie, "x.png", "image/png", "<script>".getBytes()), 400);
        api(upload(cookie, "x.png", "image/gif", png), 400);
        api(upload(cookie, "x.gif", "image/gif", png), 400);
        api(upload(cookie, "x.webp", "image/webp", "RIFF".getBytes()), 400);
        api(upload(cookie, "x.png", "image/png", new byte[5 * 1024 * 1024 + 1]), 413);
        assertThat(ok(get(ADMIN + "/audit-logs").cookie(cookie)).toString()).doesNotContain("upload.create");
    }

    private MockHttpServletRequestBuilder release(String input) {
        return post(INTERNAL).header("X-Deploy-Token", "test-deploy").contentType("application/json").content(input);
    }

    private MockHttpServletRequestBuilder upload(Cookie cookie, String name, String type, byte[] contents) {
        var file = new MockMultipartFile("file", name, type, contents);
        return multipart(ADMIN + "/uploads").file(file).cookie(cookie).header("Origin", ORIGIN);
    }
}
