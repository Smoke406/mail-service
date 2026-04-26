package ru.diplom.pochta.audit.service;

import java.util.List;
import org.springframework.stereotype.Service;
import ru.diplom.pochta.audit.dto.AuditEventResponse;
import ru.diplom.pochta.audit.entity.AuditEvent;
import ru.diplom.pochta.audit.repository.AuditEventRepository;

@Service
public class AuditQueryService {

    private final AuditEventRepository auditEventRepository;

    public AuditQueryService(AuditEventRepository auditEventRepository) {
        this.auditEventRepository = auditEventRepository;
    }

    public List<AuditEventResponse> latest() {
        return auditEventRepository.findTop100ByOrderByCreatedAtDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private AuditEventResponse toResponse(AuditEvent event) {
        return new AuditEventResponse(
                event.getId(),
                event.getEventType(),
                event.getActor(),
                event.getTarget(),
                event.getPayload(),
                event.getCreatedAt()
        );
    }
}
