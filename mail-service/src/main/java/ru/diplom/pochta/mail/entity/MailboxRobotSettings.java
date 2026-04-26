package ru.diplom.pochta.mail.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "mailbox_robot_settings")
public class MailboxRobotSettings {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String mailbox;

    @Column(nullable = false)
    private boolean spamFilterEnabled;

    @Column(nullable = false)
    private boolean autoReplyEnabled;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String autoReplyText;

    @Column(nullable = false)
    private boolean folderRulesEnabled;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String folderRulesJson;

    @Column(nullable = false)
    private boolean priorityRulesEnabled;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String priorityRulesJson;

    public Long getId() {
        return id;
    }

    public String getMailbox() {
        return mailbox;
    }

    public void setMailbox(String mailbox) {
        this.mailbox = mailbox;
    }

    public boolean isSpamFilterEnabled() {
        return spamFilterEnabled;
    }

    public void setSpamFilterEnabled(boolean spamFilterEnabled) {
        this.spamFilterEnabled = spamFilterEnabled;
    }

    public boolean isAutoReplyEnabled() {
        return autoReplyEnabled;
    }

    public void setAutoReplyEnabled(boolean autoReplyEnabled) {
        this.autoReplyEnabled = autoReplyEnabled;
    }

    public String getAutoReplyText() {
        return autoReplyText;
    }

    public void setAutoReplyText(String autoReplyText) {
        this.autoReplyText = autoReplyText;
    }

    public boolean isFolderRulesEnabled() {
        return folderRulesEnabled;
    }

    public void setFolderRulesEnabled(boolean folderRulesEnabled) {
        this.folderRulesEnabled = folderRulesEnabled;
    }

    public String getFolderRulesJson() {
        return folderRulesJson;
    }

    public void setFolderRulesJson(String folderRulesJson) {
        this.folderRulesJson = folderRulesJson;
    }

    public boolean isPriorityRulesEnabled() {
        return priorityRulesEnabled;
    }

    public void setPriorityRulesEnabled(boolean priorityRulesEnabled) {
        this.priorityRulesEnabled = priorityRulesEnabled;
    }

    public String getPriorityRulesJson() {
        return priorityRulesJson;
    }

    public void setPriorityRulesJson(String priorityRulesJson) {
        this.priorityRulesJson = priorityRulesJson;
    }
}
