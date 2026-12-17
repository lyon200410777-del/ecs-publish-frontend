package dev.showcase.service;

import dev.showcase.dto.PostInput;
import dev.showcase.mapper.PostMapper;
import dev.showcase.security.ContentSanitizer;
import dev.showcase.vo.ContentViews.Post;
import dev.showcase.vo.ContentViews.PostCard;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PostService {
    private final PostMapper posts;
    private final AuditService audit;

    public PostService(PostMapper posts, AuditService audit) {
        this.posts = posts;
        this.audit = audit;
    }

    public List<PostCard> list(String status) {
        if (status != null && !status.equals("PUBLISHED") && !status.equals("DRAFT")) {
            throw ApiException.badRequest("Invalid status");
        }
        return posts.list(status);
    }

    public Post get(long id) {
        return ApiException.required(posts.byId(id));
    }

    @Transactional
    public Post visit(String slug) {
        // 同一次事务先原子累加再读回，草稿和不存在的文章都不会增加浏览量。
        ApiException.requireChange(posts.incrementViews(slug));
        return posts.bySlug(slug);
    }

    @Transactional
    public Post create(PostInput input) {
        insert(input);
        Post created = posts.bySlug(input.slug());
        audit.record("post.create", "post", created.id(), "新建文章");
        return created;
    }

    void insert(PostInput input) {
        check(input);
        posts.insert(input);
    }

    @Transactional
    public Post update(long id, PostInput input) {
        check(input);
        ApiException.requireChange(posts.update(id, input));
        audit.record("post.update", "post", id, "更新文章");
        return get(id);
    }

    @Transactional
    public void delete(long id) {
        ApiException.requireChange(posts.delete(id));
        audit.record("post.delete", "post", id, "删除文章");
    }

    private void check(PostInput p) {
        ContentSanitizer.check(p.slug(), p.title(), p.excerpt(), p.contentMd(), p.coverKey(),
                p.pillClass(), p.scriptSlug());
    }
}
