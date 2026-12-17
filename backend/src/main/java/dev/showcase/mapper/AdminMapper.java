package dev.showcase.mapper;

import dev.showcase.entity.AdminUser;
import dev.showcase.vo.AdminViews.AuditLog;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AdminMapper {
    long countUsers();
    void insertUser(String username, String passwordHash);
    AdminUser findUser(String username);
    AdminUser lockUser(long id);
    void changePassword(long id, String hash);
    void log(long userId, String action, String targetType, String targetKey, String summary, String ip);
    List<AuditLog> auditLogs(int limit);
}
