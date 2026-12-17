package dev.showcase.service;

import dev.showcase.entity.AdminSession;
import dev.showcase.mapper.AdminMapper;
import dev.showcase.vo.AdminViews.AuditLog;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class AuditService {
    private final AdminMapper admins;
    private final HttpServletRequest request;

    public AuditService(AdminMapper admins, HttpServletRequest request) {
        this.admins = admins;
        this.request = request;
    }

    public void record(String action, String type, Object key, String summary) {
        var actor = (AdminSession) request.getAttribute("admin");
        admins.log(actor.userId(), action, type, key.toString(), summary, request.getRemoteAddr());
    }

    public List<AuditLog> recent(int limit) {
        return admins.auditLogs(limit);
    }
}
