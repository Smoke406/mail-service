package ru.diplom.pochta.mail.controller;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.diplom.pochta.mail.dto.MailMessageResponse;
import ru.diplom.pochta.mail.dto.MailStatusEvent;
import ru.diplom.pochta.mail.dto.ImapImportRequest;
import ru.diplom.pochta.mail.dto.ImapToImapMigrationRequest;
import ru.diplom.pochta.mail.dto.MailboxAccessRequest;
import ru.diplom.pochta.mail.dto.MailboxAccessResponse;
import ru.diplom.pochta.mail.dto.MailboxExportResponse;
import ru.diplom.pochta.mail.dto.MailboxGroupMemberRequest;
import ru.diplom.pochta.mail.dto.MailboxGroupRequest;
import ru.diplom.pochta.mail.dto.MailboxGroupResponse;
import ru.diplom.pochta.mail.dto.MailboxImportRequest;
import ru.diplom.pochta.mail.dto.MailboxMigrationRequest;
import ru.diplom.pochta.mail.dto.MailboxMigrationJobResponse;
import ru.diplom.pochta.mail.dto.MailboxMigrationResponse;
import ru.diplom.pochta.mail.dto.MailboxPolicyResponse;
import ru.diplom.pochta.mail.dto.MailboxQuotaResponse;
import ru.diplom.pochta.mail.dto.MailboxQuotaUpdateRequest;
import ru.diplom.pochta.mail.dto.MailboxRetentionPolicyResponse;
import ru.diplom.pochta.mail.dto.MailboxRetentionPolicyUpdateRequest;
import ru.diplom.pochta.mail.dto.MailboxRetentionDryRunResponse;
import ru.diplom.pochta.mail.dto.MailTransportHopResponse;
import ru.diplom.pochta.mail.dto.MailboxRobotSettingsRequest;
import ru.diplom.pochta.mail.dto.MailboxRobotSettingsResponse;
import ru.diplom.pochta.mail.dto.MailboxUiStateRequest;
import ru.diplom.pochta.mail.dto.MailboxUiStateResponse;
import ru.diplom.pochta.mail.dto.LinkedMailboxAccountRequest;
import ru.diplom.pochta.mail.dto.LinkedMailboxAccountResponse;
import ru.diplom.pochta.mail.dto.ScheduledMailRequest;
import ru.diplom.pochta.mail.dto.ScheduledMailResponse;
import ru.diplom.pochta.mail.dto.SharedMailboxResponse;
import ru.diplom.pochta.mail.dto.SendMailRequest;
import ru.diplom.pochta.mail.service.MailService;

@RestController
@RequestMapping("/api/mails")
public class MailController {

    private final MailService mailService;

    public MailController(MailService mailService) {
        this.mailService = mailService;
    }

    @PostMapping
    public ResponseEntity<List<MailMessageResponse>> send(@RequestBody @Valid SendMailRequest request) {
        return ResponseEntity.ok(mailService.send(request));
    }

    @GetMapping("/inbox/{recipient}")
    public ResponseEntity<List<MailMessageResponse>> inbox(
            @PathVariable("recipient") String recipient,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.inbox(recipient, actor));
    }

    @GetMapping("/outbox/{sender}")
    public ResponseEntity<List<MailMessageResponse>> outbox(
            @PathVariable("sender") String sender,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.outbox(sender, actor));
    }

    @GetMapping("/drafts/{sender}")
    public ResponseEntity<List<MailMessageResponse>> drafts(
            @PathVariable("sender") String sender,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.drafts(sender, actor));
    }

    @GetMapping("/status/{sender}")
    public ResponseEntity<List<MailStatusEvent>> statusFeed(
            @PathVariable("sender") String sender,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.statusFeed(sender, actor));
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<MailMessageResponse> markRead(
            @PathVariable("id") Long id,
            @RequestParam(value = "recipient") String recipient,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.markRead(id, recipient, actor));
    }

    @GetMapping("/transport/{mailId}")
    public ResponseEntity<List<MailTransportHopResponse>> transportTrace(
            @PathVariable("mailId") Long mailId,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.transportTrace(mailId, actor));
    }

    @PostMapping("/access")
    public ResponseEntity<MailboxAccessResponse> grantAccess(
            @RequestBody @Valid MailboxAccessRequest request,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.grantAccess(request, actor));
    }

    @GetMapping("/access/{grantee}")
    public ResponseEntity<List<MailboxAccessResponse>> access(@PathVariable("grantee") String grantee) {
        return ResponseEntity.ok(mailService.listAccess(grantee));
    }

    @GetMapping("/shared/{actor}")
    public ResponseEntity<List<SharedMailboxResponse>> sharedMailboxes(@PathVariable("actor") String actor) {
        return ResponseEntity.ok(mailService.sharedMailboxes(actor));
    }

    @GetMapping("/access/by-mailbox/{mailbox}")
    public ResponseEntity<List<MailboxAccessResponse>> accessByMailbox(
            @PathVariable("mailbox") String mailbox,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.listAccessByMailbox(mailbox, actor));
    }

    @GetMapping("/access/evaluate/{mailbox}")
    public ResponseEntity<MailboxPolicyResponse> evaluatePolicy(
            @PathVariable("mailbox") String mailbox,
            @RequestParam(value = "actor") String actor
    ) {
        return ResponseEntity.ok(mailService.evaluatePolicy(mailbox, actor));
    }

    @PostMapping("/access/revoke")
    public ResponseEntity<Void> revokeAccess(
            @RequestParam("mailbox") String mailbox,
            @RequestParam("grantee") String grantee,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        mailService.revokeAccess(mailbox, grantee, actor);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/quota/{mailbox}")
    public ResponseEntity<MailboxQuotaResponse> quota(
            @PathVariable("mailbox") String mailbox,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.quota(mailbox, actor));
    }

    @PostMapping("/quota")
    public ResponseEntity<MailboxQuotaResponse> updateQuota(
            @RequestBody @Valid MailboxQuotaUpdateRequest request,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.updateQuota(request, actor));
    }

    @GetMapping(value = "/retention/{mailbox}", params = "!dryRun")
    public ResponseEntity<MailboxRetentionPolicyResponse> retentionPolicy(
            @PathVariable("mailbox") String mailbox,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.retentionPolicy(mailbox, actor));
    }

    @PostMapping("/retention")
    public ResponseEntity<MailboxRetentionPolicyResponse> updateRetentionPolicy(
            @RequestBody @Valid MailboxRetentionPolicyUpdateRequest request,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.updateRetentionPolicy(request, actor));
    }

    @GetMapping(value = "/retention/{mailbox}", params = "dryRun")
    public ResponseEntity<MailboxRetentionDryRunResponse> retentionDryRun(
            @PathVariable("mailbox") String mailbox,
            @RequestParam("dryRun") boolean dryRun,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        if (!dryRun) {
            throw new IllegalArgumentException("dryRun must be true");
        }
        return ResponseEntity.ok(mailService.retentionDryRun(mailbox, actor));
    }

    @PostMapping("/access/groups")
    public ResponseEntity<MailboxGroupResponse> upsertGroup(
            @RequestBody @Valid MailboxGroupRequest request,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.upsertGroup(request, actor));
    }

    @GetMapping("/access/groups/{mailbox}")
    public ResponseEntity<List<MailboxGroupResponse>> groups(
            @PathVariable("mailbox") String mailbox,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.groups(mailbox, actor));
    }

    @PostMapping("/access/groups/delete")
    public ResponseEntity<Void> deleteGroup(
            @RequestParam("mailbox") String mailbox,
            @RequestParam("groupName") String groupName,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        mailService.deleteGroup(mailbox, groupName, actor);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/access/groups/member")
    public ResponseEntity<MailboxGroupResponse> addGroupMember(
            @RequestBody @Valid MailboxGroupMemberRequest request,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.addGroupMember(request, actor));
    }

    @PostMapping("/access/groups/member/revoke")
    public ResponseEntity<MailboxGroupResponse> revokeGroupMember(
            @RequestParam("mailbox") String mailbox,
            @RequestParam("groupName") String groupName,
            @RequestParam("member") String member,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.revokeGroupMember(mailbox, groupName, member, actor));
    }

    @GetMapping("/export/{mailbox}")
    public ResponseEntity<MailboxExportResponse> exportMailbox(
            @PathVariable("mailbox") String mailbox,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.exportMailbox(mailbox, actor));
    }

    @PostMapping("/import")
    public ResponseEntity<Integer> importMailbox(@RequestBody @Valid MailboxImportRequest request) {
        return ResponseEntity.ok(mailService.importMailbox(request));
    }

    @PostMapping("/migrate")
    public ResponseEntity<MailboxMigrationResponse> migrateMailbox(@RequestBody @Valid MailboxMigrationRequest request) {
        return ResponseEntity.ok(mailService.migrateMailbox(request));
    }

    @PostMapping("/migrate/imap/import")
    public ResponseEntity<MailboxMigrationResponse> importFromImap(@RequestBody @Valid ImapImportRequest request) {
        return ResponseEntity.ok(mailService.importFromImap(request));
    }

    @PostMapping("/migrate/imap/async")
    public ResponseEntity<MailboxMigrationJobResponse> importFromImapAsync(@RequestBody @Valid ImapImportRequest request) {
        return ResponseEntity.ok(mailService.startImapImportMigration(request));
    }

    @PostMapping("/migrate/imap-to-imap/async")
    public ResponseEntity<MailboxMigrationJobResponse> migrateImapToImapAsync(@RequestBody @Valid ImapToImapMigrationRequest request) {
        return ResponseEntity.ok(mailService.startImapToImapMigration(request));
    }

    @PostMapping("/migrate/async")
    public ResponseEntity<MailboxMigrationJobResponse> startMigration(@RequestBody @Valid MailboxMigrationRequest request) {
        return ResponseEntity.ok(mailService.startMigration(request));
    }

    @GetMapping("/migrate/jobs/{id}")
    public ResponseEntity<MailboxMigrationJobResponse> migrationJob(
            @PathVariable("id") Long id,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.migrationJob(id, actor));
    }

    @PostMapping("/schedule")
    public ResponseEntity<ScheduledMailResponse> schedule(@RequestBody @Valid ScheduledMailRequest request) {
        return ResponseEntity.ok(mailService.schedule(request));
    }

    @GetMapping("/schedule/{sender}")
    public ResponseEntity<List<ScheduledMailResponse>> schedules(
            @PathVariable("sender") String sender,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.schedules(sender, actor));
    }

    @GetMapping("/robots/{mailbox}")
    public ResponseEntity<MailboxRobotSettingsResponse> robotSettings(
            @PathVariable("mailbox") String mailbox,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.robotSettings(mailbox, actor));
    }

    @PostMapping("/robots")
    public ResponseEntity<MailboxRobotSettingsResponse> upsertRobotSettings(
            @RequestBody @Valid MailboxRobotSettingsRequest request,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.upsertRobotSettings(request, actor));
    }

    @GetMapping("/ui-state/{mailbox}")
    public ResponseEntity<MailboxUiStateResponse> uiState(
            @PathVariable("mailbox") String mailbox,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.uiState(mailbox, actor));
    }

    @PostMapping("/ui-state")
    public ResponseEntity<MailboxUiStateResponse> upsertUiState(
            @RequestBody @Valid MailboxUiStateRequest request,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.upsertUiState(request, actor));
    }

    @GetMapping("/linked-accounts/{mailbox}")
    public ResponseEntity<List<LinkedMailboxAccountResponse>> linkedAccounts(
            @PathVariable("mailbox") String mailbox,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.linkedAccounts(mailbox, actor));
    }

    @PostMapping("/linked-accounts")
    public ResponseEntity<LinkedMailboxAccountResponse> upsertLinkedAccount(
            @RequestBody @Valid LinkedMailboxAccountRequest request,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        return ResponseEntity.ok(mailService.upsertLinkedAccount(request, actor));
    }

    @PostMapping("/linked-accounts/{mailbox}/sync/{id}")
    public ResponseEntity<LinkedMailboxAccountResponse> syncLinkedAccount(
            @PathVariable("mailbox") String mailbox,
            @PathVariable("id") Long id,
            @RequestParam(value = "actor", required = false) String actor,
            @RequestParam(value = "limit", required = false) Integer limit
    ) {
        return ResponseEntity.ok(mailService.syncLinkedAccount(id, mailbox, actor, limit));
    }

    @PostMapping("/linked-accounts/{mailbox}/delete/{id}")
    public ResponseEntity<Void> deleteLinkedAccount(
            @PathVariable("mailbox") String mailbox,
            @PathVariable("id") Long id,
            @RequestParam(value = "actor", required = false) String actor
    ) {
        mailService.deleteLinkedAccount(id, mailbox, actor);
        return ResponseEntity.ok().build();
    }
}
