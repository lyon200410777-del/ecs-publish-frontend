package dev.showcase.mapper;

import dev.showcase.dto.ReleaseInput;
import dev.showcase.vo.ContentViews.Release;
import dev.showcase.vo.SiteViews.Stats;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SiteMapper {
    int ping();
    Stats stats();
    List<Release> releases(int limit);
    void retireLive();
    void insertRelease(ReleaseInput release);
}
