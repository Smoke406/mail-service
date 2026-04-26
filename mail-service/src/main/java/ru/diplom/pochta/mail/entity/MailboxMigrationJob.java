package ru.diplom.pochta.mail.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;

@Entity
@Table(name = "mailbox_migration_jobs")
public class MailboxMigrationJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String actor;

    @Column(nullable = false)
    private String sourceMailbox;

    @Column(nullable = false)
    private String targetMailbox;

    @Column(nullable = false)
    private String status;

    @Column(nullable = false)
    private String jobType;

    private String currentStep;

    private Integer processedCount;

    private Integer totalCount;

    @Column(length = 12000)
    private String sourceConfigJson;

    @Column(nullable = false)
    private OffsetDateTime createdAt;

    private OffsetDateTime startedAt;

    private OffsetDateTime finishedAt;

    private Integer importedCount;

    private String errorMessage;

    @Column(nullable = false)
    private Integer attemptCount;

    @Column(nullable = false)
    private Integer maxAttempts;

    private OffsetDateTime nextRunAt;

    private OffsetDateTime lastAttemptAt;

    private String lastErrorStep;

    @Column(length = 12000)
    private String lastErrorDetails;

    @Column(length = 12000)
    private String diagnosticsJson;

    public Long getId() {
        return id;
    }

    public String getActor() {
        return actor;
    }

    public void setActor(String actor) {
        this.actor = actor;
    }

    public String getSourceMailbox() {
        return sourceMailbox;
    }

    public void setSourceMailbox(String sourceMailbox) {
        this.sourceMailbox = sourceMailbox;
    }

    public String getTargetMailbox() {
        return targetMailbox;
    }

    public void setTargetMailbox(String targetMailbox) {
        this.targetMailbox = targetMailbox;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getJobType() {
        return jobType;
    }

    public void setJobType(String jobType) {
        this.jobType = jobType;
    }

    public String getCurrentStep() {
        return currentStep;
    }

    public void setCurrentStep(String currentStep) {
        this.currentStep = currentStep;
    }

    public Integer getProcessedCount() {
        return processedCount;
    }

    public void setProcessedCount(Integer processedCount) {
        this.processedCount = processedCount;
    }

    public Integer getTotalCount() {
        return totalCount;
    }

    public void setTotalCount(Integer totalCount) {
        this.totalCount = totalCount;
    }

    public String getSourceConfigJson() {
        return sourceConfigJson;
    }

    public void setSourceConfigJson(String sourceConfigJson) {
        this.sourceConfigJson = sourceConfigJson;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public OffsetDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(OffsetDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public OffsetDateTime getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(OffsetDateTime finishedAt) {
        this.finishedAt = finishedAt;
    }

    public Integer getImportedCount() {
        return importedCount;
    }

    public void setImportedCount(Integer importedCount) {
        this.importedCount = importedCount;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public Integer getAttemptCount() {
        return attemptCount;
    }

    public void setAttemptCount(Integer attemptCount) {
        this.attemptCount = attemptCount;
    }

    public Integer getMaxAttempts() {
        return maxAttempts;
    }

    public void setMaxAttempts(Integer maxAttempts) {
        this.maxAttempts = maxAttempts;
    }

    public OffsetDateTime getNextRunAt() {
        return nextRunAt;
    }

    public void setNextRunAt(OffsetDateTime nextRunAt) {
        this.nextRunAt = nextRunAt;
    }

    public OffsetDateTime getLastAttemptAt() {
        return lastAttemptAt;
    }

    public void setLastAttemptAt(OffsetDateTime lastAttemptAt) {
        this.lastAttemptAt = lastAttemptAt;
    }

    public String getLastErrorStep() {
        return lastErrorStep;
    }

    public void setLastErrorStep(String lastErrorStep) {
        this.lastErrorStep = lastErrorStep;
    }

    public String getLastErrorDetails() {
        return lastErrorDetails;
    }

    public void setLastErrorDetails(String lastErrorDetails) {
        this.lastErrorDetails = lastErrorDetails;
    }

    public String getDiagnosticsJson() {
        return diagnosticsJson;
    }

    public void setDiagnosticsJson(String diagnosticsJson) {
        this.diagnosticsJson = diagnosticsJson;
    }
}
