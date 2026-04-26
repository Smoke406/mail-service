package ru.diplom.pochta.mail.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

@Entity
@Table(name = "mailbox_access")
public class MailboxAccess {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String mailbox;

    @Column(nullable = false)
    private String grantee;

    @Column(nullable = false)
    private boolean canRead;

    @Column(nullable = false)
    private boolean canSend;

    @Column(nullable = false)
    private boolean canAdmin;

    @Column(nullable = false, length = 32)
    private String accessRole;

    private Long quotaMessages;

    private Long quotaBytes;

    private Integer retentionArchiveAfterDays;

    private Integer retentionPurgeAfterDays;

    private OffsetDateTime retentionLastRunAt;

    private Long retentionLastArchivedCount;

    private Long retentionLastPurgedCount;

    public Long getId() {
        return id;
    }

    public String getMailbox() {
        return mailbox;
    }

    public void setMailbox(String mailbox) {
        this.mailbox = mailbox;
    }

    public String getGrantee() {
        return grantee;
    }

    public void setGrantee(String grantee) {
        this.grantee = grantee;
    }

    public boolean isCanRead() {
        return canRead;
    }

    public void setCanRead(boolean canRead) {
        this.canRead = canRead;
    }

    public boolean isCanSend() {
        return canSend;
    }

    public void setCanSend(boolean canSend) {
        this.canSend = canSend;
    }

    public boolean isCanAdmin() {
        return canAdmin;
    }

    public void setCanAdmin(boolean canAdmin) {
        this.canAdmin = canAdmin;
    }

    public String getAccessRole() {
        return accessRole;
    }

    public void setAccessRole(String accessRole) {
        this.accessRole = accessRole;
    }

    public Long getQuotaMessages() {
        return quotaMessages;
    }

    public void setQuotaMessages(Long quotaMessages) {
        this.quotaMessages = quotaMessages;
    }

    public Long getQuotaBytes() {
        return quotaBytes;
    }

    public void setQuotaBytes(Long quotaBytes) {
        this.quotaBytes = quotaBytes;
    }

    public Integer getRetentionArchiveAfterDays() {
        return retentionArchiveAfterDays;
    }

    public void setRetentionArchiveAfterDays(Integer retentionArchiveAfterDays) {
        this.retentionArchiveAfterDays = retentionArchiveAfterDays;
    }

    public Integer getRetentionPurgeAfterDays() {
        return retentionPurgeAfterDays;
    }

    public void setRetentionPurgeAfterDays(Integer retentionPurgeAfterDays) {
        this.retentionPurgeAfterDays = retentionPurgeAfterDays;
    }

    public OffsetDateTime getRetentionLastRunAt() {
        return retentionLastRunAt;
    }

    public void setRetentionLastRunAt(OffsetDateTime retentionLastRunAt) {
        this.retentionLastRunAt = retentionLastRunAt;
    }

    public Long getRetentionLastArchivedCount() {
        return retentionLastArchivedCount;
    }

    public void setRetentionLastArchivedCount(Long retentionLastArchivedCount) {
        this.retentionLastArchivedCount = retentionLastArchivedCount;
    }

    public Long getRetentionLastPurgedCount() {
        return retentionLastPurgedCount;
    }

    public void setRetentionLastPurgedCount(Long retentionLastPurgedCount) {
        this.retentionLastPurgedCount = retentionLastPurgedCount;
    }
}
