package dev.showcase.security;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class InMemoryRateLimiter implements RateLimiter {
    private static final int LIMIT = 5;
    private static final long WINDOW = Duration.ofMinutes(5).toNanos();
    private final Map<String, Integer> attempts = new HashMap<>();
    private long start = System.nanoTime();

    @Override
    public synchronized boolean tryAcquire(String ip) {
        long now = System.nanoTime();
        if (now - start >= WINDOW) {
            start = now;
            attempts.clear();
        }
        int count = attempts.getOrDefault(ip, 0);
        if (count >= LIMIT) return false;
        attempts.put(ip, count + 1);
        return true;
    }

    @Override
    public synchronized void reset(String ip) {
        attempts.remove(ip);
    }
}
