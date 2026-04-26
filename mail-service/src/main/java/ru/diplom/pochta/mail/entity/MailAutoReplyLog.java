package ru.diplom.pochta.mail.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

@Entity
@Table(name = "mail_auto_reply_log")
public class MailAutoReplyLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String mailbox;

    @Column(nullable = false)
    private String peerMailbox;

    @Column(nullable = false)
    private OffsetDateTime lastRepliedAt;

    public Long getId() {
        return id;
    }

    public String getMailbox() {
        return mailbox;
    }

    public void setMailbox(String mailbox) {
        this.mailbox = mailbox;
    }

    public String getPeerMailbox() {
        return peerMailbox;
    }

    public void setPeerMailbox(String peerMailbox) {
        this.peerMailbox = peerMailbox;
    }

    public OffsetDateTime getLastRepliedAt() {
        return lastRepliedAt;
    }

    public void setLastRepliedAt(OffsetDateTime lastRepliedAt) {
        this.lastRepliedAt = lastRepliedAt;
    }
}
