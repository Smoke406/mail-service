package ru.diplom.pochta.notification.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;
import ru.diplom.pochta.notification.config.RabbitConfig;
import ru.diplom.pochta.notification.dto.MailSentEvent;
import ru.diplom.pochta.notification.dto.MailStatusEvent;

@Service
public class NotificationListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);

    @RabbitListener(queues = RabbitConfig.NOTIFICATION_QUEUE)
    public void onMailSent(MailSentEvent event) {
        log.info(
                "Notification: new mail {} from {} to {} with subject '{}'",
                event.mailId(),
                event.sender(),
                event.recipient(),
                event.subject()
        );
    }

    @RabbitListener(queues = RabbitConfig.MAIL_STATUS_QUEUE)
    public void onMailStatus(MailStatusEvent event) {
        log.info(
                "Notification: mail {} status {} sender={} recipient={} at={}",
                event.mailId(),
                event.status(),
                event.sender(),
                event.recipient(),
                event.happenedAt()
        );
    }
}
