package dev.showcase.mapper;

import dev.showcase.dto.ScriptInput;
import dev.showcase.vo.ContentViews.Script;
import dev.showcase.vo.ContentViews.ScriptCard;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ScriptMapper {
    List<ScriptCard> list(boolean enabledOnly);
    Script byId(long id);
    Script bySlug(String slug);
    Script enabledBySlug(String slug);
    void insert(ScriptInput script, int lines, String hash);
    int update(long id, ScriptInput script, int lines, String hash);
    int delete(long id);
}
