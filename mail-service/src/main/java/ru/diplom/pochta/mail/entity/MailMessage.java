package ru.diplom.pochta.mail.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

@Entity
@Table(name = "mail_messages")
public class MailMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String sender;

    @Column(nullable = false)
    private String recipient;

    @Column(nullable = false)
    private String subject;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String body;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean bodyCompressed = false;

    @Column(nullable = false)
    private OffsetDateTime createdAt;

    @Column(nullable = false)
    private String status;

    @Column(nullable = false)
    private Long sizeBytes = 0L;

    @Column(nullable = false)
    private String priority = "NORMAL";

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean deliveryReceiptRequested = false;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean readReceiptRequested = false;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean replyRequired = false;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean pgpSigned = false;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean pgpEncrypted = false;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean retentionArchived = false;

    private OffsetDateTime retentionArchivedAt;

    private OffsetDateTime deliveredAt;

    private OffsetDateTime readAt;

    @Column(columnDefinition = "TEXT")
    private String attachmentIdsJson;

    @Column(columnDefinition = "TEXT")
    private String cc;

    @Column(columnDefinition = "TEXT")
    private String bcc;

    private Long replyToMessageId;

    private Long forwardOfMessageId;

    public Long getId() {
        return id;
    }

    public String getSender() {
        return sender;
    }

    public void setSender(String sender) {
        this.sender = sender;
    }

    public String getRecipient() {
        return recipient;
    }

    public void setRecipient(String recipient) {
        this.recipient = recipient;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body;
    }

    public boolean isBodyCompressed() {
        return bodyCompressed;
    }

    public void setBodyCompressed(boolean bodyCompressed) {
        this.bodyCompressed = bodyCompressed;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Long getSizeBytes() {
        return sizeBytes;
    }

    public void setSizeBytes(Long sizeBytes) {
        this.sizeBytes = sizeBytes;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    public boolean isDeliveryReceiptRequested() {
        return deliveryReceiptRequested;
    }

    public void setDeliveryReceiptRequested(boolean deliveryReceiptRequested) {
        this.deliveryReceiptRequested = deliveryReceiptRequested;
    }

    public boolean isReadReceiptRequested() {
        return readReceiptRequested;
    }

    public void setReadReceiptRequested(boolean readReceiptRequested) {
        this.readReceiptRequested = readReceiptRequested;
    }

    public boolean isReplyRequired() {
        return replyRequired;
    }

    public void setReplyRequired(boolean replyRequired) {
        this.replyRequired = replyRequired;
    }

    public boolean isPgpSigned() {
        return pgpSigned;
    }

    public void setPgpSigned(boolean pgpSigned) {
        this.pgpSigned = pgpSigned;
    }

    public boolean isPgpEncrypted() {
        return pgpEncrypted;
    }

    public void setPgpEncrypted(boolean pgpEncrypted) {
        this.pgpEncrypted = pgpEncrypted;
    }

    public boolean isRetentionArchived() {
        return retentionArchived;
    }

    public void setRetentionArchived(boolean retentionArchived) {
        this.retentionArchived = retentionArchived;
    }

    public OffsetDateTime getRetentionArchivedAt() {
        return retentionArchivedAt;
    }

    public void setRetentionArchivedAt(OffsetDateTime retentionArchivedAt) {
        this.retentionArchivedAt = retentionArchivedAt;
    }

    public OffsetDateTime getDeliveredAt() {
        return deliveredAt;
    }

    public void setDeliveredAt(OffsetDateTime deliveredAt) {
        this.deliveredAt = deliveredAt;
    }

    public OffsetDateTime getReadAt() {
        return readAt;
    }

    public void setReadAt(OffsetDateTime readAt) {
        this.readAt = readAt;
    }

    public String getAttachmentIdsJson() {
        return attachmentIdsJson;
    }

    public void setAttachmentIdsJson(String attachmentIdsJson) {
        this.attachmentIdsJson = attachmentIdsJson;
    }

    public String getCc() {
        return cc;
    }

    public void setCc(String cc) {
        this.cc = cc;
    }

    public String getBcc() {
        return bcc;
    }

    public void setBcc(String bcc) {
        this.bcc = bcc;
    }

    public Long getReplyToMessageId() {
        return replyToMessageId;
    }

    public void setReplyToMessageId(Long replyToMessageId) {
        this.replyToMessageId = replyToMessageId;
    }

    public Long getForwardOfMessageId() {
        return forwardOfMessageId;
    }

    public void setForwardOfMessageId(Long forwardOfMessageId) {
        this.forwardOfMessageId = forwardOfMessageId;
    }
}
