package dev.showcase.mapper;

import dev.showcase.dto.PostInput;
import dev.showcase.vo.ContentViews.Post;
import dev.showcase.vo.ContentViews.PostCard;
import dev.showcase.vo.SiteViews.ActivityDay;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface PostMapper {
    List<PostCard> list(String status);
    Post byId(long id);
    void recordSubmission(LocalDate date);
    boolean hasActivity();
    List<ActivityDay> activity(LocalDate start, LocalDate through);
    Post bySlug(String slug);
    int addViews(String slug, long delta);
    void insert(PostInput post);
    int update(long id, PostInput post);
    int delete(long id);
}
