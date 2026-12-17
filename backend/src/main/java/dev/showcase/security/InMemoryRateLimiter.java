package dev.showcase.security;

import java.time.Duration;
import java.util.LinkedHashMap;
import org.springframework.stereotype.Component;

@Component
public class InMemoryRateLimiter implements RateLimiter {
    private static final int LIMIT = 5;
    private static final long WINDOW = Duration.ofMinutes(5).toNanos();
    private static final int MAX_ENTRIES = 10_000;
    private final LinkedHashMap<String, Window> attempts = new LinkedHashMap<>();

    private record Window(long start, int count) {}

    @Override
    public synchronized boolean tryAcquire(String ip) {
        long now = System.nanoTime();
        // 插入顺序就是窗口开始顺序，清掉过期前缀即可，避免每次扫描一万条记录。
        while (!attempts.isEmpty() && now - attempts.firstEntry().getValue().start() >= WINDOW) {
            attempts.pollFirstEntry();
        }
        Window window = attempts.get(ip);
        if (window == null) {
            if (attempts.size() >= MAX_ENTRIES) attempts.pollFirstEntry();
            window = new Window(now, 0);
        }
        if (window.count() >= LIMIT) return false;
        attempts.put(ip, new Window(window.start(), window.count() + 1));
        return true;
    }

    @Override
    public synchronized void reset(String ip) {
        attempts.remove(ip);
    }
}
