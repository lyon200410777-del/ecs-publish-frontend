package dev.showcase.service;

import dev.showcase.vo.MonitorViews.AccessEntry;
import dev.showcase.vo.MonitorViews.TrafficCount;
import dev.showcase.vo.MonitorViews.TrafficSummary;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 进程内访问日志与流量统计存储：固定容量环形队列保证 -Xmx256m 下内存有界，
 * 精确计数器记录启动以来的状态码分布，Space-Saving 近似记录热点路径和来源 IP。
 */
@Component
public class AccessLogStore {
    static final int RECENT_CAPACITY = 500;
    static final int ANOMALY_CAPACITY = 200;
    static final int TOP_SLOTS = 256;
    static final int TOP_LIMIT = 8;
    public static final int MAX_QUERY_LENGTH = 64;
    public static final int MAX_LIMIT = 200;

    private final Instant startedAt = Instant.now();
    private final ArrayDeque<AccessEntry> recent = new ArrayDeque<>(RECENT_CAPACITY + 1);
    private final ArrayDeque<AccessEntry> anomalies = new ArrayDeque<>(ANOMALY_CAPACITY + 1);
    private final SpaceSaving topPaths = new SpaceSaving(TOP_SLOTS);
    private final SpaceSaving topIps = new SpaceSaving(TOP_SLOTS);
    private long total;
    private long s2xx;
    private long s3xx;
    private long s4xx;
    private long s5xx;

    public synchronized void record(AccessEntry entry) {
        if (entry == null) return;
        // 计数器与环形队列在同一把锁内更新，保证汇总结果不会看到半条记录。
        total++;
        int status = entry.status();
        if (status >= 200 && status < 300) s2xx++;
        else if (status >= 300 && status < 400) s3xx++;
        else if (status >= 400 && status < 500) s4xx++;
        else if (status >= 500) s5xx++;

        addNewest(recent, entry, RECENT_CAPACITY);
        if (status >= 400) addNewest(anomalies, entry, ANOMALY_CAPACITY);
        topPaths.add(entry.path());
        topIps.add(entry.ip());
    }

    private static void addNewest(ArrayDeque<AccessEntry> deque, AccessEntry entry, int capacity) {
        deque.addFirst(entry);
        if (deque.size() > capacity) deque.removeLast();
    }

    public List<AccessEntry> query(String kind, String q, int limit) {
        boolean anomalyOnly;
        if ("all".equals(kind)) anomalyOnly = false;
        else if ("anomaly".equals(kind)) anomalyOnly = true;
        else throw ApiException.badRequest("Invalid kind");

        String needle = q == null ? "" : q;
        if (needle.length() > MAX_QUERY_LENGTH) throw ApiException.badRequest("Query too long");
        if (limit < 1 || limit > MAX_LIMIT) throw ApiException.badRequest("Invalid limit");

        List<AccessEntry> snapshot;
        synchronized (this) {
            snapshot = new ArrayList<>(anomalyOnly ? anomalies : recent);
        }
        // 快照后在锁外过滤，慢查询不会阻塞写日志的请求线程。
        return filter(snapshot, needle, limit);
    }

    private static List<AccessEntry> filter(List<AccessEntry> entries, String needle, int limit) {
        String lowerNeedle = needle.toLowerCase(Locale.ROOT);
        List<AccessEntry> result = new ArrayList<>(Math.min(limit, entries.size()));
        for (AccessEntry entry : entries) {
            if (result.size() >= limit) break;
            if (lowerNeedle.isEmpty() || matches(entry, lowerNeedle)) result.add(entry);
        }
        return result;
    }

    private static boolean matches(AccessEntry entry, String lowerNeedle) {
        return containsIgnoreCase(entry.path(), lowerNeedle)
                || containsIgnoreCase(entry.ip(), lowerNeedle)
                || containsIgnoreCase(entry.method(), lowerNeedle)
                || containsIgnoreCase(entry.userAgent(), lowerNeedle);
    }

    private static boolean containsIgnoreCase(String value, String lowerNeedle) {
        if (value == null) return false;
        return value.toLowerCase(Locale.ROOT).contains(lowerNeedle);
    }

    public synchronized TrafficSummary summary() {
        return new TrafficSummary(startedAt, total, s2xx, s3xx, s4xx, s5xx,
                topPaths.top(TOP_LIMIT), topIps.top(TOP_LIMIT), true);
    }

    /**
     * 固定槽位的 Space-Saving 近似 Top-K：槽位满后淘汰最小计数项，不会在遇到首批 key 后冻结。
     */
    static final class SpaceSaving {
        private final int capacity;
        private final Map<String, Long> counts = new HashMap<>();

        SpaceSaving(int capacity) {
            this.capacity = capacity;
        }

        void add(String rawKey) {
            String key = rawKey == null ? "" : rawKey;
            Long existing = counts.get(key);
            if (existing != null) {
                counts.put(key, existing + 1);
                return;
            }
            if (counts.size() < capacity) {
                counts.put(key, 1L);
                return;
            }
            replaceMinimum(key);
        }

        private void replaceMinimum(String key) {
            String minimumKey = null;
            long minimumCount = Long.MAX_VALUE;
            for (Map.Entry<String, Long> entry : counts.entrySet()) {
                if (entry.getValue() < minimumCount) {
                    minimumCount = entry.getValue();
                    minimumKey = entry.getKey();
                }
            }
            if (minimumKey == null) return;
            counts.remove(minimumKey);
            counts.put(key, minimumCount + 1);
        }

        List<TrafficCount> top(int limit) {
            List<Map.Entry<String, Long>> entries = new ArrayList<>(counts.entrySet());
            entries.sort((left, right) -> {
                int byCount = Long.compare(right.getValue(), left.getValue());
                if (byCount != 0) return byCount;
                return left.getKey().compareTo(right.getKey());
            });
            int size = Math.min(limit, entries.size());
            List<TrafficCount> result = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                Map.Entry<String, Long> entry = entries.get(i);
                result.add(new TrafficCount(entry.getKey(), entry.getValue()));
            }
            return result;
        }
    }
}
