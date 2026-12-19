package dev.showcase.vo;

import dev.showcase.vo.SiteViews.BuildInfo;
import java.time.Instant;
import java.util.List;

/**
 * 后台监控与访问日志的只读视图对象，字段全部由服务端生成且不包含敏感请求内容。
 */
public final class MonitorViews {
    private MonitorViews() {}

    public record AccessEntry(Instant at, String method, String path, int status, long durationMs,
                              String ip, String userAgent) {}

    public record TrafficCount(String value, long count) {}

    public record TrafficSummary(Instant startedAt, long total, long s2xx, long s3xx, long s4xx, long s5xx,
                                 List<TrafficCount> topPaths, List<TrafficCount> topIps, boolean approximate) {}

    public record TlsInfo(String status, String errorCode, boolean stale, String subject, String issuer,
                          List<String> dnsNames, Instant notBefore, Instant notAfter, Long daysRemaining,
                          Long handshakeMs, Instant checkedAt) {}

    public record DatabaseInfo(boolean ok, double latencyMs, String product, String version,
                               Integer activeConnections, Integer idleConnections, Integer totalConnections,
                               Integer maxConnections, Integer waitingThreads) {}

    public record JvmInfo(double heapUsedMb, long heapMaxMb, double nonHeapUsedMb, int liveThreads,
                          long gcCount, long gcTimeMs, long uptimeSec, int processors) {}

    public record StorageInfo(String status, long files, long uploadBytes, Long filesystemTotalBytes,
                              Long filesystemUsableBytes, Instant scannedAt) {}

    public record MonitorSnapshot(TlsInfo tls, DatabaseInfo database, JvmInfo jvm, StorageInfo storage,
                                  TrafficSummary traffic, BuildInfo build) {}
}
