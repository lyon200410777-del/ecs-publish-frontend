package dev.showcase.service;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import dev.showcase.vo.MonitorViews.DatabaseInfo;
import dev.showcase.vo.MonitorViews.JvmInfo;
import dev.showcase.vo.MonitorViews.MonitorSnapshot;
import dev.showcase.vo.MonitorViews.StorageInfo;
import dev.showcase.vo.SiteViews.BuildInfo;
import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 汇总后台监控快照：数据库短连接检查、JVM 运行时指标、上传目录容量与访问流量统计。
 * 所有探测均做了降级处理，单个子系统失败不影响其余监控维度返回。
 */
@Service
public class MonitorService {
    private static final long STORAGE_CACHE_NANOS = TimeUnit.SECONDS.toNanos(30);

    private final DataSource dataSource;
    private final TlsProbeService tlsProbe;
    private final AccessLogStore accessLogs;
    private final BuildInfo build;
    private final Path uploadDir;
    private final Object storageLock = new Object();
    private volatile CachedStorage cachedStorage;

    public MonitorService(DataSource dataSource, TlsProbeService tlsProbe, AccessLogStore accessLogs,
                          BuildInfo build, @Value("${app.upload-dir}") Path uploadDir) {
        this.dataSource = dataSource;
        this.tlsProbe = tlsProbe;
        this.accessLogs = accessLogs;
        this.build = build;
        this.uploadDir = uploadDir;
    }

    public MonitorSnapshot snapshot(boolean refresh) {
        // 数据库短连接在返回前关闭，随后才做可能较慢的 TLS 与存储检查，避免长期占用连接池。
        DatabaseInfo database = databaseInfo();
        var tls = tlsProbe.probe(refresh);
        StorageInfo storage = storageInfo();
        JvmInfo jvm = jvmInfo();
        var traffic = accessLogs.summary();
        return new MonitorSnapshot(tls, database, jvm, storage, traffic, build);
    }

    private DatabaseInfo databaseInfo() {
        PoolStats pool = readPoolStats();
        Connection connection = null;
        try {
            connection = dataSource.getConnection();
            long started = System.nanoTime();
            try (Statement statement = connection.createStatement();
                 ResultSet ignored = statement.executeQuery("SELECT 1")) {
                ignored.next();
            }
            double latencyMs = (System.nanoTime() - started) / 1_000_000.0;
            DatabaseMetaData meta = connection.getMetaData();
            String product = meta.getDatabaseProductName();
            String version = meta.getDatabaseProductVersion();
            return new DatabaseInfo(true, latencyMs, product, version, pool.active(), pool.idle(),
                    pool.total(), pool.max(), pool.waiting());
        } catch (SQLException | RuntimeException error) {
            return new DatabaseInfo(false, 0.0, null, null, pool.active(), pool.idle(),
                    pool.total(), pool.max(), pool.waiting());
        } finally {
            closeQuietly(connection);
        }
    }

    private PoolStats readPoolStats() {
        try {
            if (!(dataSource instanceof HikariDataSource hikari)) {
                return new PoolStats(null, null, null, null, null);
            }
            Integer max = hikari.getMaximumPoolSize();
            HikariPoolMXBean pool = hikari.getHikariPoolMXBean();
            if (pool == null) return new PoolStats(null, null, null, max, null);
            return new PoolStats(pool.getActiveConnections(), pool.getIdleConnections(),
                    pool.getTotalConnections(), max, pool.getThreadsAwaitingConnection());
        } catch (RuntimeException error) {
            // 连接池已关闭或未初始化时只保留已读取的字段，不能拖垮整个监控接口。
            return new PoolStats(null, null, null, null, null);
        }
    }

    private static void closeQuietly(Connection connection) {
        if (connection == null) return;
        try {
            connection.close();
        } catch (SQLException ignored) {
            // 关闭失败不影响已经采集的数据库指标。
        }
    }

    private JvmInfo jvmInfo() {
        Runtime runtime = Runtime.getRuntime();
        double heapUsedMb = (runtime.totalMemory() - runtime.freeMemory()) / 1048576.0;
        long heapMaxMb = runtime.maxMemory() / 1048576L;
        MemoryUsage nonHeap = ManagementFactory.getMemoryMXBean().getNonHeapMemoryUsage();
        double nonHeapUsedMb = nonHeap.getUsed() / 1048576.0;
        int liveThreads = ManagementFactory.getThreadMXBean().getThreadCount();
        int processors = runtime.availableProcessors();
        long uptimeSec = ManagementFactory.getRuntimeMXBean().getUptime() / 1000;

        long gcCount = 0;
        long gcTimeMs = 0;
        for (GarbageCollectorMXBean collector : ManagementFactory.getGarbageCollectorMXBeans()) {
            long count = collector.getCollectionCount();
            long time = collector.getCollectionTime();
            if (count > 0) gcCount += count;
            if (time > 0) gcTimeMs += time;
        }
        return new JvmInfo(heapUsedMb, heapMaxMb, nonHeapUsedMb, liveThreads,
                gcCount, gcTimeMs, uptimeSec, processors);
    }

    private StorageInfo storageInfo() {
        long now = System.nanoTime();
        CachedStorage current = cachedStorage;
        if (current != null && now - current.sampledAtNanos() < STORAGE_CACHE_NANOS) {
            return current.info();
        }
        synchronized (storageLock) {
            current = cachedStorage;
            if (current != null && System.nanoTime() - current.sampledAtNanos() < STORAGE_CACHE_NANOS) {
                return current.info();
            }
            StorageInfo info = scanStorage();
            cachedStorage = new CachedStorage(info, System.nanoTime());
            return info;
        }
    }

    private StorageInfo scanStorage() {
        Instant scannedAt = Instant.now();
        if (!Files.exists(uploadDir)) {
            return new StorageInfo("missing", 0, 0, null, null, scannedAt);
        }
        Long filesystemTotal = null;
        Long filesystemUsable = null;
        try {
            FileStore store = Files.getFileStore(uploadDir);
            long total = store.getTotalSpace();
            if (total > 0) {
                filesystemTotal = total;
                filesystemUsable = store.getUsableSpace();
            }
        } catch (IOException | SecurityException unavailable) {
            filesystemTotal = null;
            filesystemUsable = null;
        }

        long files = 0;
        long uploadBytes = 0;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(uploadDir)) {
            for (Path entry : stream) {
                if (!Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS)) continue;
                try {
                    uploadBytes += Files.size(entry);
                    files++;
                } catch (IOException vanished) {
                    // 文件可能在扫描期间被删除，直接跳过该条目。
                }
            }
        } catch (IOException | DirectoryIteratorException | SecurityException error) {
            return new StorageInfo("unreadable", 0, 0, filesystemTotal, filesystemUsable, scannedAt);
        }
        return new StorageInfo("ok", files, uploadBytes, filesystemTotal, filesystemUsable, scannedAt);
    }

    private record PoolStats(Integer active, Integer idle, Integer total, Integer max, Integer waiting) {}

    private record CachedStorage(StorageInfo info, long sampledAtNanos) {}
}
