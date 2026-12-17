package dev.showcase.mapper;

import dev.showcase.dto.PostInput;
import dev.showcase.vo.ContentViews.Post;
import dev.showcase.vo.ContentViews.PostCard;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface PostMapper {
    List<PostCard> list(String status);
    Post byId(long id);
    Post bySlug(String slug);
    int incrementViews(String slug);
    void insert(PostInput post);
    int update(long id, PostInput post);
    int delete(long id);
}
