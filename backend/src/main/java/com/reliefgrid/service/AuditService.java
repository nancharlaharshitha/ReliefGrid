package com.reliefgrid.service;

import com.reliefgrid.model.AuditLog;
import com.reliefgrid.repository.AuditLogRepository;
import com.reliefgrid.security.CurrentUserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AuditService {
    private static final Logger log = LoggerFactory.getLogger(AuditService.class);
    private final AuditLogRepository repo;
    private final CurrentUserService currentUser;

    public AuditService(AuditLogRepository repo, CurrentUserService currentUser) {
        this.repo = repo;
        this.currentUser = currentUser;
    }

    public void record(String action, String entityType, Object entityId, String details) {
        String email = currentUser.actorEmail();
        String role = currentUser.actorRole();
        String idText = entityId == null ? null : String.valueOf(entityId);
        repo.save(new AuditLog(email, role, action, entityType, idText, details));
        log.info("AUDIT actor={} role={} action={} entity={}:{} details={}",
            email, role, action, entityType, idText, details);
    }

    public List<AuditLog> recent() {
        return repo.findTop100ByOrderByCreatedAtDescIdDesc();
    }
}
