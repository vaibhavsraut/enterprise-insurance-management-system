package com.insurance.service;

import com.insurance.entity.AppUser;
import com.insurance.entity.AuditLog;
import com.insurance.repository.AuditLogRepository;
import com.insurance.repository.UserRepository;
import com.insurance.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes a simple audit trail for key write actions. The entry is saved in the
 * caller's transaction, so a failed business action never leaves an audit row.
 */
@Service
@RequiredArgsConstructor
public class AuditService {

    private static final int MAX_DETAILS_LENGTH = 500;

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuthUser actor, String action, String entityType, Long entityId, String details) {
        AuditLog log = new AuditLog();
        if (actor != null) {
            AppUser actorRef = userRepository.getReferenceById(actor.id());
            log.setActor(actorRef);
            log.setActorEmail(actor.email());
        }
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        if (details != null && details.length() > MAX_DETAILS_LENGTH) {
            log.setDetails(details.substring(0, MAX_DETAILS_LENGTH));
        } else {
            log.setDetails(details);
        }
        auditLogRepository.save(log);
    }
}
