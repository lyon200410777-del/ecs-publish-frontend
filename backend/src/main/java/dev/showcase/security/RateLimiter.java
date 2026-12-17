package dev.showcase.security;

// 将登录频率限制与进程内存隔离，未来可由共享存储实现。
public interface RateLimiter {
    boolean tryAcquire(String ip);
    void reset(String ip);
}
