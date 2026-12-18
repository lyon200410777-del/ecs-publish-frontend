package dev.showcase.service;

import dev.showcase.dto.PostInput;
import dev.showcase.mapper.PostMapper;
import dev.showcase.security.ContentSanitizer;
import dev.showcase.vo.ContentViews.Post;
import dev.showcase.vo.ContentViews.PostCard;
import dev.showcase.vo.SiteViews.PostActivity;
import jakarta.annotation.PreDestroy;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Function;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PostService {
    private static final Logger log = LoggerFactory.getLogger(PostService.class);
    private static final int MAX_PENDING = 10_000;
    private static final ZoneId BLOG_ZONE = ZoneId.of("Asia/Shanghai");
    // MySQL ROW/FULL 的 binlog 会带上整行 MEDIUMTEXT content_md，按文章合并写入以减少日志放大。
    private final ConcurrentHashMap<String, LongAdder> pending = new ConcurrentHashMap<>();
    private final ReentrantReadWriteLock views = new ReentrantReadWriteLock();
    private final PostMapper posts;
    private final AuditService audit;
    private final TransactionTemplate transactions;

    public PostService(PostMapper posts, AuditService audit, TransactionTemplate transactions) {
        this.posts = posts;
        this.audit = audit;
        this.transactions = transactions;
    }

    public PostActivity activity() {
        LocalDate today = LocalDate.now(BLOG_ZONE);
        LocalDate start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(11);
        return new PostActivity(start, today, posts.activity(start, today));
    }

    public List<PostCard> list(String status) {
        if (status != null && !status.equals("PUBLISHED") && !status.equals("DRAFT")) {
            throw ApiException.badRequest("Invalid status");
        }
        return readViews(() -> posts.list(status).stream()
                .map(card -> card.withPendingViews(delta(card.slug()))).toList());
    }

    public Post get(long id) {
        return readViews(() -> {
            Post post = ApiException.required(posts.byId(id));
            return post.withPendingViews(delta(post.slug()));
        });
    }

    public Post visit(String slug, boolean countView) {
        return readViews(() -> {
            Post post = posts.bySlug(slug);
            if (post == null || !"PUBLISHED".equals(post.status())) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Not found");
            }
            long extra = countView ? increment(post.slug()) : delta(post.slug());
            return post.withPendingViews(extra);
        });
    }

    // 查库和叠加增量之间不能穿插落库，否则会漏算或重复计算同一批浏览量。
    private <T> T readViews(Supplier<T> query) {
        var lock = views.readLock();
        lock.lock();
        try {
            return query.get();
        } finally {
            lock.unlock();
        }
    }

    private long delta(String slug) {
        LongAdder count = pending.get(slug);
        return count == null ? 0 : count.sum();
    }

    private synchronized long increment(String slug) {
        // 只串行化内存操作，确保容量上限和每个 GET 返回的递增值都准确。
        if (pending.size() >= MAX_PENDING && !pending.containsKey(slug)) return 0;
        LongAdder count = pending.computeIfAbsent(slug, key -> new LongAdder());
        count.increment();
        return count.sum();
    }

    @Scheduled(fixedDelayString = "${app.view-flush-ms:30000}")
    @PreDestroy
    public void flushViews() {
        for (String slug : pending.keySet()) {
            var lock = views.writeLock();
            lock.lock();
            try {
                flushOne(slug);
            } finally {
                lock.unlock();
            }
        }
    }

    private void flushOne(String slug) {
        LongAdder count = pending.remove(slug);
        if (count == null) return;
        try {
            posts.addViews(slug, count.sum());
        } catch (RuntimeException error) {
            pending.put(slug, count);
            log.warn("浏览量写入失败，保留待重试的计数 slug={} cause={}", slug, error.getClass().getSimpleName());
        }
    }

    @Transactional
    public Post create(PostInput input) {
        check(input);
        posts.insert(input);
        Post created = posts.bySlug(input.slug());
        if ("PUBLISHED".equals(created.status())) posts.recordSubmission(LocalDate.now(BLOG_ZONE));
        audit.record("post.create", "post", created.id(), "新建文章");
        return created;
    }

    boolean hasActivity() {
        return posts.hasActivity();
    }

    void seed(PostInput input, boolean recordActivity) {
        check(input);
        posts.insert(input);
        if (recordActivity) posts.recordSubmission(input.publishedAt().atZone(BLOG_ZONE).toLocalDate());
    }

    public Post update(long id, PostInput input) {
        check(input);
        return change(id, previous -> {
            String slug = previous.slug();
            // 改名或撤回后旧 slug 无法再命中已发布行，在同一事务中先保存增量。
            long count = delta(slug);
            if (count > 0) posts.addViews(slug, count);
            ApiException.requireChange(posts.update(id, input));
            Post saved = posts.byId(id);
            if ("PUBLISHED".equals(saved.status()) && !revision(previous).equals(revision(saved))) {
                posts.recordSubmission(LocalDate.now(BLOG_ZONE));
            }
            audit.record("post.update", "post", id, "更新文章");
            return saved;
        });
    }

    // 浏览量和更新时间不是编辑内容，重复保存同一版本不产生提交。
    private static PostInput revision(Post post) {
        return new PostInput(post.slug(), post.title(), post.excerpt(), post.contentMd(), post.coverKey(),
                post.pillClass(), post.status(), post.displayWeight(), post.includeTopology(),
                post.scriptSlug(), post.publishedAt());
    }

    public void delete(long id) {
        change(id, ignored -> {
            ApiException.requireChange(posts.delete(id));
            audit.record("post.delete", "post", id, "删除文章");
            return null;
        });
    }

    private Post change(long id, Function<Post, Post> operation) {
        var lock = views.writeLock();
        lock.lock();
        try {
            Post previous = ApiException.required(posts.byId(id));
            // 写锁覆盖事务提交，防止并发读重新创建旧键。事务失败时保留原计数。
            Post result = transactions.execute(status -> operation.apply(previous));
            pending.remove(previous.slug());
            return result;
        } finally {
            lock.unlock();
        }
    }

    private void check(PostInput p) {
        ContentSanitizer.check(p.slug(), p.title(), p.excerpt(), p.contentMd(), p.coverKey(),
                p.pillClass(), p.scriptSlug());
    }
}
