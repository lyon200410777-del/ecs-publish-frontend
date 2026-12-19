package dev.showcase;

import com.fasterxml.jackson.databind.JsonNode;
import dev.showcase.config.TlsProbeProperties;
import dev.showcase.security.AccessLogFilter;
import dev.showcase.service.AccessLogStore;
import dev.showcase.service.ApiException;
import dev.showcase.service.MonitorService;
import dev.showcase.service.TlsProbeService;
import dev.showcase.vo.MonitorViews.AccessEntry;
import dev.showcase.vo.MonitorViews.TlsInfo;
import dev.showcase.vo.SiteViews.BuildInfo;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MonitorTests extends ApiTest {
    @Autowired DataSource dataSource;
    @Autowired BuildInfo buildInfo;

    @Test
    void adminMonitorAndAccessLogsRequireSession() throws Exception {
        api(get(ADMIN + "/monitor"), 401);
        api(get(ADMIN + "/access-logs"), 401);
        var cookie = login();
        var snapshot = ok(get(ADMIN + "/monitor").cookie(cookie));
        assertThat(snapshot.at("/tls/status").asText()).isEqualTo("disabled");
        assertThat(snapshot.at("/database/ok").asBoolean()).isTrue();
        var entries = ok(get(ADMIN + "/access-logs").cookie(cookie));
        assertThat(entries.isArray()).isTrue();
    }

    @Test
    void accessLogEndpointValidatesQueryParameters() throws Exception {
        var cookie = login();
        api(get(ADMIN + "/access-logs").param("kind", "bogus").cookie(cookie), 400);
        api(get(ADMIN + "/access-logs").param("q", "a".repeat(65)).cookie(cookie), 400);
        api(get(ADMIN + "/access-logs").param("limit", "0").cookie(cookie), 400);
        api(get(ADMIN + "/access-logs").param("limit", "201").cookie(cookie), 400);
        api(get(ADMIN + "/access-logs").param("limit", "abc").cookie(cookie), 400);
        var entries = ok(get(ADMIN + "/access-logs").param("kind", "all")
                .param("q", "ADMIN").param("limit", "5").cookie(cookie));
        assertThat(entries.size()).isLessThanOrEqualTo(5);
    }

    @Test
    void monitorSnapshotExposesAllDimensions() throws Exception {
        var cookie = login();
        var snapshot = ok(get(ADMIN + "/monitor").param("refresh", "false").cookie(cookie));
        assertThat(snapshot.at("/tls/status").asText()).isEqualTo("disabled");
        assertThat(snapshot.at("/database/ok").asBoolean()).isTrue();
        assertThat(snapshot.at("/database/latencyMs").asDouble()).isGreaterThanOrEqualTo(0.0);
        assertThat(snapshot.at("/database/product").asText()).isNotBlank();
        assertThat(snapshot.at("/database/version").asText()).isNotBlank();
        assertThat(snapshot.at("/database/maxConnections").asInt()).isPositive();
        assertThat(snapshot.at("/database/activeConnections").isInt()).isTrue();
        assertThat(snapshot.at("/database/idleConnections").isInt()).isTrue();
        assertThat(snapshot.at("/database/totalConnections").isInt()).isTrue();
        assertThat(snapshot.at("/database/waitingThreads").isInt()).isTrue();
        assertThat(snapshot.at("/jvm/heapUsedMb").asDouble()).isGreaterThanOrEqualTo(0.0);
        assertThat(snapshot.at("/jvm/heapMaxMb").asLong()).isPositive();
        assertThat(snapshot.at("/jvm/nonHeapUsedMb").asDouble()).isGreaterThanOrEqualTo(0.0);
        assertThat(snapshot.at("/jvm/liveThreads").asInt()).isPositive();
        assertThat(snapshot.at("/jvm/gcCount").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(snapshot.at("/jvm/gcTimeMs").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(snapshot.at("/jvm/uptimeSec").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(snapshot.at("/jvm/processors").asInt()).isPositive();
        assertThat(snapshot.at("/storage/status").asText()).isIn("ok", "missing", "unreadable");
        assertThat(snapshot.at("/storage/files").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(snapshot.at("/storage/uploadBytes").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(snapshot.at("/traffic/approximate").asBoolean()).isTrue();
        assertThat(snapshot.at("/traffic/total").asLong()).isPositive();
        assertThat(snapshot.at("/traffic/startedAt").asText()).isNotBlank();
        assertThat(snapshot.at("/traffic/topPaths").isArray()).isTrue();
        assertThat(snapshot.at("/traffic/topIps").isArray()).isTrue();
        assertThat(snapshot.at("/build/version").asText()).isNotBlank();
    }

    @Test
    void accessLogsRetainMonitor401AndOmitQueryStrings() throws Exception {
        api(get(ADMIN + "/monitor"), 401);
        var cookie = login();
        var anomalies = ok(get(ADMIN + "/access-logs").param("kind", "anomaly")
                .param("q", "/api/v1/admin/monitor").param("limit", "20").cookie(cookie));
        boolean found = false;
        for (JsonNode entry : anomalies) {
            boolean samePath = "/api/v1/admin/monitor".equals(entry.path("path").asText());
            boolean status401 = entry.path("status").asInt() == 401;
            if (samePath && status401) {
                found = true;
                break;
            }
        }
        assertThat(found).isTrue();

        mvc.perform(get(API + "/posts").param("secretQuery", "sensitive-value-xyz"));
        var leaked = ok(get(ADMIN + "/access-logs").param("q", "sensitive-value-xyz").cookie(cookie));
        assertThat(leaked).isEmpty();
    }

    @Test
    void accessLogStoreKeepsBoundedRingsAndExactCounters() {
        var store = new AccessLogStore();
        for (int i = 0; i < 500; i++) {
            store.record(entry("GET", "/recent/" + i + "/end", 200, "10.0.0.1", "ua"));
        }
        assertThat(store.query("all", "/recent/0/end", 200)).hasSize(1);
        assertThat(store.query("all", "/recent/499/end", 200)).hasSize(1);
        var recent = store.query("all", "", 200);
        assertThat(recent).hasSize(200);
        assertThat(recent.get(0).path()).isEqualTo("/recent/499/end");

        store.record(entry("GET", "/recent/500/end", 200, "10.0.0.1", "ua"));
        assertThat(store.query("all", "/recent/0/end", 200)).isEmpty();
        assertThat(store.query("all", "/recent/1/end", 200)).hasSize(1);
        assertThat(store.query("all", "", 200).get(0).path()).isEqualTo("/recent/500/end");

        var anomalyStore = new AccessLogStore();
        for (int i = 0; i < 200; i++) {
            anomalyStore.record(entry("GET", "/anomaly/" + i + "/end", 503, "10.0.0.2", "ua"));
        }
        assertThat(anomalyStore.query("anomaly", "/anomaly/0/end", 200)).hasSize(1);
        anomalyStore.record(entry("GET", "/anomaly/200/end", 503, "10.0.0.2", "ua"));
        assertThat(anomalyStore.query("anomaly", "/anomaly/0/end", 200)).isEmpty();
        assertThat(anomalyStore.query("anomaly", "", 200)).hasSize(200);
        assertThat(anomalyStore.query("anomaly", "/anomaly/200/end", 200)).hasSize(1);

        var counterStore = new AccessLogStore();
        counterStore.record(entry("GET", "/s200", 200, "10.0.0.3", "ua"));
        counterStore.record(entry("GET", "/s204", 204, "10.0.0.3", "ua"));
        counterStore.record(entry("GET", "/s302", 302, "10.0.0.3", "ua"));
        counterStore.record(entry("GET", "/s404", 404, "10.0.0.3", "ua"));
        counterStore.record(entry("GET", "/s500", 500, "10.0.0.3", "ua"));
        counterStore.record(entry("GET", "/s503", 503, "10.0.0.3", "ua"));
        var summary = counterStore.summary();
        assertThat(summary.startedAt()).isNotNull();
        assertThat(summary.total()).isEqualTo(6);
        assertThat(summary.s2xx()).isEqualTo(2);
        assertThat(summary.s3xx()).isEqualTo(1);
        assertThat(summary.s4xx()).isEqualTo(1);
        assertThat(summary.s5xx()).isEqualTo(2);
        assertThat(summary.topPaths()).hasSize(6);
        assertThat(summary.topIps()).hasSize(1);
        assertThat(summary.approximate()).isTrue();
    }

    @Test
    void accessLogStoreQueryFiltersCaseInsensitivelyAndValidates() {
        var store = new AccessLogStore();
        store.record(new AccessEntry(Instant.now(), "POST", "/api/v1/admin/posts", 201, 12,
                "203.0.113.9", "Mozilla/5.0 Custom"));
        store.record(new AccessEntry(Instant.now(), "GET", "/api/v1/articles", 200, 5,
                "198.51.100.7", "curl/8"));

        assertThat(store.query("all", "ADMIN/POSTS", 10)).hasSize(1);
        assertThat(store.query("all", "203.0.113", 10)).hasSize(1);
        assertThat(store.query("all", "post", 10)).hasSize(1);
        assertThat(store.query("all", "get", 10)).hasSize(1);
        assertThat(store.query("all", "CUSTOM", 10)).hasSize(1);
        assertThat(store.query("all", "", 1)).hasSize(1);
        assertThat(store.query("all", "", 1).get(0).method()).isEqualTo("GET");
        assertThat(store.query("all", null, 10)).hasSize(2);
        assertThat(store.query("anomaly", "", 10)).isEmpty();

        assertThatThrownBy(() -> store.query("bad", "", 10)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> store.query("all", "x".repeat(65), 10)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> store.query("all", "", 0)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> store.query("all", "", 201)).isInstanceOf(ApiException.class);
    }

    @Test
    void accessLogStoreTopKIsBoundedAndDoesNotFreezeOnFirstKeys() throws Exception {
        var store = new AccessLogStore();
        for (int i = 0; i < 1000; i++) {
            store.record(entry("GET", "/hot/" + i, 200, "192.0.2." + (i % 500), "ua"));
        }
        var summary = store.summary();
        assertThat(summary.topPaths()).hasSize(8);
        assertThat(summary.topIps()).hasSize(8);
        assertThat(trackerSize(store, "topPaths")).isEqualTo(256);
        assertThat(trackerSize(store, "topIps")).isEqualTo(256);

        for (int i = 0; i < 600; i++) {
            store.record(entry("GET", "/later/" + i, 200, "198.51.100." + i, "ua"));
        }
        assertThat(store.query("all", "/later/599", 10)).hasSize(1);
        assertThat(trackerSize(store, "topPaths")).isEqualTo(256);
    }

    @Test
    void accessLogStoreHandlesConcurrentWriters() throws Exception {
        var store = new AccessLogStore();
        int threads = 8;
        int perThread = 500;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (int t = 0; t < threads; t++) {
                int id = t;
                futures.add(pool.submit(() -> {
                    start.await();
                    for (int i = 0; i < perThread; i++) {
                        store.record(entry("GET", "/concurrent/" + (i % 50), 200,
                                "10.0." + id + ".1", "ua"));
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) future.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        var summary = store.summary();
        assertThat(summary.total()).isEqualTo(threads * perThread);
        assertThat(summary.s2xx()).isEqualTo(threads * perThread);
        assertThat(summary.topPaths()).hasSize(8);
        assertThat(store.query("all", "", 200)).hasSize(200);
    }

    @Test
    void accessLogFilterCapturesNormalAndAnomalyRequests() throws Exception {
        var store = new AccessLogStore();
        var filter = new AccessLogFilter(store);
        runFilter(filter, "GET", "/api/v1/overview", 200, "203.0.113.5", "Agent/1.0");
        var all = store.query("all", "", 10);
        assertThat(all).hasSize(1);
        var entry = all.get(0);
        assertThat(entry.method()).isEqualTo("GET");
        assertThat(entry.path()).isEqualTo("/api/v1/overview");
        assertThat(entry.status()).isEqualTo(200);
        assertThat(entry.ip()).isEqualTo("203.0.113.5");
        assertThat(entry.userAgent()).isEqualTo("Agent/1.0");
        assertThat(entry.durationMs()).isGreaterThanOrEqualTo(0);

        runFilter(filter, "GET", "/api/v1/missing", 404, "203.0.113.5", "Agent/1.0");
        var anomalies = store.query("anomaly", "", 10);
        assertThat(anomalies).hasSize(1);
        assertThat(anomalies.get(0).status()).isEqualTo(404);
        var summary = store.summary();
        assertThat(summary.total()).isEqualTo(2);
        assertThat(summary.s2xx()).isEqualTo(1);
        assertThat(summary.s4xx()).isEqualTo(1);
    }

    @Test
    void accessLogFilterSkipsQuietSuccessesButKeepsTheirFailures() throws Exception {
        var store = new AccessLogStore();
        var filter = new AccessLogFilter(store);
        for (String path : List.of("/healthz", "/api/v1/readyz", "/api/v1/admin/monitor",
                "/api/v1/admin/access-logs")) {
            runFilter(filter, "GET", path, 200, "203.0.113.5", "probe");
            runFilter(filter, "GET", path, 204, "203.0.113.5", "probe");
        }
        assertThat(store.summary().total()).isZero();

        runFilter(filter, "GET", "/api/v1/admin/monitor", 401, "203.0.113.5", "probe");
        runFilter(filter, "GET", "/healthz", 404, "203.0.113.5", "probe");
        runFilter(filter, "GET", "/api/v1/readyz", 503, "203.0.113.5", "probe");
        var entries = store.query("anomaly", "", 10);
        assertThat(entries).hasSize(3);
        assertThat(entries.get(0).path()).isEqualTo("/api/v1/readyz");
        assertThat(entries.get(1).status()).isEqualTo(404);
        assertThat(entries.get(2).status()).isEqualTo(401);
    }

    @Test
    void accessLogFilterNormalizesAndCapsRecordedFields() throws Exception {
        var store = new AccessLogStore();
        var filter = new AccessLogFilter(store);
        runFilter(filter, "GET", "/api/v1/posts;jsessionid=abc/items;x=1", 200,
                "2001:db8::1", "UA\r\nInjected");
        var entry = store.query("all", "", 10).get(0);
        assertThat(entry.path()).isEqualTo("/api/v1/posts/items");
        assertThat(entry.userAgent()).isEqualTo("UAInjected");
        assertThat(entry.method()).isEqualTo("GET");

        runFilter(filter, "GET", "/api/ctrl\u0001\u007fpath", 404, "203.0.113.9", "ok");
        var controlled = store.query("anomaly", "", 10).get(0);
        assertThat(controlled.path()).isEqualTo("/api/ctrlpath");
        assertThat(controlled.status()).isEqualTo(404);

        runFilter(filter, "LONGMETHODNAME123456789", "/" + "a".repeat(400), 200,
                "ip-" + "x".repeat(100), "ua-" + "y".repeat(400));
        var capped = store.query("all", "", 1).get(0);
        assertThat(capped.method()).hasSize(16);
        assertThat(capped.path()).hasSize(256);
        assertThat(capped.ip()).hasSize(64);
        assertThat(capped.userAgent()).hasSize(256);
        assertThat(capped.path()).doesNotContain("\r", "\n", "\u0000");
    }

    @Test
    void accessLogFilterRecordsUnhandledExceptionAs500AndRethrows() {
        var store = new AccessLogStore();
        var filter = new AccessLogFilter(store);
        var request = new MockHttpServletRequest("GET", "/api/v1/explode");
        var response = new MockHttpServletResponse();
        assertThatThrownBy(() -> filter.doFilter(request, response,
                (req, res) -> { throw new ServletException("boom"); }))
                .isInstanceOf(ServletException.class);
        var entries = store.query("anomaly", "/api/v1/explode", 10);
        assertThat(entries).hasSize(1);
        assertThat(entries.get(0).status()).isEqualTo(500);
    }

    @Test
    void accessLogFilterSwallowsStoreFailures() throws Exception {
        var failing = new AccessLogStore() {
            @Override
            public synchronized void record(AccessEntry entry) {
                throw new IllegalStateException("store down");
            }
        };
        var filter = new AccessLogFilter(failing);
        var request = new MockHttpServletRequest("GET", "/api/v1/overview");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> ((HttpServletResponse) res).setStatus(200));
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void accessLogFilterCapturesEarlyMultipartRejections() throws Exception {
        mvc.perform(post(ADMIN + "/uploads").contentType("multipart/form-data").header("Origin", ORIGIN))
                .andExpect(status().isUnauthorized());
        var cookie = login();
        mvc.perform(post(ADMIN + "/uploads").contentType("multipart/form-data").cookie(cookie)
                .header("Origin", "https://other.test")).andExpect(status().isForbidden());
        var anomalies = ok(get(ADMIN + "/access-logs").param("kind", "anomaly")
                .param("q", ADMIN + "/uploads").param("limit", "20").cookie(cookie));
        boolean saw401 = false;
        boolean saw403 = false;
        for (JsonNode entry : anomalies) {
            int code = entry.path("status").asInt();
            if (code == 401) saw401 = true;
            if (code == 403) saw403 = true;
        }
        assertThat(saw401).isTrue();
        assertThat(saw403).isTrue();
    }

    @Test
    void tlsProbeReturnsDisabledWhenTurnedOffOrSniMissing() {
        var disabledProps = probeProperties("example.org", "127.0.0.1", 443);
        disabledProps.setEnabled(false);
        var disabled = new TlsProbeService(disabledProps, "https://example.org");
        try {
            assertThat(disabled.probe(false).status()).isEqualTo("disabled");
            assertThat(disabled.probe(true).status()).isEqualTo("disabled");
        } finally {
            disabled.shutdown();
        }

        var blank = new TlsProbeService(probeProperties("", "127.0.0.1", 443), "");
        try {
            assertThat(blank.probe(false).status()).isEqualTo("disabled");
        } finally {
            blank.shutdown();
        }

        var httpOrigin = new TlsProbeService(probeProperties("", "127.0.0.1", 443), "http://example.org");
        try {
            assertThat(httpOrigin.probe(false).status()).isEqualTo("disabled");
        } finally {
            httpOrigin.shutdown();
        }
    }

    @Test
    void tlsProbeRejectsIpLiteralsAsSni() {
        for (String host : List.of("127.0.0.1", "192.168.1.10", "::1", "[::1]")) {
            var service = new TlsProbeService(probeProperties(host, "127.0.0.1", 443), "");
            try {
                var info = service.probe(false);
                assertThat(info.status()).isEqualTo("error");
                assertThat(info.errorCode()).isEqualTo("INVALID_SNI");
                assertThat(info.stale()).isFalse();
                assertThat(info.dnsNames()).isEmpty();
            } finally {
                service.shutdown();
            }
        }
        var originService = new TlsProbeService(probeProperties("", "127.0.0.1", 443),
                "https://127.0.0.1:8443");
        try {
            var info = originService.probe(false);
            assertThat(info.status()).isEqualTo("error");
            assertThat(info.errorCode()).isEqualTo("INVALID_SNI");
        } finally {
            originService.shutdown();
        }
    }

    @Test
    void tlsProbeReportsConnectFailureAndDerivesSniFromOrigin() throws Exception {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        var props = probeProperties("example.org", "127.0.0.1", closedPort);
        props.setTimeoutMs(5000);
        props.setRefreshCooldownSec(0);
        var service = new TlsProbeService(props, "");
        try {
            var info = service.probe(false);
            assertThat(info.status()).isEqualTo("error");
            assertThat(info.errorCode()).isEqualTo("CONNECT_FAILED");
            assertThat(info.stale()).isFalse();
            assertThat(info.subject()).isNull();
            assertThat(info.issuer()).isNull();
            assertThat(info.dnsNames()).isEmpty();
            assertThat(info.handshakeMs()).isNull();
        } finally {
            service.shutdown();
        }

        var originProps = probeProperties("", "127.0.0.1", closedPort);
        originProps.setTimeoutMs(5000);
        originProps.setRefreshCooldownSec(0);
        var originService = new TlsProbeService(originProps, "https://example.org:8443");
        try {
            var info = originService.probe(false);
            assertThat(info.status()).isEqualTo("error");
            assertThat(info.errorCode()).isEqualTo("CONNECT_FAILED");
        } finally {
            originService.shutdown();
        }
    }

    @Test
    void tlsProbeTimesOutWhenPeerStalls() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            ExecutorService holder = Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "tls-stall-holder");
                thread.setDaemon(true);
                return thread;
            });
            Future<?> task = holder.submit(() -> {
                try (Socket socket = server.accept()) {
                    Thread.sleep(3000);
                } catch (Exception ignored) {
                    return null;
                }
                return null;
            });
            var props = probeProperties("example.org", "127.0.0.1", server.getLocalPort());
            props.setTimeoutMs(300);
            props.setRefreshCooldownSec(0);
            var service = new TlsProbeService(props, "");
            try {
                long started = System.nanoTime();
                var info = service.probe(false);
                long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
                assertThat(info.status()).isEqualTo("error");
                assertThat(info.errorCode()).isEqualTo("TIMEOUT");
                assertThat(elapsedMs).isLessThan(3000);
            } finally {
                service.shutdown();
                task.cancel(true);
                holder.shutdownNow();
            }
        }
    }

    @Test
    void tlsProbeCachesFailuresAndHonorsRefreshCooldown() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            AtomicInteger accepted = new AtomicInteger();
            AtomicBoolean running = new AtomicBoolean(true);
            Thread acceptor = new Thread(() -> {
                while (running.get()) {
                    Socket socket;
                    try {
                        socket = server.accept();
                    } catch (IOException stopped) {
                        break;
                    }
                    accepted.incrementAndGet();
                    try {
                        socket.close();
                    } catch (IOException ignored) {
                        // 测试用对端直接断开即可。
                    }
                }
            }, "tls-test-acceptor");
            acceptor.setDaemon(true);
            acceptor.start();

            var props = probeProperties("example.org", "127.0.0.1", server.getLocalPort());
            props.setTimeoutMs(1000);
            props.setSuccessCacheSec(60);
            props.setErrorCacheSec(60);
            props.setRefreshCooldownSec(60);
            var service = new TlsProbeService(props, "");
            try {
                var first = service.probe(false);
                assertThat(first.status()).isEqualTo("error");
                assertThat(first.errorCode()).isIn("HANDSHAKE_FAILED", "CONNECT_FAILED",
                        "UNTRUSTED_CERT", "HOSTNAME_MISMATCH", "TIMEOUT");
                awaitAccepted(accepted, 1);

                service.probe(false);
                assertThat(accepted.get()).isEqualTo(1);
                service.probe(true);
                assertThat(accepted.get()).isEqualTo(1);

                props.setRefreshCooldownSec(0);
                service.probe(true);
                awaitAccepted(accepted, 2);
            } finally {
                service.shutdown();
                running.set(false);
                server.close();
                acceptor.join(1000);
            }
        }
    }

    @Test
    void monitorServiceScansUploadsNonRecursivelyAndCachesForThirtySeconds(@TempDir Path tempDir)
            throws Exception {
        Files.write(tempDir.resolve("a.txt"), new byte[]{1, 2, 3, 4, 5});
        Files.write(tempDir.resolve("b.bin"), new byte[]{1, 2, 3, 4, 5, 6, 7});
        Path nested = Files.createDirectory(tempDir.resolve("nested"));
        Files.write(nested.resolve("c.txt"), new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9});
        var tls = new TlsProbeService(probeProperties("", "127.0.0.1", 443), "");
        var logs = new AccessLogStore();
        try {
            var service = new MonitorService(dataSource, tls, logs, buildInfo, tempDir);
            var first = service.snapshot(false);
            assertThat(first.storage().status()).isEqualTo("ok");
            assertThat(first.storage().files()).isEqualTo(2);
            assertThat(first.storage().uploadBytes()).isEqualTo(12);
            assertThat(first.storage().filesystemTotalBytes()).isNotNull().isPositive();
            assertThat(first.storage().filesystemUsableBytes()).isNotNull();

            Files.write(tempDir.resolve("d.txt"), new byte[]{1, 2, 3});
            var second = service.snapshot(false);
            assertThat(second.storage().files()).isEqualTo(2);
            assertThat(second.storage()).isEqualTo(first.storage());

            var missingService = new MonitorService(dataSource, tls, logs, buildInfo, tempDir.resolve("missing"));
            assertThat(missingService.snapshot(false).storage().status()).isEqualTo("missing");
            var fileService = new MonitorService(dataSource, tls, logs, buildInfo, tempDir.resolve("a.txt"));
            assertThat(fileService.snapshot(false).storage().status()).isEqualTo("unreadable");
            assertThat(service.snapshot(false).traffic().total()).isZero();
            assertThat(service.snapshot(false).database().ok()).isTrue();
            assertThat(service.snapshot(false).jvm().processors()).isPositive();
        } finally {
            tls.shutdown();
        }
    }

    @Test
    void monitorServiceClosesJdbcConnectionBeforeTlsAndHandlesFailures(@TempDir Path tempDir)
            throws Exception {
        DataSource mockSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);
        ResultSet resultSet = mock(ResultSet.class);
        DatabaseMetaData metaData = mock(DatabaseMetaData.class);
        when(mockSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);
        when(statement.executeQuery("SELECT 1")).thenReturn(resultSet);
        when(connection.getMetaData()).thenReturn(metaData);
        when(metaData.getDatabaseProductName()).thenReturn("MockDB");
        when(metaData.getDatabaseProductVersion()).thenReturn("9.9");

        AtomicBoolean closed = new AtomicBoolean();
        doAnswer(invocation -> {
            closed.set(true);
            return null;
        }).when(connection).close();

        var tlsProps = probeProperties("", "127.0.0.1", 443);
        tlsProps.setEnabled(false);
        var orderingTls = new TlsProbeService(tlsProps, "") {
            @Override
            public TlsInfo probe(boolean refresh) {
                assertThat(closed).isTrue();
                return super.probe(refresh);
            }
        };
        try {
            Path missingDir = tempDir.resolve("missing");
            var service = new MonitorService(mockSource, orderingTls, new AccessLogStore(), buildInfo,
                    missingDir);
            var snapshot = service.snapshot(false);
            assertThat(snapshot.database().ok()).isTrue();
            assertThat(snapshot.database().product()).isEqualTo("MockDB");
            assertThat(snapshot.database().version()).isEqualTo("9.9");
            assertThat(snapshot.database().maxConnections()).isNull();
            assertThat(snapshot.database().activeConnections()).isNull();
            assertThat(snapshot.storage().status()).isEqualTo("missing");
            verify(connection).close();
            verify(resultSet).close();
            verify(statement).close();
        } finally {
            orderingTls.shutdown();
        }

        DataSource broken = mock(DataSource.class);
        when(broken.getConnection()).thenThrow(new SQLException("offline"));
        var brokenTls = new TlsProbeService(probeProperties("", "127.0.0.1", 443), "");
        try {
            Path missingDir = tempDir.resolve("missing");
            var service = new MonitorService(broken, brokenTls, new AccessLogStore(), buildInfo, missingDir);
            var snapshot = service.snapshot(false);
            assertThat(snapshot.database().ok()).isFalse();
            assertThat(snapshot.database().product()).isNull();
            assertThat(snapshot.database().latencyMs()).isZero();
            assertThat(snapshot.tls().status()).isEqualTo("disabled");
            assertThat(snapshot.storage().status()).isEqualTo("missing");
        } finally {
            brokenTls.shutdown();
        }
    }

    private static AccessEntry entry(String method, String path, int status, String ip, String userAgent) {
        return new AccessEntry(Instant.now(), method, path, status, 1L, ip, userAgent);
    }

    private static void runFilter(AccessLogFilter filter, String method, String uri, int status,
                                  String remoteAddr, String userAgent) throws Exception {
        var request = new MockHttpServletRequest(method, uri);
        request.setRemoteAddr(remoteAddr);
        request.addHeader("User-Agent", userAgent);
        request.setQueryString("secretQuery=must-not-be-logged");
        request.addHeader("Cookie", "admin_session=secret-cookie");
        request.addHeader("Authorization", "Bearer secret-token");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> ((HttpServletResponse) res).setStatus(status));
    }

    private static int trackerSize(AccessLogStore store, String fieldName) throws Exception {
        Field trackerField = AccessLogStore.class.getDeclaredField(fieldName);
        trackerField.setAccessible(true);
        Object tracker = trackerField.get(store);
        Field countsField = tracker.getClass().getDeclaredField("counts");
        countsField.setAccessible(true);
        Map<?, ?> counts = (Map<?, ?>) countsField.get(tracker);
        return counts.size();
    }

    private static TlsProbeProperties probeProperties(String sniHost, String connectHost, int port) {
        var properties = new TlsProbeProperties();
        properties.setEnabled(true);
        properties.setSniHost(sniHost);
        properties.setConnectHost(connectHost);
        properties.setPort(port);
        properties.setWarningDays(30);
        properties.setTimeoutMs(1000);
        properties.setSuccessCacheSec(60);
        properties.setErrorCacheSec(60);
        properties.setRefreshCooldownSec(60);
        return properties;
    }

    private static void awaitAccepted(AtomicInteger accepted, int expected) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (accepted.get() < expected && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertThat(accepted.get()).isEqualTo(expected);
    }
}
