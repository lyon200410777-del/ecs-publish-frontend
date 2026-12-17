package dev.showcase;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.showcase.service.PostService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Transactional
abstract class ApiTest {
    static final String API = "/api/v1";
    static final String ADMIN = API + "/admin";
    static final String ORIGIN = "http://localhost";
    static final String LOGIN = """
            {"username":"admin","password":"test-password"}
            """;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired PostService posts;

    @DynamicPropertySource
    static void config(DynamicPropertyRegistry registry) {
        String hash = new BCryptPasswordEncoder().encode("test-password");
        registry.add("app.admin-password-hash", () -> hash);
        registry.add("app.view-flush-ms", () -> "3600000");
    }

    @AfterEach
    void flushTestViews() {
        // 内存计数不随测试事务回滚，先在本次事务内刷完，避免影响下个用例。
        posts.flushViews();
    }

    MockHttpServletResponse signedIn() throws Exception {
        return mvc.perform(body(post(ADMIN + "/login"), LOGIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("admin"))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andReturn().getResponse();
    }

    Cookie login() throws Exception {
        return signedIn().getCookie("admin_session");
    }

    MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, String body) {
        return request.header("Origin", ORIGIN).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    JsonNode ok(RequestBuilder request) throws Exception {
        return api(request, 200).get("data");
    }

    JsonNode api(RequestBuilder request, int expected) throws Exception {
        var result = mvc.perform(request).andExpect(status().is(expected))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)).andReturn();
        var envelope = json.readTree(result.getResponse().getContentAsByteArray());
        assertThat(envelope.size()).isEqualTo(4);
        assertThat(envelope.path("code").asInt(-1)).isEqualTo(expected == 200 ? 0 : expected);
        assertThat(envelope.path("message").asText()).isNotBlank();
        assertThat(envelope.has("data")).isTrue();
        assertThat(envelope.path("timestamp").asText()).isNotBlank();
        return envelope;
    }
}
