package ru.diplom.pochta.audit.controller;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.diplom.pochta.audit.dto.AuditEventResponse;
import ru.diplom.pochta.audit.service.AuditQueryService;

@RestController
@RequestMapping("/api/audit")
public class AuditController {

    private final AuditQueryService auditQueryService;

    public AuditController(AuditQueryService auditQueryService) {
        this.auditQueryService = auditQueryService;
    }

    @GetMapping
    public ResponseEntity<List<AuditEventResponse>> latest() {
        return ResponseEntity.ok(auditQueryService.latest());
    }
}
