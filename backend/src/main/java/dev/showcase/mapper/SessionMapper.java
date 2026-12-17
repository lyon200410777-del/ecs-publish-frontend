package dev.showcase.mapper;

import dev.showcase.security.SessionStore;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SessionMapper extends SessionStore {}
