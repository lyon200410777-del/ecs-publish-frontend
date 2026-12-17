package dev.showcase.service;

import dev.showcase.dto.RepoInput;
import dev.showcase.mapper.RepoMapper;
import dev.showcase.security.ContentSanitizer;
import dev.showcase.vo.ContentViews.Repo;
import java.net.URI;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RepoService {
    private final RepoMapper repos;
    private final AuditService audit;

    public RepoService(RepoMapper repos, AuditService audit) {
        this.repos = repos;
        this.audit = audit;
    }

    public List<Repo> list(boolean enabledOnly) {
        return repos.list(enabledOnly);
    }

    public Repo get(long id) {
        return ApiException.required(repos.byId(id));
    }

    @Transactional
    public Repo create(RepoInput input) {
        insert(input);
        Repo created = repos.byName(input.name());
        audit.record("repo.create", "repo", created.id(), "新建仓库");
        return created;
    }

    void insert(RepoInput input) {
        check(input);
        repos.insert(input);
    }

    @Transactional
    public Repo update(long id, RepoInput input) {
        check(input);
        ApiException.requireChange(repos.update(id, input));
        audit.record("repo.update", "repo", id, "更新仓库");
        return get(id);
    }

    @Transactional
    public void delete(long id) {
        ApiException.requireChange(repos.delete(id));
        audit.record("repo.delete", "repo", id, "删除仓库");
    }

    private void check(RepoInput repo) {
        ContentSanitizer.check(repo.name(), repo.language(), repo.pillClass(), repo.publicUrl(),
                repo.role(), repo.description(), repo.architecture());
        if (repo.publicUrl().isEmpty()) return;
        if ("private".equals(repo.visibility())) throw ApiException.badRequest("Private repository cannot have a URL");
        try {
            URI url = URI.create(repo.publicUrl());
            boolean http = "https".equalsIgnoreCase(url.getScheme()) || "http".equalsIgnoreCase(url.getScheme());
            if (!http || url.getHost() == null || url.getUserInfo() != null) {
                throw ApiException.badRequest("Invalid public URL");
            }
        } catch (IllegalArgumentException malformed) {
            throw ApiException.badRequest("Invalid public URL");
        }
    }
}
