package dev.showcase.service;

import dev.showcase.dto.ScriptInput;
import dev.showcase.mapper.ScriptMapper;
import dev.showcase.security.ContentSanitizer;
import dev.showcase.security.Digests;
import dev.showcase.vo.ContentViews.Script;
import dev.showcase.vo.ContentViews.ScriptCard;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScriptService {
    private final ScriptMapper scripts;
    private final AuditService audit;

    public ScriptService(ScriptMapper scripts, AuditService audit) {
        this.scripts = scripts;
        this.audit = audit;
    }

    public List<ScriptCard> list(boolean enabledOnly) {
        return scripts.list(enabledOnly);
    }

    public Script get(long id) {
        return ApiException.required(scripts.byId(id));
    }

    public Script getEnabled(String slug) {
        return ApiException.required(scripts.enabledBySlug(slug));
    }

    @Transactional
    public Script create(ScriptInput input) {
        insert(input);
        Script created = scripts.bySlug(input.slug());
        audit.record("script.create", "script", created.id(), "新建脚本");
        return created;
    }

    void insert(ScriptInput input) {
        check(input);
        scripts.insert(input, (int) input.content().lines().count(), Digests.hex(input.content()));
    }

    @Transactional
    public Script update(long id, ScriptInput input) {
        check(input);
        int lines = (int) input.content().lines().count();
        ApiException.requireChange(scripts.update(id, input, lines, Digests.hex(input.content())));
        audit.record("script.update", "script", id, "更新脚本");
        return get(id);
    }

    @Transactional
    public void delete(long id) {
        ApiException.requireChange(scripts.delete(id));
        audit.record("script.delete", "script", id, "删除脚本");
    }

    private void check(ScriptInput s) {
        ContentSanitizer.check(s.slug(), s.tagline(), s.flow(), s.sourcePath(), s.content());
    }
}
