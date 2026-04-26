package ru.diplom.pochta.mail.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "mailbox_ui_state")
public class MailboxUiState {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String actor;

    @Column(nullable = false)
    private String mailbox;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String customFoldersJson;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String messageMetaJson;

    public Long getId() {
        return id;
    }

    public String getActor() {
        return actor;
    }

    public void setActor(String actor) {
        this.actor = actor;
    }

    public String getMailbox() {
        return mailbox;
    }

    public void setMailbox(String mailbox) {
        this.mailbox = mailbox;
    }

    public String getCustomFoldersJson() {
        return customFoldersJson;
    }

    public void setCustomFoldersJson(String customFoldersJson) {
        this.customFoldersJson = customFoldersJson;
    }

    public String getMessageMetaJson() {
        return messageMetaJson;
    }

    public void setMessageMetaJson(String messageMetaJson) {
        this.messageMetaJson = messageMetaJson;
    }
}
