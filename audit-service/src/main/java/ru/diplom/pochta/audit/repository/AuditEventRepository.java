package ru.diplom.pochta.audit.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.diplom.pochta.audit.entity.AuditEvent;

public interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {

    List<AuditEvent> findTop100ByOrderByCreatedAtDesc();
}
