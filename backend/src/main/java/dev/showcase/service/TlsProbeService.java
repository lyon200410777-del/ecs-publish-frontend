package dev.showcase.service;

import dev.showcase.config.TlsProbeProperties;
import dev.showcase.vo.MonitorViews.TlsInfo;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.NoRouteToHostException;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import java.security.cert.CertPathBuilderException;
import java.security.cert.CertPathValidatorException;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateParsingException;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;
import javax.naming.InvalidNameException;
import javax.naming.ldap.LdapName;
import javax.naming.ldap.Rdn;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SNIServerName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;
import javax.security.auth.x500.X500Principal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * TLS 证书探测：目标主机/端口/SNI 只来自服务端配置，单线程守护执行器加总超时兜底，
 * 使用默认信任链与 HTTPS 主机名校验，并缓存成功/失败结果供监控页读取。
 */
@Service
public class TlsProbeService {
    private static final int DEFAULT_TIMEOUT_MS = 5000;
    private static final int MAX_CAUSE_DEPTH = 32;
    private static final int MAX_SAN_COUNT = 64;
    private static final int MAX_SAN_LENGTH = 253;
    private static final int MAX_CERT_TEXT = 256;
    private static final Pattern IPV4_LITERAL = Pattern.compile("^[0-9]{1,3}(\\.[0-9]{1,3}){3}$");

    private final TlsProbeProperties properties;
    private final String origin;
    private final ThreadPoolExecutor worker;
    private final Object lock = new Object();
    private long lastAttemptNanos;
    private CachedProbe cached;
    private CertificateSnapshot lastSuccess;

    public TlsProbeService(TlsProbeProperties properties, @Value("${app.origin:}") String origin) {
        this.properties = properties;
        this.origin = origin;
        this.worker = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(1),
                runnable -> {
                    Thread thread = new Thread(runnable, "tls-probe");
                    thread.setDaemon(true);
                    return thread;
                },
                new ThreadPoolExecutor.AbortPolicy());
    }

    @PreDestroy
    public void shutdown() {
        worker.shutdownNow();
    }

    public TlsInfo probe(boolean refresh) {
        Target target = resolveTarget();
        if (target.state() == TargetState.DISABLED) return disabledInfo();
        if (target.state() == TargetState.INVALID_SNI) return failureInfo("error", "INVALID_SNI", null);
        if (target.state() == TargetState.INVALID_CONFIG) return failureInfo("error", "CONNECT_FAILED", null);

        synchronized (lock) {
            long nowNanos = System.nanoTime();
            Instant now = Instant.now();
            if (!refresh && cached != null && isFresh(cached, nowNanos)) return render(cached, now);
            // 全局冷却与探测状态在同一把锁内判定，避免并发刷新同时穿透到真实握手。
            if (cached != null && inCooldown(nowNanos)) return render(cached, now);

            lastAttemptNanos = nowNanos;
            ProbeOutcome outcome = executeProbe(target);
            long storedAtNanos = System.nanoTime();
            if (outcome.success() != null) {
                lastSuccess = outcome.success();
                cached = CachedProbe.ofSuccess(outcome.success(), storedAtNanos);
            } else {
                cached = CachedProbe.ofFailure(outcome.failureStatus(), outcome.errorCode(),
                        outcome.checkedAt(), storedAtNanos);
            }
            return render(cached, Instant.now());
        }
    }

    private Target resolveTarget() {
        if (!properties.isEnabled()) return Target.DISABLED_TARGET;
        String sniHost = properties.getSniHost() == null ? "" : properties.getSniHost().trim();
        if (sniHost.isEmpty()) sniHost = hostFromOrigin(origin);
        if (sniHost.isEmpty()) return Target.DISABLED_TARGET;
        if (!isValidSniHost(sniHost)) return Target.INVALID_SNI_TARGET;

        String connectHost = properties.getConnectHost() == null ? "" : properties.getConnectHost().trim();
        int port = properties.getPort();
        if (connectHost.isEmpty() || port < 1 || port > 65535) return Target.INVALID_CONFIG_TARGET;
        return Target.active(connectHost, port, sniHost, effectiveTimeoutMs());
    }

    private static String hostFromOrigin(String rawOrigin) {
        if (rawOrigin == null || rawOrigin.isBlank()) return "";
        try {
            URI uri = URI.create(rawOrigin.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme())) return "";
            String host = uri.getHost();
            if (host == null || host.isBlank()) return "";
            return host.trim();
        } catch (IllegalArgumentException invalid) {
            return "";
        }
    }

    private static boolean isValidSniHost(String host) {
        if (isIpLiteral(host)) return false;
        try {
            new SNIHostName(host);
            return true;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private static boolean isIpLiteral(String host) {
        if (host.startsWith("[") || host.endsWith("]")) return true;
        if (host.indexOf(':') >= 0 || host.indexOf('%') >= 0) return true;
        String candidate = host.endsWith(".") ? host.substring(0, host.length() - 1) : host;
        return IPV4_LITERAL.matcher(candidate).matches();
    }

    private int effectiveTimeoutMs() {
        int configured = properties.getTimeoutMs();
        if (configured <= 0) return DEFAULT_TIMEOUT_MS;
        // 总超时不超过默认 5 秒，保证前端 8 秒请求窗口内必定得到结果。
        return Math.min(configured, DEFAULT_TIMEOUT_MS);
    }

    private boolean isFresh(CachedProbe entry, long nowNanos) {
        long ttlSec = entry.success() != null ? properties.getSuccessCacheSec() : properties.getErrorCacheSec();
        if (ttlSec <= 0) return false;
        return nowNanos - entry.storedAtNanos() < TimeUnit.SECONDS.toNanos(ttlSec);
    }

    private boolean inCooldown(long nowNanos) {
        long cooldownSec = Math.max(0, properties.getRefreshCooldownSec());
        if (cooldownSec <= 0) return false;
        return nowNanos - lastAttemptNanos < TimeUnit.SECONDS.toNanos(cooldownSec);
    }

    private TlsInfo render(CachedProbe entry, Instant now) {
        if (entry.success() != null) return certificateInfo(entry.success(), false, null, now);
        // 刷新失败但存在历史成功快照时回退为 stale，并保留失败原因供前端提示。
        if (lastSuccess != null) return certificateInfo(lastSuccess, true, entry.errorCode(), now);
        return failureInfo(entry.failureStatus(), entry.errorCode(), entry.checkedAt());
    }

    private ProbeOutcome executeProbe(Target target) {
        ProbeAttempt attempt = new ProbeAttempt();
        Future<ProbeOutcome> future;
        try {
            future = worker.submit(() -> runHandshake(target, attempt));
        } catch (RejectedExecutionException rejected) {
            return ProbeOutcome.ofFailure("error", "HANDSHAKE_FAILED");
        }
        try {
            return future.get(target.timeoutMs(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException timeout) {
            attempt.close();
            future.cancel(true);
            return ProbeOutcome.ofFailure("error", "TIMEOUT");
        } catch (InterruptedException interrupted) {
            attempt.close();
            future.cancel(true);
            Thread.currentThread().interrupt();
            return ProbeOutcome.ofFailure("error", "TIMEOUT");
        } catch (ExecutionException failure) {
            return classifyFailure(failure.getCause());
        }
    }

    private ProbeOutcome runHandshake(Target target, ProbeAttempt attempt) {
        int timeoutMs = target.timeoutMs();
        try (Socket raw = new Socket()) {
            attempt.trackRaw(raw);
            raw.connect(new InetSocketAddress(target.connectHost(), target.port()), timeoutMs);
            raw.setSoTimeout(timeoutMs);

            // 每次握手使用全新默认信任 SSLContext，禁止 trust-all 与跨探测复用会话。
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, null, null);
            SSLSocket tls = (SSLSocket) context.getSocketFactory()
                    .createSocket(raw, target.sniHost(), target.port(), true);
            attempt.trackTls(tls);
            try (SSLSocket socket = tls) {
                SSLParameters parameters = socket.getSSLParameters();
                List<SNIServerName> serverNames = List.of(new SNIHostName(target.sniHost()));
                parameters.setServerNames(serverNames);
                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                socket.setSSLParameters(parameters);
                socket.setSoTimeout(timeoutMs);

                long handshakeStart = System.nanoTime();
                socket.startHandshake();
                long handshakeMs = Math.max(0L,
                        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - handshakeStart));
                return readCertificate(socket, target.sniHost(), handshakeMs);
            }
        } catch (Exception error) {
            return classifyFailure(error);
        } finally {
            attempt.clear();
        }
    }

    private ProbeOutcome readCertificate(SSLSocket socket, String sniHost, long handshakeMs) throws Exception {
        SSLSession session = socket.getSession();
        Certificate[] chain = session.getPeerCertificates();
        if (chain == null || chain.length == 0) return ProbeOutcome.ofFailure("error", "HANDSHAKE_FAILED");
        if (!(chain[0] instanceof X509Certificate leaf)) {
            return ProbeOutcome.ofFailure("error", "HANDSHAKE_FAILED");
        }

        List<String> dnsNames = extractDnsNames(leaf);
        boolean matched = hostnameMatchesAny(dnsNames, sniHost);
        if (!matched && dnsNames.isEmpty()) matched = hostnameMatches(extractCommonName(leaf), sniHost);
        if (!matched) return ProbeOutcome.ofFailure("error", "HOSTNAME_MISMATCH");

        CertificateSnapshot snapshot = new CertificateSnapshot(
                cleanPrincipal(leaf.getSubjectX500Principal()),
                cleanPrincipal(leaf.getIssuerX500Principal()),
                List.copyOf(dnsNames),
                leaf.getNotBefore().toInstant(),
                leaf.getNotAfter().toInstant(),
                handshakeMs,
                Instant.now());
        return ProbeOutcome.ofSuccess(snapshot);
    }

    private static List<String> extractDnsNames(X509Certificate certificate) {
        List<String> names = new ArrayList<>();
        Collection<List<?>> alternativeNames;
        try {
            alternativeNames = certificate.getSubjectAlternativeNames();
        } catch (CertificateParsingException invalid) {
            return names;
        }
        if (alternativeNames == null) return names;
        for (List<?> item : alternativeNames) {
            if (item == null || item.size() < 2) continue;
            if (!(item.get(0) instanceof Integer type) || type != 2) continue;
            if (!(item.get(1) instanceof String dns)) continue;
            String cleaned = cleanText(dns, MAX_SAN_LENGTH);
            if (!cleaned.isEmpty() && names.size() < MAX_SAN_COUNT) names.add(cleaned);
        }
        return names;
    }

    private static String extractCommonName(X509Certificate certificate) {
        X500Principal subject = certificate.getSubjectX500Principal();
        if (subject == null) return "";
        try {
            LdapName name = new LdapName(subject.getName(X500Principal.RFC2253));
            for (Rdn rdn : name.getRdns()) {
                String type = rdn.getType();
                if (type != null && "CN".equalsIgnoreCase(type) && rdn.getValue() != null) {
                    return stripControl(String.valueOf(rdn.getValue()));
                }
            }
        } catch (InvalidNameException ignored) {
            return "";
        }
        return "";
    }

    private static String cleanPrincipal(X500Principal principal) {
        if (principal == null) return "";
        String rfc2253 = principal.getName(X500Principal.RFC2253);
        try {
            LdapName name = new LdapName(rfc2253);
            List<String> commonNames = new ArrayList<>();
            List<String> organizations = new ArrayList<>();
            for (Rdn rdn : name.getRdns()) {
                String type = rdn.getType();
                Object value = rdn.getValue();
                if (type == null || value == null) continue;
                String upperType = type.toUpperCase(Locale.ROOT);
                String text = cleanText(String.valueOf(value), MAX_CERT_TEXT);
                if ("CN".equals(upperType)) commonNames.add(text);
                else if ("O".equals(upperType)) organizations.add(text);
            }
            List<String> parts = new ArrayList<>();
            if (!commonNames.isEmpty()) parts.add("CN=" + String.join(", ", commonNames));
            if (!organizations.isEmpty()) parts.add("O=" + String.join(", ", organizations));
            if (!parts.isEmpty()) return truncate(String.join(", ", parts), MAX_CERT_TEXT);
        } catch (InvalidNameException ignored) {
            // 无法按 LDAP 名称解析时退回清理后的纯文本 DN。
        }
        return cleanText(rfc2253, MAX_CERT_TEXT);
    }

    private static boolean hostnameMatchesAny(List<String> names, String host) {
        for (String name : names) {
            if (hostnameMatches(name, host)) return true;
        }
        return false;
    }

    private static boolean hostnameMatches(String pattern, String host) {
        if (pattern == null || host == null) return false;
        String lowerPattern = pattern.toLowerCase(Locale.ROOT);
        String lowerHost = host.toLowerCase(Locale.ROOT);
        if (lowerPattern.equals(lowerHost)) return true;
        if (!lowerPattern.startsWith("*.")) return false;
        String suffix = lowerPattern.substring(1);
        if (!lowerHost.endsWith(suffix)) return false;
        String prefix = lowerHost.substring(0, lowerHost.length() - suffix.length());
        // 通配符只允许最左标签匹配一级域名，避免 *.example.org 命中多级子域。
        return !prefix.isEmpty() && prefix.indexOf('.') < 0;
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

    private static String cleanText(String value, int maxLength) {
        return truncate(stripControl(value), maxLength);
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) return "";
        if (value.length() <= maxLength) return value;
        return value.substring(0, maxLength);
    }

    private ProbeOutcome classifyFailure(Throwable error) {
        List<Throwable> chain = causeChain(error);
        if (hasExpiredReason(chain)) return ProbeOutcome.ofFailure("expired", "CERT_EXPIRED");
        if (hasTimeout(chain)) return ProbeOutcome.ofFailure("error", "TIMEOUT");
        if (hasHostnameMismatch(chain)) return ProbeOutcome.ofFailure("error", "HOSTNAME_MISMATCH");
        if (hasUntrustedCertificate(chain)) return ProbeOutcome.ofFailure("error", "UNTRUSTED_CERT");
        if (hasConnectFailure(chain)) return ProbeOutcome.ofFailure("error", "CONNECT_FAILED");
        return ProbeOutcome.ofFailure("error", "HANDSHAKE_FAILED");
    }

    private static List<Throwable> causeChain(Throwable start) {
        List<Throwable> chain = new ArrayList<>();
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = start;
        while (current != null && chain.size() < MAX_CAUSE_DEPTH && seen.add(current)) {
            chain.add(current);
            current = current.getCause();
        }
        return chain;
    }

    private static boolean hasExpiredReason(List<Throwable> chain) {
        for (Throwable item : chain) {
            if (!(item instanceof CertPathValidatorException certError)) continue;
            boolean leafIndex = certError.getIndex() == 0;
            boolean expired = certError.getReason() == CertPathValidatorException.BasicReason.EXPIRED;
            if (leafIndex && expired) return true;
        }
        return false;
    }

    private static boolean hasTimeout(List<Throwable> chain) {
        for (Throwable item : chain) {
            if (item instanceof SocketTimeoutException || item instanceof TimeoutException) return true;
        }
        return false;
    }

    private static boolean hasHostnameMismatch(List<Throwable> chain) {
        for (Throwable item : chain) {
            String message = item.getMessage();
            if (message == null) continue;
            String lower = message.toLowerCase(Locale.ROOT);
            if (lower.contains("no subject alternative")) return true;
            if (lower.contains("no name matching")) return true;
            if (lower.contains("hostname mismatch")) return true;
        }
        return false;
    }

    private static boolean hasUntrustedCertificate(List<Throwable> chain) {
        for (Throwable item : chain) {
            if (item instanceof CertificateException) return true;
            if (item instanceof CertPathValidatorException) return true;
            if (item instanceof CertPathBuilderException) return true;
            String className = item.getClass().getName();
            if ("sun.security.validator.ValidatorException".equals(className)) return true;
        }
        return false;
    }

    private static boolean hasConnectFailure(List<Throwable> chain) {
        for (Throwable item : chain) {
            if (item instanceof UnknownHostException) return true;
            if (item instanceof ConnectException) return true;
            if (item instanceof NoRouteToHostException) return true;
            if (item instanceof SocketException) return true;
        }
        return false;
    }

    private TlsInfo certificateInfo(CertificateSnapshot cert, boolean stale, String errorCode, Instant now) {
        long secondsRemaining = Duration.between(now, cert.notAfter()).getSeconds();
        long daysRemaining = Math.ceilDiv(secondsRemaining, 86400L);
        String status;
        if (daysRemaining <= 0) status = "expired";
        else if (daysRemaining <= properties.getWarningDays()) status = "expiring";
        else status = "ok";
        return new TlsInfo(status, errorCode, stale, cert.subject(), cert.issuer(), cert.dnsNames(),
                cert.notBefore(), cert.notAfter(), daysRemaining, cert.handshakeMs(), cert.checkedAt());
    }

    private static TlsInfo failureInfo(String status, String errorCode, Instant checkedAt) {
        return new TlsInfo(status, errorCode, false, null, null, List.of(), null, null, null, null, checkedAt);
    }

    private static TlsInfo disabledInfo() {
        return new TlsInfo("disabled", null, false, null, null, List.of(), null, null, null, null, null);
    }

    private enum TargetState { ACTIVE, DISABLED, INVALID_SNI, INVALID_CONFIG }

    private record Target(TargetState state, String connectHost, int port, String sniHost, int timeoutMs) {
        static final Target DISABLED_TARGET = new Target(TargetState.DISABLED, "", 0, "", 0);
        static final Target INVALID_SNI_TARGET = new Target(TargetState.INVALID_SNI, "", 0, "", 0);
        static final Target INVALID_CONFIG_TARGET = new Target(TargetState.INVALID_CONFIG, "", 0, "", 0);

        static Target active(String connectHost, int port, String sniHost, int timeoutMs) {
            return new Target(TargetState.ACTIVE, connectHost, port, sniHost, timeoutMs);
        }
    }

    private record CertificateSnapshot(String subject, String issuer, List<String> dnsNames,
                                       Instant notBefore, Instant notAfter, long handshakeMs, Instant checkedAt) {}

    private record ProbeOutcome(CertificateSnapshot success, String failureStatus, String errorCode,
                                Instant checkedAt) {
        static ProbeOutcome ofSuccess(CertificateSnapshot snapshot) {
            return new ProbeOutcome(snapshot, null, null, snapshot.checkedAt());
        }

        static ProbeOutcome ofFailure(String status, String errorCode) {
            return new ProbeOutcome(null, status, errorCode, Instant.now());
        }
    }

    private record CachedProbe(CertificateSnapshot success, String failureStatus, String errorCode,
                               Instant checkedAt, long storedAtNanos) {
        static CachedProbe ofSuccess(CertificateSnapshot snapshot, long storedAtNanos) {
            return new CachedProbe(snapshot, null, null, snapshot.checkedAt(), storedAtNanos);
        }

        static CachedProbe ofFailure(String status, String errorCode, Instant checkedAt,
                                     long storedAtNanos) {
            return new CachedProbe(null, status, errorCode, checkedAt, storedAtNanos);
        }
    }

    private static final class ProbeAttempt {
        private volatile Socket raw;
        private volatile SSLSocket tls;

        void trackRaw(Socket socket) {
            this.raw = socket;
        }

        void trackTls(SSLSocket socket) {
            this.tls = socket;
        }

        void clear() {
            this.raw = null;
            this.tls = null;
        }

        void close() {
            closeQuietly(tls);
            closeQuietly(raw);
        }

        private static void closeQuietly(Socket socket) {
            if (socket == null) return;
            try {
                socket.close();
            } catch (IOException ignored) {
                // 超时兜底关闭失败无需上报，结果已按 TIMEOUT 处理。
            }
        }
    }
}
