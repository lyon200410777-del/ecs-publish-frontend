package dev.showcase.mapper;

import dev.showcase.dto.RepoInput;
import dev.showcase.vo.ContentViews.Repo;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RepoMapper {
    List<Repo> list(boolean enabledOnly);
    Repo byId(long id);
    Repo byName(String name);
    void insert(RepoInput repo);
    int update(long id, RepoInput repo);
    int delete(long id);
}
