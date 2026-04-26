package ru.diplom.pochta.audit.service;

import java.time.OffsetDateTime;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;
import ru.diplom.pochta.audit.config.RabbitConfig;
import ru.diplom.pochta.audit.dto.MailSentEvent;
import ru.diplom.pochta.audit.entity.AuditEvent;
import ru.diplom.pochta.audit.repository.AuditEventRepository;

@Service
public class AuditListener {

    private final AuditEventRepository auditEventRepository;

    public AuditListener(AuditEventRepository auditEventRepository) {
        this.auditEventRepository = auditEventRepository;
    }

    @RabbitListener(queues = RabbitConfig.AUDIT_QUEUE)
    public void onMailSent(MailSentEvent event) {
        AuditEvent auditEvent = new AuditEvent();
        auditEvent.setEventType("MAIL_SENT");
        auditEvent.setActor(event.sender());
        auditEvent.setTarget(event.recipient());
        auditEvent.setPayload("mailId=" + event.mailId() + ",subject=" + event.subject());
        auditEvent.setCreatedAt(OffsetDateTime.now());
        auditEventRepository.save(auditEvent);
    }
}
