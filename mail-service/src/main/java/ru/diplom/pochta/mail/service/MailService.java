package ru.diplom.pochta.mail.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.diplom.pochta.mail.config.RabbitConfig;
import ru.diplom.pochta.mail.dto.MailMessageResponse;
import ru.diplom.pochta.mail.dto.MailSentEvent;
import ru.diplom.pochta.mail.dto.MailStatusEvent;
import ru.diplom.pochta.mail.dto.ImapImportRequest;
import ru.diplom.pochta.mail.dto.ImapToImapMigrationRequest;
import ru.diplom.pochta.mail.dto.MailboxAccessRequest;
import ru.diplom.pochta.mail.dto.MailboxAccessResponse;
import ru.diplom.pochta.mail.dto.MailboxExportResponse;
import ru.diplom.pochta.mail.dto.MailboxGroupMemberRequest;
import ru.diplom.pochta.mail.dto.MailboxGroupRequest;
import ru.diplom.pochta.mail.dto.MailboxGroupResponse;
import ru.diplom.pochta.mail.dto.MailboxImportMessage;
import ru.diplom.pochta.mail.dto.MailboxImportRequest;
import ru.diplom.pochta.mail.dto.MailboxMigrationJobResponse;
import ru.diplom.pochta.mail.dto.MailboxMigrationRequest;
import ru.diplom.pochta.mail.dto.MailboxMigrationResponse;
import ru.diplom.pochta.mail.dto.MailboxPolicyResponse;
import ru.diplom.pochta.mail.dto.MailboxQuotaResponse;
import ru.diplom.pochta.mail.dto.MailboxQuotaUpdateRequest;
import ru.diplom.pochta.mail.dto.MailboxRetentionPolicyResponse;
import ru.diplom.pochta.mail.dto.MailboxRetentionPolicyUpdateRequest;
import ru.diplom.pochta.mail.dto.MailboxRetentionDryRunResponse;
import ru.diplom.pochta.mail.dto.SharedMailboxResponse;
import ru.diplom.pochta.mail.dto.MailboxRobotSettingsRequest;
import ru.diplom.pochta.mail.dto.MailboxRobotSettingsResponse;
import ru.diplom.pochta.mail.dto.MailboxUiMessageMetaDto;
import ru.diplom.pochta.mail.dto.MailboxUiStateRequest;
import ru.diplom.pochta.mail.dto.MailboxUiStateResponse;
import ru.diplom.pochta.mail.dto.LinkedMailboxAccountRequest;
import ru.diplom.pochta.mail.dto.LinkedMailboxAccountResponse;
import ru.diplom.pochta.mail.dto.MailTransportHopResponse;
import ru.diplom.pochta.mail.dto.ScheduledMailRequest;
import ru.diplom.pochta.mail.dto.ScheduledMailResponse;
import ru.diplom.pochta.mail.dto.SendMailRequest;
import ru.diplom.pochta.mail.entity.MailAutoReplyLog;
import ru.diplom.pochta.mail.entity.MailboxMigrationJob;
import ru.diplom.pochta.mail.entity.MailboxGroup;
import ru.diplom.pochta.mail.entity.MailboxGroupMember;
import ru.diplom.pochta.mail.entity.MailboxLinkedAccount;
import ru.diplom.pochta.mail.entity.MailboxLinkedMessageRef;
import ru.diplom.pochta.mail.entity.MailboxRobotSettings;
import ru.diplom.pochta.mail.entity.MailboxUiState;
import ru.diplom.pochta.mail.entity.MailMessage;
import ru.diplom.pochta.mail.entity.MailStatusNotification;
import ru.diplom.pochta.mail.entity.MailTransportHop;
import ru.diplom.pochta.mail.entity.MailboxAccess;
import ru.diplom.pochta.mail.entity.ScheduledMail;
import ru.diplom.pochta.mail.repository.MailAutoReplyLogRepository;
import ru.diplom.pochta.mail.repository.MailboxMigrationJobRepository;
import ru.diplom.pochta.mail.repository.MailboxGroupRepository;
import ru.diplom.pochta.mail.repository.MailboxGroupMemberRepository;
import ru.diplom.pochta.mail.repository.MailboxLinkedAccountRepository;
import ru.diplom.pochta.mail.repository.MailboxLinkedMessageRefRepository;
import ru.diplom.pochta.mail.repository.MailboxRobotSettingsRepository;
import ru.diplom.pochta.mail.repository.MailboxUiStateRepository;
import ru.diplom.pochta.mail.repository.MailMessageRepository;
import ru.diplom.pochta.mail.repository.MailStatusNotificationRepository;
import ru.diplom.pochta.mail.repository.MailTransportHopRepository;
import ru.diplom.pochta.mail.repository.MailboxAccessRepository;
import ru.diplom.pochta.mail.repository.ScheduledMailRepository;

@Service
public class MailService {
    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private static final int COMPRESS_THRESHOLD_BYTES = 512;
    private static final String ACCESS_ROLE_CUSTOM = "CUSTOM";
    private static final String ACCESS_ROLE_VIEWER = "VIEWER";
    private static final String ACCESS_ROLE_SENDER = "SENDER";
    private static final String ACCESS_ROLE_MANAGER = "MANAGER";
    private static final List<String> MIGRATION_JOB_RUNNABLE_STATUSES = List.of("PENDING");
    private static final int MIGRATION_JOB_MAX_ATTEMPTS = 3;
    private static final long MIGRATION_JOB_RETRY_BASE_SECONDS = 8;
    private static final int MIGRATION_DIAGNOSTICS_MAX_ITEMS = 80;
    private static final int MIGRATION_DIAGNOSTICS_MAX_TEXT = 900;
    private static final String JOB_TYPE_MAILBOX_COPY = "MAILBOX_COPY";
    private static final String JOB_TYPE_IMAP_IMPORT = "IMAP_IMPORT";
    private static final String JOB_TYPE_IMAP_TO_IMAP = "IMAP_TO_IMAP";
    private static final int LINKED_ACCOUNT_DEFAULT_SYNC_LIMIT = 200;
    private static final int LINKED_ACCOUNT_DEFAULT_SYNC_INTERVAL_MINUTES = 10;
    private static final String MESSAGE_STATUS_ROUTING = "ROUTING";
    private static final String MESSAGE_STATUS_DELIVERED = "DELIVERED";
    private static final String MESSAGE_STATUS_FAILED = "FAILED";
    private static final String HOP_STATUS_PENDING = "PENDING";
    private static final String HOP_STATUS_IN_PROGRESS = "IN_PROGRESS";
    private static final String HOP_STATUS_DONE = "DONE";
    private static final String HOP_STATUS_RETRY = "RETRY";
    private static final String HOP_STATUS_FAILED = "FAILED";
    private static final int TRANSPORT_HOP_MAX_ATTEMPTS = 3;
    private static final long TRANSPORT_HOP_RETRY_BASE_SECONDS = 4;
    private static final List<String> TRANSPORT_HOP_RUNNABLE_STATUSES = List.of(HOP_STATUS_PENDING, HOP_STATUS_RETRY);
    private static final List<String> RETENTION_ARCHIVE_EXCLUDED_STATUSES = List.of("DRAFT");

    private final MailMessageRepository mailMessageRepository;
    private final MailTransportHopRepository mailTransportHopRepository;
    private final MailboxAccessRepository mailboxAccessRepository;
    private final MailboxMigrationJobRepository mailboxMigrationJobRepository;
    private final MailboxGroupRepository mailboxGroupRepository;
    private final MailboxGroupMemberRepository mailboxGroupMemberRepository;
    private final MailboxLinkedAccountRepository mailboxLinkedAccountRepository;
    private final MailboxLinkedMessageRefRepository mailboxLinkedMessageRefRepository;
    private final MailboxRobotSettingsRepository mailboxRobotSettingsRepository;
    private final MailboxUiStateRepository mailboxUiStateRepository;
    private final MailAutoReplyLogRepository mailAutoReplyLogRepository;
    private final ScheduledMailRepository scheduledMailRepository;
    private final MailStatusNotificationRepository mailStatusNotificationRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final OpenPgpLiteService openPgpLiteService;
    private final OutboundRelayService outboundRelayService;
    private final LinkedAccountSecretService linkedAccountSecretService;

    public MailService(
            MailMessageRepository mailMessageRepository,
            MailTransportHopRepository mailTransportHopRepository,
            MailboxAccessRepository mailboxAccessRepository,
            MailboxMigrationJobRepository mailboxMigrationJobRepository,
            MailboxGroupRepository mailboxGroupRepository,
            MailboxGroupMemberRepository mailboxGroupMemberRepository,
            MailboxLinkedAccountRepository mailboxLinkedAccountRepository,
            MailboxLinkedMessageRefRepository mailboxLinkedMessageRefRepository,
            MailboxRobotSettingsRepository mailboxRobotSettingsRepository,
            MailboxUiStateRepository mailboxUiStateRepository,
            MailAutoReplyLogRepository mailAutoReplyLogRepository,
            ScheduledMailRepository scheduledMailRepository,
            MailStatusNotificationRepository mailStatusNotificationRepository,
            RabbitTemplate rabbitTemplate,
            ObjectMapper objectMapper,
            OpenPgpLiteService openPgpLiteService,
            OutboundRelayService outboundRelayService,
            LinkedAccountSecretService linkedAccountSecretService
    ) {
        this.mailMessageRepository = mailMessageRepository;
        this.mailTransportHopRepository = mailTransportHopRepository;
        this.mailboxAccessRepository = mailboxAccessRepository;
        this.mailboxMigrationJobRepository = mailboxMigrationJobRepository;
        this.mailboxGroupRepository = mailboxGroupRepository;
        this.mailboxGroupMemberRepository = mailboxGroupMemberRepository;
        this.mailboxLinkedAccountRepository = mailboxLinkedAccountRepository;
        this.mailboxLinkedMessageRefRepository = mailboxLinkedMessageRefRepository;
        this.mailboxRobotSettingsRepository = mailboxRobotSettingsRepository;
        this.mailboxUiStateRepository = mailboxUiStateRepository;
        this.mailAutoReplyLogRepository = mailAutoReplyLogRepository;
        this.scheduledMailRepository = scheduledMailRepository;
        this.mailStatusNotificationRepository = mailStatusNotificationRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
        this.openPgpLiteService = openPgpLiteService;
        this.outboundRelayService = outboundRelayService;
        this.linkedAccountSecretService = linkedAccountSecretService;
    }

    @Transactional
    public List<MailMessageResponse> send(SendMailRequest request) {
        String senderMailbox = normalizeMailbox(request.sender());
        String actor = normalizeActor(request.actor(), senderMailbox);
        ensureCanSend(actor, senderMailbox);

        if (request.saveAsDraft()) {
            MailMessage draft = buildDraft(request, senderMailbox);
            return List.of(toResponse(mailMessageRepository.save(draft)));
        }

        List<String> recipients = mergeRecipients(senderMailbox, request.recipient(), request.cc(), request.bcc());
        if (recipients.isEmpty()) {
            throw new IllegalArgumentException("Recipient list is empty");
        }

        long estimatedSize = estimateMessageSize(request.subject(), request.body());
        List<MailMessageResponse> sent = new ArrayList<>();

        for (String recipient : recipients) {
            ensureWithinQuota(recipient, estimatedSize);

            MailMessage message = new MailMessage();
            message.setSender(senderMailbox);
            message.setRecipient(recipient);
            message.setCc(normalizeAddressList(senderMailbox, request.cc()));
            message.setBcc(normalizeAddressList(senderMailbox, request.bcc()));
            message.setSubject(request.subject());

            String preparedBody = request.body();
            if (request.pgpSignRequested()) {
                preparedBody = openPgpLiteService.sign(preparedBody, senderMailbox);
            }
            if (request.pgpEncryptRequested()) {
                preparedBody = openPgpLiteService.encrypt(preparedBody, recipient);
            }

            PreparedBody bodyPayload = maybeCompressBody(preparedBody);
            message.setBody(bodyPayload.payload());
            message.setBodyCompressed(bodyPayload.compressed());

            message.setStatus("SENT");
            message.setPriority(normalizePriority(request.priority()));
            message.setDeliveryReceiptRequested(request.deliveryReceiptRequested());
            message.setReadReceiptRequested(request.readReceiptRequested());
            message.setReplyRequired(request.replyRequired());
            message.setPgpSigned(request.pgpSignRequested());
            message.setPgpEncrypted(request.pgpEncryptRequested());
            message.setCreatedAt(OffsetDateTime.now());
            message.setDeliveredAt(OffsetDateTime.now());
            message.setSizeBytes(estimateMessageSize(request.subject(), preparedBody));
            message.setAttachmentIdsJson(serializeAttachmentIds(request.attachmentIds()));
            message.setReplyToMessageId(request.replyToMessageId());
            message.setForwardOfMessageId(request.forwardOfMessageId());

            List<String> robotStatuses = applyRecipientRobots(message);
            MailMessage saved = mailMessageRepository.save(message);
            sent.add(toResponse(saved));

            rabbitTemplate.convertAndSend(
                    RabbitConfig.MAIL_EXCHANGE,
                    RabbitConfig.MAIL_SENT_ROUTING_KEY,
                    new MailSentEvent(saved.getId(), saved.getSender(), saved.getRecipient(), saved.getSubject(), saved.getCreatedAt())
            );
            initializeTransportHops(saved, request.transportRoute());
            saved.setStatus(MESSAGE_STATUS_ROUTING);
            saved.setDeliveredAt(null);
            mailMessageRepository.save(saved);
            for (String robotStatus : robotStatuses) {
                publishStatus(saved.getId(), saved.getSender(), saved.getRecipient(), robotStatus, OffsetDateTime.now());
            }
            publishStatus(saved.getId(), saved.getSender(), saved.getRecipient(), MESSAGE_STATUS_ROUTING, OffsetDateTime.now());
        }

        return sent;
    }

    public List<MailMessageResponse> inbox(String recipient, String actor) {
        String mailbox = normalizeMailbox(recipient);
        String effectiveActor = normalizeActor(actor, mailbox);
        ensureCanRead(effectiveActor, mailbox);
        return mailMessageRepository.findByRecipientAndStatusNotOrderByCreatedAtDesc(mailbox, "DRAFT")
                .stream()
                .filter(message -> !message.isRetentionArchived())
                .map(this::toResponse)
                .toList();
    }

    public List<MailMessageResponse> outbox(String sender, String actor) {
        String mailbox = normalizeMailbox(sender);
        String effectiveActor = normalizeActor(actor, mailbox);
        ensureCanRead(effectiveActor, mailbox);
        return mailMessageRepository.findBySenderAndStatusNotOrderByCreatedAtDesc(mailbox, "DRAFT")
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public List<MailMessageResponse> drafts(String sender, String actor) {
        String mailbox = normalizeMailbox(sender);
        String effectiveActor = normalizeActor(actor, mailbox);
        ensureCanRead(effectiveActor, mailbox);
        return mailMessageRepository.findBySenderAndStatusOrderByCreatedAtDesc(mailbox, "DRAFT")
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public List<MailStatusEvent> statusFeed(String sender, String actor) {
        String mailbox = normalizeMailbox(sender);
        String effectiveActor = normalizeActor(actor, mailbox);
        ensureCanRead(effectiveActor, mailbox);

        return mailStatusNotificationRepository.findBySenderOrderByHappenedAtDesc(mailbox).stream()
                .map(item -> new MailStatusEvent(
                        item.getMailId(),
                        item.getSender(),
                        item.getRecipient(),
                        item.getStatus(),
                        item.getHappenedAt()
                ))
                .toList();
    }

    @Transactional
    public MailMessageResponse markRead(Long messageId, String recipient, String actor) {
        String mailbox = normalizeMailbox(recipient);
        String effectiveActor = normalizeActor(actor, mailbox);
        ensureCanRead(effectiveActor, mailbox);

        MailMessage message = mailMessageRepository.findByIdAndRecipient(messageId, mailbox)
                .orElseThrow(() -> new IllegalArgumentException("Message not found"));
        if (message.getReadAt() == null) {
            OffsetDateTime now = OffsetDateTime.now();
            message.setReadAt(now);
            message.setStatus("READ");
            publishStatus(message.getId(), message.getSender(), message.getRecipient(), "READ", now);
            maybeSendStatusReceiptEmail(message, "READ", now);
        }
        return toResponse(mailMessageRepository.save(message));
    }

    public List<MailTransportHopResponse> transportTrace(Long mailId, String actor) {
        MailMessage message = mailMessageRepository.findById(mailId)
                .orElseThrow(() -> new IllegalArgumentException("Message not found"));
        String effectiveActor = normalizeActor(actor, message.getSender());
        if (!canReadMailbox(effectiveActor, message.getSender()) && !canReadMailbox(effectiveActor, message.getRecipient())) {
            throw new IllegalArgumentException("No read permission for transport trace");
        }

        return mailTransportHopRepository.findByMailIdOrderByHopIndexAsc(mailId).stream()
                .map(hop -> new MailTransportHopResponse(
                        hop.getId(),
                        hop.getMailId(),
                        hop.getHopIndex(),
                        hop.getTotalHops(),
                        hop.getNodeName(),
                        hop.getStatus(),
                        hop.getAttempts(),
                        hop.getMaxAttempts(),
                        hop.getNextAttemptAt(),
                        hop.getLastError(),
                        hop.getCreatedAt(),
                        hop.getStartedAt(),
                        hop.getCompletedAt()
                ))
                .toList();
    }

    public MailboxAccessResponse grantAccess(MailboxAccessRequest request, String actor) {
        String mailbox = normalizeMailbox(request.mailbox());
        String grantee = normalizeMailbox(request.grantee());
        String effectiveActor = normalizeActor(actor, mailbox);
        ensureCanAdminMailbox(effectiveActor, mailbox);
        if (mailbox.equalsIgnoreCase(grantee)) {
            throw new IllegalArgumentException("Cannot grant mailbox access to mailbox owner itself");
        }
        if (request.quotaMessages() != null && request.quotaMessages() < 0) {
            throw new IllegalArgumentException("quotaMessages must be >= 0");
        }
        if (request.quotaBytes() != null && request.quotaBytes() < 0) {
            throw new IllegalArgumentException("quotaBytes must be >= 0");
        }

        MailboxAccess access = mailboxAccessRepository.findByMailboxAndGrantee(mailbox, grantee).orElseGet(MailboxAccess::new);
        AccessProfile profile = resolveAccessProfile(request.accessRole(), request.canRead(), request.canSend(), request.canAdmin());
        access.setMailbox(mailbox);
        access.setGrantee(grantee);
        access.setCanRead(profile.canRead());
        access.setCanSend(profile.canSend());
        access.setCanAdmin(profile.canAdmin());
        access.setAccessRole(profile.role());
        access.setQuotaMessages(request.quotaMessages());
        access.setQuotaBytes(request.quotaBytes());
        return toAccessResponse(mailboxAccessRepository.save(access));
    }

    public List<MailboxAccessResponse> listAccess(String grantee) {
        String normalized = normalizeMailbox(grantee);
        return mailboxAccessRepository.findByGrantee(normalized).stream().map(this::toAccessResponse).toList();
    }

    public List<SharedMailboxResponse> sharedMailboxes(String actor) {
        String normalizedActor = normalizeMailbox(actor);
        Set<String> aliases = new HashSet<>();
        aliases.add(normalizedActor);
        aliases.add(localPart(normalizedActor));
        if (!normalizedActor.contains("@")) {
            aliases.add(normalizedActor + "@mail.local");
        }
        aliases.removeIf(v -> v == null || v.isBlank());

        Map<String, SharedMailboxAccumulator> byMailbox = new LinkedHashMap<>();

        for (String alias : aliases) {
            for (MailboxAccess access : mailboxAccessRepository.findByGrantee(alias)) {
                SharedMailboxAccumulator acc = byMailbox.computeIfAbsent(access.getMailbox(), ignored -> new SharedMailboxAccumulator());
                acc.canRead = acc.canRead || access.isCanRead();
                acc.canSend = acc.canSend || access.isCanSend();
                acc.canAdmin = acc.canAdmin || access.isCanAdmin();
                acc.sources.add("ACL:" + alias);
            }
            for (MailboxGroupMember member : mailboxGroupMemberRepository.findByMemberMailbox(alias)) {
                MailboxGroup group = mailboxGroupRepository.findById(member.getGroupId()).orElse(null);
                if (group == null) {
                    continue;
                }
                SharedMailboxAccumulator acc = byMailbox.computeIfAbsent(group.getMailbox(), ignored -> new SharedMailboxAccumulator());
                acc.canRead = acc.canRead || group.isCanRead();
                acc.canSend = acc.canSend || group.isCanSend();
                acc.canAdmin = acc.canAdmin || group.isCanAdmin();
                acc.sources.add("GROUP:" + group.getGroupName());
            }
        }

        byMailbox.remove(normalizedActor);
        return byMailbox.entrySet().stream()
                .map(entry -> new SharedMailboxResponse(
                        entry.getKey(),
                        entry.getValue().canRead,
                        entry.getValue().canSend,
                        entry.getValue().canAdmin,
                        entry.getValue().sources.stream().sorted().toList()
                ))
                .sorted((a, b) -> a.mailbox().compareToIgnoreCase(b.mailbox()))
                .toList();
    }

    @Transactional
    public MailboxGroupResponse upsertGroup(MailboxGroupRequest request, String actor) {
        String mailbox = normalizeMailbox(request.mailbox());
        String effectiveActor = normalizeActor(actor, mailbox);
        ensureCanAdminMailbox(effectiveActor, mailbox);
        String groupName = normalizeGroupName(request.groupName());

        MailboxGroup group = mailboxGroupRepository.findByMailboxAndGroupName(mailbox, groupName)
                .orElseGet(MailboxGroup::new);
        AccessProfile profile = resolveAccessProfile(request.accessRole(), request.canRead(), request.canSend(), request.canAdmin());
        group.setMailbox(mailbox);
        group.setGroupName(groupName);
        group.setCanRead(profile.canRead());
        group.setCanSend(profile.canSend());
        group.setCanAdmin(profile.canAdmin());
        group.setAccessRole(profile.role());
        if (group.getCreatedAt() == null) {
            group.setCreatedAt(OffsetDateTime.now());
        }
        MailboxGroup saved = mailboxGroupRepository.save(group);
        return toGroupResponse(saved);
    }

    public List<MailboxGroupResponse> groups(String mailbox, String actor) {
        String normalizedMailbox = normalizeMailbox(mailbox);
        String effectiveActor = normalizeActor(actor, normalizedMailbox);
        ensureCanAdminMailbox(effectiveActor, normalizedMailbox);
        return mailboxGroupRepository.findByMailboxOrderByGroupNameAsc(normalizedMailbox).stream()
                .map(this::toGroupResponse)
                .toList();
    }

    @Transactional
    public void deleteGroup(String mailbox, String groupName, String actor) {
        String normalizedMailbox = normalizeMailbox(mailbox);
        String effectiveActor = normalizeActor(actor, normalizedMailbox);
        ensureCanAdminMailbox(effectiveActor, normalizedMailbox);
        String normalizedGroup = normalizeGroupName(groupName);

        mailboxGroupRepository.findByMailboxAndGroupName(normalizedMailbox, normalizedGroup).ifPresent(group -> {
            mailboxGroupMemberRepository.deleteByGroupId(group.getId());
            mailboxGroupRepository.delete(group);
        });
    }

    @Transactional
    public MailboxGroupResponse addGroupMember(MailboxGroupMemberRequest request, String actor) {
        String mailbox = normalizeMailbox(request.mailbox());
        String effectiveActor = normalizeActor(actor, mailbox);
        ensureCanAdminMailbox(effectiveActor, mailbox);
        String groupName = normalizeGroupName(request.groupName());
        String member = normalizeMailbox(request.memberMailbox());

        MailboxGroup group = mailboxGroupRepository.findByMailboxAndGroupName(mailbox, groupName)
                .orElseThrow(() -> new IllegalArgumentException("Group not found"));
        if (!mailboxGroupMemberRepository.existsByGroupIdAndMemberMailbox(group.getId(), member)) {
            MailboxGroupMember newMember = new MailboxGroupMember();
            newMember.setGroupId(group.getId());
            newMember.setMemberMailbox(member);
            mailboxGroupMemberRepository.save(newMember);
        }
        return toGroupResponse(group);
    }

    @Transactional
    public MailboxGroupResponse revokeGroupMember(String mailbox, String groupName, String member, String actor) {
        String normalizedMailbox = normalizeMailbox(mailbox);
        String effectiveActor = normalizeActor(actor, normalizedMailbox);
        ensureCanAdminMailbox(effectiveActor, normalizedMailbox);
        String normalizedGroup = normalizeGroupName(groupName);
        String normalizedMember = normalizeMailbox(member);

        MailboxGroup group = mailboxGroupRepository.findByMailboxAndGroupName(normalizedMailbox, normalizedGroup)
                .orElseThrow(() -> new IllegalArgumentException("Group not found"));
        mailboxGroupMemberRepository.findByGroupIdAndMemberMailbox(group.getId(), normalizedMember)
                .ifPresent(mailboxGroupMemberRepository::delete);
        return toGroupResponse(group);
    }

    public List<MailboxAccessResponse> listAccessByMailbox(String mailbox, String actor) {
        String normalizedMailbox = normalizeMailbox(mailbox);
        String effectiveActor = normalizeActor(actor, normalizedMailbox);
        ensureCanAdminMailbox(effectiveActor, normalizedMailbox);
        return mailboxAccessRepository.findByMailboxOrderByGranteeAsc(normalizedMailbox).stream()
                .map(this::toAccessResponse)
                .toList();
    }

    public MailboxPolicyResponse evaluatePolicy(String mailbox, String actor) {
        String normalizedMailbox = normalizeMailbox(mailbox);
        String effectiveActor = normalizeActor(actor, normalizedMailbox);
        PolicyDecision decision = evaluateMailboxPolicy(effectiveActor, normalizedMailbox);
        return new MailboxPolicyResponse(
                normalizedMailbox,
                effectiveActor,
                decision.owner(),
                decision.canRead(),
                decision.canSend(),
                decision.canAdmin(),
                decision.matchedDirectRoles(),
                decision.matchedGroups(),
                decision.decision()
        );
    }

    @Transactional
    public MailboxQuotaResponse updateQuota(MailboxQuotaUpdateRequest request, String actor) {
        String mailbox = normalizeMailbox(request.mailbox());
        String effectiveActor = normalizeActor(actor, mailbox);
        ensureCanAdminMailbox(effectiveActor, mailbox);
        if (request.quotaMessages() != null && request.quotaMessages() < 0) {
            throw new IllegalArgumentException("quotaMessages must be >= 0");
        }
        if (request.quotaBytes() != null && request.quotaBytes() < 0) {
            throw new IllegalArgumentException("quotaBytes must be >= 0");
        }
        MailboxAccess quota = mailboxAccessRepository.findByMailboxAndGrantee(mailbox, mailbox).orElseGet(MailboxAccess::new);
        quota.setMailbox(mailbox);
        quota.setGrantee(mailbox);
        quota.setCanRead(true);
        quota.setCanSend(true);
        quota.setCanAdmin(true);
        quota.setAccessRole(ACCESS_ROLE_MANAGER);
        quota.setQuotaMessages(request.quotaMessages());
        quota.setQuotaBytes(request.quotaBytes());
        mailboxAccessRepository.save(quota);
        return quota(mailbox, effectiveActor);
    }

    public MailboxQuotaResponse quota(String mailbox, String actor) {
        String normalizedMailbox = normalizeMailbox(mailbox);
        String effectiveActor = normalizeActor(actor, normalizedMailbox);
        ensureCanRead(effectiveActor, normalizedMailbox);
        MailboxAccess quota = mailboxAccessRepository.findByMailboxAndGrantee(normalizedMailbox, normalizedMailbox).orElse(null);
        long usedMessages = mailMessageRepository.countByRecipient(normalizedMailbox);
        long usedBytes = mailMessageRepository.sumSizeBytesByRecipient(normalizedMailbox);
        Long quotaMessages = quota == null ? null : quota.getQuotaMessages();
        Long quotaBytes = quota == null ? null : quota.getQuotaBytes();
        Long remainingMessages = quotaMessages == null ? null : Math.max(quotaMessages - usedMessages, 0L);
        Long remainingBytes = quotaBytes == null ? null : Math.max(quotaBytes - usedBytes, 0L);
        return new MailboxQuotaResponse(
                normalizedMailbox,
                quotaMessages,
                quotaBytes,
                usedMessages,
                usedBytes,
                remainingMessages,
                remainingBytes
        );
    }

    public MailboxRetentionPolicyResponse retentionPolicy(String mailbox, String actor) {
        String normalizedMailbox = normalizeMailbox(mailbox);
        String effectiveActor = normalizeActor(actor, normalizedMailbox);
        ensureCanRead(effectiveActor, normalizedMailbox);
        MailboxAccess ownerPolicy = mailboxAccessRepository.findByMailboxAndGrantee(normalizedMailbox, normalizedMailbox).orElse(null);
        return new MailboxRetentionPolicyResponse(
                normalizedMailbox,
                ownerPolicy == null ? null : ownerPolicy.getRetentionArchiveAfterDays(),
                ownerPolicy == null ? null : ownerPolicy.getRetentionPurgeAfterDays(),
                ownerPolicy == null ? null : ownerPolicy.getRetentionLastRunAt(),
                ownerPolicy == null ? null : ownerPolicy.getRetentionLastArchivedCount(),
                ownerPolicy == null ? null : ownerPolicy.getRetentionLastPurgedCount()
        );
    }

    public MailboxRetentionDryRunResponse retentionDryRun(String mailbox, String actor) {
        String normalizedMailbox = normalizeMailbox(mailbox);
        String effectiveActor = normalizeActor(actor, normalizedMailbox);
        ensureCanRead(effectiveActor, normalizedMailbox);
        MailboxAccess ownerPolicy = mailboxAccessRepository.findByMailboxAndGrantee(normalizedMailbox, normalizedMailbox).orElse(null);
        Integer archiveAfterDays = ownerPolicy == null ? null : ownerPolicy.getRetentionArchiveAfterDays();
        Integer purgeAfterDays = ownerPolicy == null ? null : ownerPolicy.getRetentionPurgeAfterDays();
        long archiveCandidates = 0;
        long purgeCandidates = 0;
        OffsetDateTime now = OffsetDateTime.now();
        if (archiveAfterDays != null && archiveAfterDays > 0) {
            archiveCandidates = mailMessageRepository.countByRecipientAndRetentionArchivedFalseAndStatusNotInAndCreatedAtLessThanEqual(
                    normalizedMailbox,
                    RETENTION_ARCHIVE_EXCLUDED_STATUSES,
                    now.minusDays(archiveAfterDays)
            );
        }
        if (purgeAfterDays != null && purgeAfterDays > 0) {
            purgeCandidates = mailMessageRepository.countByRecipientAndRetentionArchivedTrueAndCreatedAtLessThanEqual(
                    normalizedMailbox,
                    now.minusDays(purgeAfterDays)
            );
        }
        return new MailboxRetentionDryRunResponse(
                normalizedMailbox,
                archiveAfterDays,
                purgeAfterDays,
                archiveCandidates,
                purgeCandidates
        );
    }

    @Transactional
    public MailboxRetentionPolicyResponse updateRetentionPolicy(MailboxRetentionPolicyUpdateRequest request, String actor) {
        String mailbox = normalizeMailbox(request.mailbox());
        String effectiveActor = normalizeActor(actor, mailbox);
        ensureCanAdminMailbox(effectiveActor, mailbox);
        validateRetentionPolicy(request.archiveAfterDays(), request.purgeAfterDays());

        MailboxAccess ownerPolicy = mailboxAccessRepository.findByMailboxAndGrantee(mailbox, mailbox).orElseGet(MailboxAccess::new);
        ownerPolicy.setMailbox(mailbox);
        ownerPolicy.setGrantee(mailbox);
        ownerPolicy.setCanRead(true);
        ownerPolicy.setCanSend(true);
        ownerPolicy.setCanAdmin(true);
        ownerPolicy.setAccessRole(ACCESS_ROLE_MANAGER);
        ownerPolicy.setRetentionArchiveAfterDays(request.archiveAfterDays());
        ownerPolicy.setRetentionPurgeAfterDays(request.purgeAfterDays());
        mailboxAccessRepository.save(ownerPolicy);
        return retentionPolicy(mailbox, effectiveActor);
    }

    @Transactional
    public void revokeAccess(String mailbox, String grantee, String actor) {
        String normalizedMailbox = normalizeMailbox(mailbox);
        String normalizedGrantee = normalizeMailbox(grantee);
        String effectiveActor = normalizeActor(actor, normalizedMailbox);
        ensureCanAdminMailbox(effectiveActor, normalizedMailbox);
        mailboxAccessRepository.findByMailboxAndGrantee(normalizedMailbox, normalizedGrantee)
                .ifPresent(mailboxAccessRepository::delete);
    }

    public MailboxExportResponse exportMailbox(String mailbox, String actor) {
        String normalized = normalizeMailbox(mailbox);
        String effectiveActor = normalizeActor(actor, normalized);
        ensureCanRead(effectiveActor, normalized);

        List<MailMessageResponse> items = new ArrayList<>();
        items.addAll(inbox(normalized, effectiveActor));
        items.addAll(outbox(normalized, effectiveActor));
        items = items.stream().distinct().sorted((a, b) -> b.createdAt().compareTo(a.createdAt())).toList();
        return new MailboxExportResponse(normalized, items);
    }

    @Transactional
    public int importMailbox(MailboxImportRequest request) {
        String mailbox = normalizeMailbox(request.mailbox());
        String actor = normalizeActor(request.actor(), mailbox);
        ensureCanSend(actor, mailbox);

        int imported = 0;
        for (MailboxImportMessage src : request.messages()) {
            MailMessage m = new MailMessage();
            m.setSender(canonicalizeMailbox(mailbox, src.sender()));
            m.setRecipient(canonicalizeMailbox(mailbox, src.recipient()));
            m.setCc(normalizeAddressList(mailbox, src.cc()));
            m.setBcc(normalizeAddressList(mailbox, src.bcc()));
            m.setSubject(src.subject());
            PreparedBody bodyPayload = maybeCompressBody(src.body());
            m.setBody(bodyPayload.payload());
            m.setBodyCompressed(bodyPayload.compressed());
            m.setStatus(src.status() == null || src.status().isBlank() ? "IMPORTED" : src.status().trim().toUpperCase(Locale.ROOT));
            m.setPriority(normalizePriority(src.priority()));
            m.setDeliveryReceiptRequested(src.deliveryReceiptRequested());
            m.setReadReceiptRequested(src.readReceiptRequested());
            m.setReplyRequired(src.replyRequired());
            m.setPgpSigned(src.pgpSigned());
            m.setPgpEncrypted(src.pgpEncrypted());
            m.setCreatedAt(src.createdAt() == null ? OffsetDateTime.now() : src.createdAt());
            m.setDeliveredAt(src.deliveredAt());
            m.setReadAt(src.readAt());
            m.setAttachmentIdsJson(serializeAttachmentIds(src.attachmentIds()));
            m.setReplyToMessageId(src.replyToMessageId());
            m.setForwardOfMessageId(src.forwardOfMessageId());
            m.setSizeBytes(estimateMessageSize(src.subject(), src.body()));
            mailMessageRepository.save(m);
            imported++;
        }
        return imported;
    }

    @Transactional
    public MailboxMigrationResponse migrateMailbox(MailboxMigrationRequest request) {
        String source = normalizeMailbox(request.sourceMailbox());
        String target = normalizeMailbox(request.targetMailbox());
        String actor = normalizeActor(request.actor(), source);
        validateMigrationRequest(actor, source, target);

        MailboxExportResponse export = exportMailbox(source, actor);
        List<MailboxImportMessage> mapped = export.messages().stream()
                .map(item -> new MailboxImportMessage(
                        replaceMailboxAlias(item.sender(), source, target),
                        replaceMailboxAlias(item.recipient(), source, target),
                        replaceMailboxAliasInList(item.cc(), source, target),
                        replaceMailboxAliasInList(item.bcc(), source, target),
                        item.subject(),
                        item.body(),
                        item.status(),
                        item.priority(),
                        item.deliveryReceiptRequested(),
                        item.readReceiptRequested(),
                        item.replyRequired(),
                        item.pgpSigned(),
                        item.pgpEncrypted(),
                        item.createdAt(),
                        item.deliveredAt(),
                        item.readAt(),
                        item.attachmentIds(),
                        item.replyToMessageId(),
                        item.forwardOfMessageId()
                ))
                .toList();

        int imported = importMailbox(new MailboxImportRequest(actor, target, mapped));
        return new MailboxMigrationResponse(source, target, imported);
    }

    @Transactional
    public MailboxMigrationResponse importFromImap(ImapImportRequest request) {
        String actor = normalizeMailbox(request.actor());
        String target = normalizeMailbox(request.targetMailbox());
        ensureCanSend(actor, target);

        int imported = importFromRemoteImap(
                actor,
                target,
                request.sourceHost(),
                request.sourcePort(),
                request.useTls(),
                request.allowInsecureTls(),
                request.username(),
                request.password(),
                request.folder(),
                request.limit() == null ? 200 : request.limit(),
                null
        );

        String sourceLabel = "imap://" + request.username() + "@" + request.sourceHost();
        return new MailboxMigrationResponse(sourceLabel, target, imported);
    }

    @Transactional
    public MailboxMigrationJobResponse startMigration(MailboxMigrationRequest request) {
        String source = normalizeMailbox(request.sourceMailbox());
        String target = normalizeMailbox(request.targetMailbox());
        String actor = normalizeActor(request.actor(), source);
        validateMigrationRequest(actor, source, target);

        MailboxMigrationJob job = new MailboxMigrationJob();
        job.setActor(actor);
        job.setSourceMailbox(source);
        job.setTargetMailbox(target);
        job.setStatus("PENDING");
        job.setJobType(JOB_TYPE_MAILBOX_COPY);
        job.setCurrentStep("QUEUED");
        job.setProcessedCount(0);
        job.setTotalCount(0);
        job.setCreatedAt(OffsetDateTime.now());
        job.setAttemptCount(0);
        job.setMaxAttempts(MIGRATION_JOB_MAX_ATTEMPTS);
        job.setNextRunAt(OffsetDateTime.now());
        job.setDiagnosticsJson("[]");

        return toMigrationJobResponse(mailboxMigrationJobRepository.save(job));
    }

    @Transactional
    public MailboxMigrationJobResponse startImapImportMigration(ImapImportRequest request) {
        String actor = normalizeMailbox(request.actor());
        String target = normalizeMailbox(request.targetMailbox());
        ensureCanSend(actor, target);
        int limit = request.limit() == null ? 200 : request.limit();
        if (request.sourceHost() == null || request.sourceHost().isBlank()) {
            throw new IllegalArgumentException("sourceHost is required");
        }

        String sourceLabel = "imap://" + request.username() + "@" + request.sourceHost();
        MailboxMigrationJob job = new MailboxMigrationJob();
        job.setActor(actor);
        job.setSourceMailbox(sourceLabel);
        job.setTargetMailbox(target);
        job.setStatus("PENDING");
        job.setJobType(JOB_TYPE_IMAP_IMPORT);
        job.setCurrentStep("QUEUED");
        job.setProcessedCount(0);
        job.setTotalCount(limit);
        job.setCreatedAt(OffsetDateTime.now());
        job.setAttemptCount(0);
        job.setMaxAttempts(MIGRATION_JOB_MAX_ATTEMPTS);
        job.setNextRunAt(OffsetDateTime.now());
        job.setDiagnosticsJson("[]");
        try {
            job.setSourceConfigJson(objectMapper.writeValueAsString(request));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Failed to serialize IMAP migration config");
        }
        return toMigrationJobResponse(mailboxMigrationJobRepository.save(job));
    }

    @Transactional
    public MailboxMigrationJobResponse startImapToImapMigration(ImapToImapMigrationRequest request) {
        String actor = normalizeMailbox(request.actor());
        int limit = request.limit() == null ? 200 : request.limit();
        if (request.sourceHost() == null || request.sourceHost().isBlank()) {
            throw new IllegalArgumentException("sourceHost is required");
        }
        if (request.targetHost() == null || request.targetHost().isBlank()) {
            throw new IllegalArgumentException("targetHost is required");
        }
        String sourceLabel = "imap://" + request.sourceUsername() + "@" + request.sourceHost();
        String targetLabel = "imap://" + request.targetUsername() + "@" + request.targetHost();

        MailboxMigrationJob job = new MailboxMigrationJob();
        job.setActor(actor);
        job.setSourceMailbox(sourceLabel);
        job.setTargetMailbox(targetLabel);
        job.setStatus("PENDING");
        job.setJobType(JOB_TYPE_IMAP_TO_IMAP);
        job.setCurrentStep("QUEUED");
        job.setProcessedCount(0);
        job.setTotalCount(limit);
        job.setCreatedAt(OffsetDateTime.now());
        job.setAttemptCount(0);
        job.setMaxAttempts(MIGRATION_JOB_MAX_ATTEMPTS);
        job.setNextRunAt(OffsetDateTime.now());
        job.setDiagnosticsJson("[]");
        try {
            job.setSourceConfigJson(objectMapper.writeValueAsString(request));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Failed to serialize IMAP-to-IMAP migration config");
        }
        return toMigrationJobResponse(mailboxMigrationJobRepository.save(job));
    }

    public MailboxMigrationJobResponse migrationJob(Long id, String actor) {
        MailboxMigrationJob job = mailboxMigrationJobRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Migration job not found"));
        String effectiveActor = normalizeActor(actor, job.getActor());
        if (!effectiveActor.equals(job.getActor())) {
            ensureCanRead(effectiveActor, job.getTargetMailbox());
        }
        return toMigrationJobResponse(job);
    }

    @Transactional
    public ScheduledMailResponse schedule(ScheduledMailRequest request) {
        String sender = normalizeMailbox(request.sender());
        String actor = normalizeActor(request.actor(), sender);
        ensureCanSend(actor, sender);

        ScheduledMail task = new ScheduledMail();
        task.setActor(actor);
        task.setSender(sender);
        task.setRecipient(normalizeAddressList(sender, request.recipient()));
        task.setCc(normalizeAddressList(sender, request.cc()));
        task.setBcc(normalizeAddressList(sender, request.bcc()));
        task.setSubject(request.subject());
        task.setBody(request.body());
        task.setSendAt(request.sendAt());
        task.setRepeatMinutes(request.repeatMinutes());
        task.setRemainingRepeats(request.repeats() == null ? 0 : Math.max(request.repeats(), 0));
        task.setStatus("PENDING");

        ScheduledMail saved = scheduledMailRepository.save(task);
        return toScheduledResponse(saved);
    }

    public List<ScheduledMailResponse> schedules(String sender, String actor) {
        String mailbox = normalizeMailbox(sender);
        String effectiveActor = normalizeActor(actor, mailbox);
        ensureCanRead(effectiveActor, mailbox);
        return scheduledMailRepository.findBySenderOrderBySendAtDesc(mailbox).stream().map(this::toScheduledResponse).toList();
    }

    @Transactional
    public MailboxRobotSettingsResponse upsertRobotSettings(MailboxRobotSettingsRequest request, String actor) {
        String mailbox = normalizeMailbox(request.mailbox());
        String effectiveActor = normalizeActor(actor, mailbox);
        ensureCanAdminMailbox(effectiveActor, mailbox);

        MailboxRobotSettings settings = mailboxRobotSettingsRepository.findByMailbox(mailbox).orElseGet(MailboxRobotSettings::new);
        settings.setMailbox(mailbox);
        settings.setSpamFilterEnabled(request.spamFilterEnabled());
        settings.setAutoReplyEnabled(request.autoReplyEnabled());
        settings.setAutoReplyText(defaultAutoReplyText(request.autoReplyText()));
        settings.setFolderRulesEnabled(request.folderRulesEnabled());
        settings.setFolderRulesJson(normalizeRulesJson(request.folderRulesJson()));
        settings.setPriorityRulesEnabled(request.priorityRulesEnabled());
        settings.setPriorityRulesJson(normalizeRulesJson(request.priorityRulesJson()));
        return toRobotSettingsResponse(mailboxRobotSettingsRepository.save(settings));
    }

    public MailboxRobotSettingsResponse robotSettings(String mailbox, String actor) {
        String normalizedMailbox = normalizeMailbox(mailbox);
        String effectiveActor = normalizeActor(actor, normalizedMailbox);
        ensureCanRead(effectiveActor, normalizedMailbox);

        return mailboxRobotSettingsRepository.findByMailbox(normalizedMailbox)
                .map(this::toRobotSettingsResponse)
                .orElse(new MailboxRobotSettingsResponse(
                        null,
                        normalizedMailbox,
                        true,
                        false,
                        defaultAutoReplyText(null),
                        false,
                        "[]",
                        false,
                        "[]"
                ));
    }

    public MailboxUiStateResponse uiState(String mailbox, String actor) {
        String normalizedMailbox = normalizeMailbox(mailbox);
        String effectiveActor = normalizeActor(actor, normalizedMailbox);
        ensureCanRead(effectiveActor, normalizedMailbox);

        return mailboxUiStateRepository.findByActorAndMailbox(effectiveActor, normalizedMailbox)
                .map(this::toUiStateResponse)
                .orElse(new MailboxUiStateResponse(
                        null,
                        effectiveActor,
                        normalizedMailbox,
                        List.of(),
                        Map.of()
                ));
    }

    @Transactional
    public MailboxUiStateResponse upsertUiState(MailboxUiStateRequest request, String actor) {
        String mailbox = normalizeMailbox(request.mailbox());
        String effectiveActor = normalizeActor(actor, mailbox);
        ensureCanRead(effectiveActor, mailbox);

        List<String> customFolders = normalizeUiFolders(request.customFolders());
        Map<String, MailboxUiMessageMetaDto> messageMeta = normalizeUiMessageMeta(request.messageMetaByMessageId());

        MailboxUiState state = mailboxUiStateRepository.findByActorAndMailbox(effectiveActor, mailbox)
                .orElseGet(MailboxUiState::new);
        state.setActor(effectiveActor);
        state.setMailbox(mailbox);
        state.setCustomFoldersJson(serializeUiFolders(customFolders));
        state.setMessageMetaJson(serializeUiMessageMeta(messageMeta));
        return toUiStateResponse(mailboxUiStateRepository.save(state));
    }

    public List<LinkedMailboxAccountResponse> linkedAccounts(String mailbox, String actor) {
        String normalizedMailbox = normalizeMailbox(mailbox);
        String effectiveActor = normalizeActor(actor, normalizedMailbox);
        ensureCanAdminMailbox(effectiveActor, normalizedMailbox);
        return mailboxLinkedAccountRepository.findByMailboxOrderByIdAsc(normalizedMailbox).stream()
                .map(this::toLinkedAccountResponse)
                .toList();
    }

    @Transactional
    public LinkedMailboxAccountResponse upsertLinkedAccount(LinkedMailboxAccountRequest request, String actor) {
        String mailbox = normalizeMailbox(request.mailbox());
        String effectiveActor = normalizeActor(actor, mailbox);
        ensureCanAdminMailbox(effectiveActor, mailbox);

        MailboxLinkedAccount account;
        if (request.id() != null) {
            account = mailboxLinkedAccountRepository.findByIdAndMailbox(request.id(), mailbox)
                    .orElseThrow(() -> new IllegalArgumentException("Linked account not found"));
        } else {
            account = new MailboxLinkedAccount();
            account.setMailbox(mailbox);
            OffsetDateTime now = OffsetDateTime.now();
            account.setCreatedAt(now);
            account.setNextSyncAt(now);
        }

        account.setMailbox(mailbox);
        account.setSourceHost(safe(request.sourceHost()).trim());
        account.setSourcePort(request.sourcePort());
        account.setUseTls(request.useTls());
        account.setAllowInsecureTls(request.allowInsecureTls());
        account.setUsername(safe(request.username()).trim());
        account.setPassword(linkedAccountSecretService.encrypt(safe(request.password())));
        account.setSourceFolder(safe(request.folder()).isBlank() ? "INBOX" : safe(request.folder()).trim());
        account.setSyncLimit(request.syncLimit() == null
                ? LINKED_ACCOUNT_DEFAULT_SYNC_LIMIT
                : Math.max(1, Math.min(request.syncLimit(), 5000)));
        account.setSyncIntervalMinutes(request.syncIntervalMinutes() == null
                ? LINKED_ACCOUNT_DEFAULT_SYNC_INTERVAL_MINUTES
                : Math.max(1, Math.min(request.syncIntervalMinutes(), 1440)));
        account.setEnabled(request.enabled() == null || request.enabled());
        account.setUpdatedAt(OffsetDateTime.now());

        if (account.getNextSyncAt() == null || account.getNextSyncAt().isBefore(OffsetDateTime.now().minusMinutes(1))) {
            account.setNextSyncAt(OffsetDateTime.now());
        }

        return toLinkedAccountResponse(mailboxLinkedAccountRepository.save(account));
    }

    @Transactional
    public LinkedMailboxAccountResponse syncLinkedAccount(Long id, String mailbox, String actor, Integer limitOverride) {
        String normalizedMailbox = normalizeMailbox(mailbox);
        String effectiveActor = normalizeActor(actor, normalizedMailbox);
        ensureCanAdminMailbox(effectiveActor, normalizedMailbox);
        MailboxLinkedAccount account = mailboxLinkedAccountRepository.findByIdAndMailbox(id, normalizedMailbox)
                .orElseThrow(() -> new IllegalArgumentException("Linked account not found"));
        syncLinkedAccountInternal(account, limitOverride);
        return toLinkedAccountResponse(mailboxLinkedAccountRepository.findById(account.getId()).orElse(account));
    }

    @Transactional
    public void deleteLinkedAccount(Long id, String mailbox, String actor) {
        String normalizedMailbox = normalizeMailbox(mailbox);
        String effectiveActor = normalizeActor(actor, normalizedMailbox);
        ensureCanAdminMailbox(effectiveActor, normalizedMailbox);
        MailboxLinkedAccount account = mailboxLinkedAccountRepository.findByIdAndMailbox(id, normalizedMailbox)
                .orElseThrow(() -> new IllegalArgumentException("Linked account not found"));
        mailboxLinkedAccountRepository.delete(account);
    }

    @Scheduled(fixedDelayString = "${mail.schedule.poll-ms:15000}")
    @Transactional
    public void processScheduled() {
        List<ScheduledMail> due = scheduledMailRepository.findByStatusAndSendAtLessThanEqualOrderBySendAtAsc("PENDING", OffsetDateTime.now());
        for (ScheduledMail task : due) {
            try {
                send(new SendMailRequest(
                        task.getActor(),
                        task.getSender(),
                        task.getRecipient(),
                        task.getCc(),
                        task.getBcc(),
                        task.getSubject(),
                        task.getBody(),
                        List.of(),
                        null,
                        null,
                        "NORMAL",
                        true,
                        false,
                        false,
                        false,
                        false,
                        false,
                        null,
                        null
                ));

                if (task.getRepeatMinutes() != null && task.getRepeatMinutes() > 0 && task.getRemainingRepeats() > 0) {
                    task.setSendAt(task.getSendAt().plusMinutes(task.getRepeatMinutes()));
                    task.setRemainingRepeats(task.getRemainingRepeats() - 1);
                    task.setStatus("PENDING");
                } else {
                    task.setStatus("SENT");
                }
            } catch (Exception ex) {
                task.setStatus("FAILED");
            }
            scheduledMailRepository.save(task);
        }
    }

    @Scheduled(fixedDelayString = "${mail.migration.poll-ms:10000}")
    @Transactional
    public void processMigrationJobs() {
        OffsetDateTime now = OffsetDateTime.now();
        List<MailboxMigrationJob> pending = mailboxMigrationJobRepository
                .findTop20ByStatusInOrderByCreatedAtAsc(MIGRATION_JOB_RUNNABLE_STATUSES);
        for (MailboxMigrationJob job : pending) {
            if (job.getNextRunAt() != null && job.getNextRunAt().isAfter(now)) {
                continue;
            }
            int currentAttempts = job.getAttemptCount() == null ? 0 : job.getAttemptCount();
            int maxAttempts = job.getMaxAttempts() == null || job.getMaxAttempts() <= 0
                    ? MIGRATION_JOB_MAX_ATTEMPTS
                    : job.getMaxAttempts();
            if (job.getDiagnosticsJson() == null || job.getDiagnosticsJson().isBlank()) {
                job.setDiagnosticsJson("[]");
            }

            job.setStatus("RUNNING");
            if (job.getStartedAt() == null) {
                job.setStartedAt(now);
            }
            job.setAttemptCount(currentAttempts + 1);
            job.setMaxAttempts(maxAttempts);
            job.setLastAttemptAt(now);
            job.setNextRunAt(null);
            job.setErrorMessage(null);
            job.setLastErrorStep(null);
            job.setLastErrorDetails(null);
            job.setCurrentStep("STARTED");
            appendMigrationDiagnostic(job, "STARTED", "INFO", "Job started");
            mailboxMigrationJobRepository.save(job);
            try {
                if (JOB_TYPE_IMAP_IMPORT.equalsIgnoreCase(job.getJobType())) {
                    runImapImportJob(job);
                } else if (JOB_TYPE_IMAP_TO_IMAP.equalsIgnoreCase(job.getJobType())) {
                    runImapToImapJob(job);
                } else {
                    MailboxMigrationResponse result = migrateMailbox(new MailboxMigrationRequest(
                            job.getActor(),
                            job.getSourceMailbox(),
                            job.getTargetMailbox()
                    ));
                    job.setStatus("DONE");
                    job.setCurrentStep("COMPLETED");
                    job.setImportedCount(result.importedMessages());
                    job.setProcessedCount(result.importedMessages());
                    job.setTotalCount(result.importedMessages());
                    job.setFinishedAt(OffsetDateTime.now());
                }
                appendMigrationDiagnostic(job, "COMPLETED", "INFO", "Job completed successfully");
            } catch (Exception ex) {
                job.setErrorMessage(ex.getMessage());
                job.setLastErrorStep(job.getCurrentStep());
                job.setLastErrorDetails(shortText(ex.toString(), MIGRATION_DIAGNOSTICS_MAX_TEXT));
                if (job.getAttemptCount() < maxAttempts) {
                    long backoffSeconds = migrationRetryBackoffSeconds(job.getAttemptCount());
                    job.setStatus("PENDING");
                    job.setCurrentStep("RETRY_SCHEDULED");
                    job.setNextRunAt(OffsetDateTime.now().plusSeconds(backoffSeconds));
                    appendMigrationDiagnostic(
                            job,
                            "RETRY_SCHEDULED",
                            "WARN",
                            "Attempt " + job.getAttemptCount() + "/" + maxAttempts
                                    + " failed, retry in " + backoffSeconds + "s: " + safe(ex.getMessage())
                    );
                } else {
                    job.setStatus("FAILED");
                    job.setFinishedAt(OffsetDateTime.now());
                    job.setCurrentStep("FAILED");
                    appendMigrationDiagnostic(
                            job,
                            "FAILED",
                            "ERROR",
                            "Attempt " + job.getAttemptCount() + "/" + maxAttempts + " failed: " + safe(ex.getMessage())
                    );
                }
            }
            mailboxMigrationJobRepository.save(job);
        }
    }

    @Scheduled(fixedDelayString = "${mail.linked-accounts.poll-ms:300000}")
    @Transactional
    public void processLinkedAccounts() {
        OffsetDateTime now = OffsetDateTime.now();
        List<MailboxLinkedAccount> due = mailboxLinkedAccountRepository
                .findTop20ByEnabledTrueAndNextSyncAtLessThanEqualOrderByNextSyncAtAsc(now);
        for (MailboxLinkedAccount account : due) {
            try {
                syncLinkedAccountInternal(account, null);
            } catch (Exception ex) {
                log.warn("Linked account sync failed for {}@{}: {}", account.getUsername(), account.getSourceHost(), ex.getMessage());
            }
        }
    }

    @Scheduled(fixedDelayString = "${mail.retention.poll-ms:900000}")
    @Transactional
    public void processRetentionPolicies() {
        List<MailboxAccess> policies = mailboxAccessRepository.findOwnerPoliciesWithRetention();
        for (MailboxAccess policy : policies) {
            String mailbox = safe(policy.getMailbox()).trim().toLowerCase(Locale.ROOT);
            if (mailbox.isBlank()) {
                continue;
            }
            try {
                RetentionRunStats stats = applyRetentionForMailbox(mailbox, policy.getRetentionArchiveAfterDays(), policy.getRetentionPurgeAfterDays());
                policy.setRetentionLastRunAt(OffsetDateTime.now());
                policy.setRetentionLastArchivedCount(stats.archivedCount());
                policy.setRetentionLastPurgedCount(stats.purgedCount());
                mailboxAccessRepository.save(policy);
            } catch (Exception ex) {
                log.warn("Retention processing failed for mailbox {}: {}", mailbox, ex.getMessage());
            }
        }
    }

    @Scheduled(fixedDelayString = "${mail.transport.poll-ms:2500}")
    @Transactional
    public void processTransportHops() {
        List<MailTransportHop> due = mailTransportHopRepository.findTop100ByStatusInAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                TRANSPORT_HOP_RUNNABLE_STATUSES,
                OffsetDateTime.now()
        );
        for (MailTransportHop hop : due) {
            processSingleTransportHop(hop);
        }
    }

    private RetentionRunStats applyRetentionForMailbox(String mailbox, Integer archiveAfterDays, Integer purgeAfterDays) {
        OffsetDateTime now = OffsetDateTime.now();
        long archivedCount = 0L;
        long purgedCount = 0L;
        if (archiveAfterDays != null && archiveAfterDays > 0) {
            OffsetDateTime archiveCutoff = now.minusDays(archiveAfterDays);
            while (true) {
                List<MailMessage> candidates = mailMessageRepository
                        .findTop200ByRecipientAndRetentionArchivedFalseAndStatusNotInAndCreatedAtLessThanEqualOrderByCreatedAtAsc(
                                mailbox,
                                RETENTION_ARCHIVE_EXCLUDED_STATUSES,
                                archiveCutoff
                        );
                if (candidates.isEmpty()) {
                    break;
                }
                for (MailMessage message : candidates) {
                    message.setRetentionArchived(true);
                    message.setRetentionArchivedAt(now);
                    mailMessageRepository.save(message);
                    archivedCount++;
                    publishStatus(
                            message.getId(),
                            message.getSender(),
                            message.getRecipient(),
                            "RETENTION_ARCHIVED",
                            now
                    );
                }
            }
        }

        if (purgeAfterDays != null && purgeAfterDays > 0) {
            OffsetDateTime purgeCutoff = now.minusDays(purgeAfterDays);
            while (true) {
                List<MailMessage> purgeCandidates = mailMessageRepository
                        .findTop200ByRecipientAndRetentionArchivedTrueAndCreatedAtLessThanEqualOrderByCreatedAtAsc(
                                mailbox,
                                purgeCutoff
                        );
                if (purgeCandidates.isEmpty()) {
                    break;
                }
                for (MailMessage message : purgeCandidates) {
                    publishStatus(
                            message.getId(),
                            message.getSender(),
                            message.getRecipient(),
                            "RETENTION_PURGED",
                            now
                    );
                    mailboxLinkedMessageRefRepository.deleteByMailMessageId(message.getId());
                    mailMessageRepository.delete(message);
                    purgedCount++;
                }
            }
        }
        return new RetentionRunStats(archivedCount, purgedCount);
    }

    private MailMessage buildDraft(SendMailRequest request, String senderMailbox) {
        MailMessage draft = new MailMessage();
        draft.setSender(senderMailbox);
        draft.setRecipient(senderMailbox);
        draft.setCc(normalizeAddressList(senderMailbox, request.cc()));
        draft.setBcc(normalizeAddressList(senderMailbox, request.bcc()));
        draft.setSubject(request.subject());
        PreparedBody bodyPayload = maybeCompressBody(request.body());
        draft.setBody(bodyPayload.payload());
        draft.setBodyCompressed(bodyPayload.compressed());
        draft.setStatus("DRAFT");
        draft.setPriority(normalizePriority(request.priority()));
        draft.setDeliveryReceiptRequested(false);
        draft.setReadReceiptRequested(false);
        draft.setReplyRequired(false);
        draft.setPgpSigned(false);
        draft.setPgpEncrypted(false);
        draft.setCreatedAt(OffsetDateTime.now());
        draft.setSizeBytes(estimateMessageSize(request.subject(), request.body()));
        draft.setAttachmentIdsJson(serializeAttachmentIds(request.attachmentIds()));
        draft.setReplyToMessageId(request.replyToMessageId());
        draft.setForwardOfMessageId(request.forwardOfMessageId());
        return draft;
    }

    private MailMessageResponse toResponse(MailMessage message) {
        return new MailMessageResponse(
                message.getId(),
                message.getSender(),
                message.getRecipient(),
                message.getCc(),
                message.getBcc(),
                message.getSubject(),
                decodeBody(message.getBody(), message.isBodyCompressed()),
                message.isBodyCompressed(),
                message.getStatus(),
                message.getPriority(),
                message.isDeliveryReceiptRequested(),
                message.isReadReceiptRequested(),
                message.isReplyRequired(),
                message.isPgpSigned(),
                message.isPgpEncrypted(),
                message.getCreatedAt(),
                message.getDeliveredAt(),
                message.getReadAt(),
                deserializeAttachmentIds(message.getAttachmentIdsJson()),
                message.getReplyToMessageId(),
                message.getForwardOfMessageId()
        );
    }

    private ScheduledMailResponse toScheduledResponse(ScheduledMail mail) {
        return new ScheduledMailResponse(
                mail.getId(),
                mail.getSender(),
                mail.getRecipient(),
                mail.getSubject(),
                mail.getSendAt(),
                mail.getRepeatMinutes(),
                mail.getRemainingRepeats(),
                mail.getStatus()
        );
    }

    private MailboxAccessResponse toAccessResponse(MailboxAccess access) {
        return new MailboxAccessResponse(
                access.getId(),
                access.getMailbox(),
                access.getGrantee(),
                access.isCanRead(),
                access.isCanSend(),
                access.isCanAdmin(),
                normalizeAccessRole(access.getAccessRole()),
                access.getQuotaMessages(),
                access.getQuotaBytes()
        );
    }

    private MailboxMigrationJobResponse toMigrationJobResponse(MailboxMigrationJob job) {
        return new MailboxMigrationJobResponse(
                job.getId(),
                job.getJobType(),
                job.getActor(),
                job.getSourceMailbox(),
                job.getTargetMailbox(),
                job.getStatus(),
                job.getCurrentStep(),
                job.getProcessedCount(),
                job.getTotalCount(),
                job.getImportedCount(),
                job.getAttemptCount(),
                job.getMaxAttempts(),
                job.getNextRunAt(),
                job.getLastAttemptAt(),
                job.getErrorMessage(),
                job.getLastErrorStep(),
                job.getLastErrorDetails(),
                job.getDiagnosticsJson(),
                job.getCreatedAt(),
                job.getStartedAt(),
                job.getFinishedAt()
        );
    }

    private MailboxGroupResponse toGroupResponse(MailboxGroup group) {
        List<String> members = mailboxGroupMemberRepository.findByGroupId(group.getId()).stream()
                .map(MailboxGroupMember::getMemberMailbox)
                .sorted()
                .toList();
        return new MailboxGroupResponse(
                group.getId(),
                group.getMailbox(),
                group.getGroupName(),
                group.isCanRead(),
                group.isCanSend(),
                group.isCanAdmin(),
                normalizeAccessRole(group.getAccessRole()),
                members
        );
    }

    private MailboxRobotSettingsResponse toRobotSettingsResponse(MailboxRobotSettings settings) {
        return new MailboxRobotSettingsResponse(
                settings.getId(),
                settings.getMailbox(),
                settings.isSpamFilterEnabled(),
                settings.isAutoReplyEnabled(),
                defaultAutoReplyText(settings.getAutoReplyText()),
                settings.isFolderRulesEnabled(),
                safeRulesJson(settings.getFolderRulesJson()),
                settings.isPriorityRulesEnabled(),
                safeRulesJson(settings.getPriorityRulesJson())
        );
    }

    private MailboxUiStateResponse toUiStateResponse(MailboxUiState state) {
        return new MailboxUiStateResponse(
                state.getId(),
                state.getActor(),
                state.getMailbox(),
                parseUiFolders(state.getCustomFoldersJson()),
                parseUiMessageMeta(state.getMessageMetaJson())
        );
    }

    private LinkedMailboxAccountResponse toLinkedAccountResponse(MailboxLinkedAccount account) {
        return new LinkedMailboxAccountResponse(
                account.getId(),
                account.getMailbox(),
                account.getSourceHost(),
                account.getSourcePort() == null ? 0 : account.getSourcePort(),
                account.isUseTls(),
                account.isAllowInsecureTls(),
                account.getUsername(),
                account.getSourceFolder(),
                account.getSyncLimit(),
                account.getSyncIntervalMinutes(),
                account.isEnabled(),
                account.getLastSyncAt(),
                account.getLastError(),
                account.getLastImportedCount(),
                account.getNextSyncAt()
        );
    }

    private int syncLinkedAccountInternal(MailboxLinkedAccount account, Integer limitOverride) {
        int configuredLimit = account.getSyncLimit() == null ? LINKED_ACCOUNT_DEFAULT_SYNC_LIMIT : account.getSyncLimit();
        int safeLimit = Math.max(1, Math.min(limitOverride == null ? configuredLimit : limitOverride, 5000));
        String protocol = account.isUseTls() ? "imaps" : "imap";
        Properties props = imapStoreProperties(account.isUseTls(), account.isAllowInsecureTls());
        Session session = Session.getInstance(props);
        int imported = 0;
        OffsetDateTime now = OffsetDateTime.now();

        try (Store store = session.getStore(protocol)) {
            store.connect(
                    safe(account.getSourceHost()).trim(),
                    account.getSourcePort(),
                    safe(account.getUsername()).trim(),
                    linkedAccountSecretService.decrypt(safe(account.getPassword()))
            );
            String folderName = safe(account.getSourceFolder()).isBlank() ? "INBOX" : safe(account.getSourceFolder()).trim();
            Folder folder = store.getFolder(folderName);
            if (folder == null || !folder.exists()) {
                throw new IllegalArgumentException("Remote folder not found: " + folderName);
            }
            folder.open(Folder.READ_ONLY);
            try {
                Message[] messages = folder.getMessages();
                int start = Math.max(1, messages.length - safeLimit + 1);
                for (int i = messages.length; i >= start; i--) {
                    Message msg = messages[i - 1];
                    String externalMessageId = linkedExternalMessageId(msg);
                    if (mailboxLinkedMessageRefRepository.existsByAccountIdAndExternalMessageId(account.getId(), externalMessageId)) {
                        continue;
                    }
                    String subject = msg.getSubject() == null ? "" : msg.getSubject();
                    String body = extractMailText(msg);
                    String sender = firstAddress(msg.getFrom(), account.getMailbox());
                    Date sentDate = msg.getSentDate();
                    OffsetDateTime createdAt = sentDate == null
                            ? OffsetDateTime.now()
                            : sentDate.toInstant().atOffset(ZoneOffset.UTC);

                    MailMessage importedMessage = new MailMessage();
                    importedMessage.setSender(canonicalizeMailbox(account.getMailbox(), sender));
                    importedMessage.setRecipient(account.getMailbox());
                    importedMessage.setSubject(subject.isBlank() ? "(no subject)" : subject);
                    PreparedBody payload = maybeCompressBody(body);
                    importedMessage.setBody(payload.payload());
                    importedMessage.setBodyCompressed(payload.compressed());
                    importedMessage.setStatus("IMPORTED_LINKED");
                    importedMessage.setPriority("NORMAL");
                    importedMessage.setDeliveryReceiptRequested(false);
                    importedMessage.setReadReceiptRequested(false);
                    importedMessage.setReplyRequired(false);
                    importedMessage.setPgpSigned(false);
                    importedMessage.setPgpEncrypted(false);
                    importedMessage.setCreatedAt(createdAt);
                    importedMessage.setDeliveredAt(createdAt);
                    importedMessage.setReadAt(null);
                    importedMessage.setAttachmentIdsJson("[]");
                    importedMessage.setSizeBytes(estimateMessageSize(subject, body));
                    MailMessage saved = mailMessageRepository.save(importedMessage);

                    MailboxLinkedMessageRef ref = new MailboxLinkedMessageRef();
                    ref.setAccountId(account.getId());
                    ref.setExternalMessageId(externalMessageId);
                    ref.setMailMessageId(saved.getId());
                    ref.setCreatedAt(now);
                    mailboxLinkedMessageRefRepository.save(ref);
                    imported++;
                }
            } finally {
                folder.close(false);
            }

            account.setLastError(null);
        } catch (Exception ex) {
            account.setLastError(shortText(safe(ex.getMessage()), MIGRATION_DIAGNOSTICS_MAX_TEXT));
            throw new IllegalArgumentException("Linked account sync failed: " + safe(ex.getMessage()));
        } finally {
            account.setLastSyncAt(now);
            account.setLastImportedCount(imported);
            int interval = account.getSyncIntervalMinutes() == null
                    ? LINKED_ACCOUNT_DEFAULT_SYNC_INTERVAL_MINUTES
                    : Math.max(1, Math.min(account.getSyncIntervalMinutes(), 1440));
            account.setNextSyncAt(now.plusMinutes(interval));
            account.setUpdatedAt(now);
            mailboxLinkedAccountRepository.save(account);
        }
        return imported;
    }

    private String linkedExternalMessageId(Message msg) {
        try {
            String[] headers = msg.getHeader("Message-ID");
            if (headers != null && headers.length > 0) {
                String value = safe(headers[0]).trim().toLowerCase(Locale.ROOT);
                if (!value.isBlank()) {
                    return "mid:" + value;
                }
            }
        } catch (Exception ignored) {
        }
        try {
            String from = firstAddress(msg.getFrom(), "");
            String subject = safe(msg.getSubject());
            Date sentDate = msg.getSentDate();
            long ts = sentDate == null ? 0L : sentDate.getTime();
            int size = msg.getSize();
            String fingerprint = (from + "|" + subject + "|" + ts + "|" + size).toLowerCase(Locale.ROOT);
            return "fp:" + Integer.toHexString(fingerprint.hashCode());
        } catch (Exception ex) {
            return "fallback:" + Integer.toHexString((safe(ex.getMessage()) + "|" + OffsetDateTime.now()).hashCode());
        }
    }

    private List<String> applyRecipientRobots(MailMessage message) {
        List<String> statuses = new ArrayList<>();
        MailboxRobotSettings settings = mailboxRobotSettingsRepository.findByMailbox(message.getRecipient()).orElse(null);

        boolean spamEnabled = settings == null || settings.isSpamFilterEnabled();
        String haystack = (safe(message.getSubject()) + "\n" + safe(message.getBody())).toLowerCase(Locale.ROOT);

        if (spamEnabled) {
            String[] spamSignals = {"viagra", "casino", "crypto giveaway", "win money", "free gift", "100% guarantee"};
            for (String signal : spamSignals) {
                if (haystack.contains(signal)) {
                    message.setStatus("SPAM");
                    message.setPriority("LOW");
                    if (!safe(message.getSubject()).toUpperCase(Locale.ROOT).startsWith("[SPAM]")) {
                        message.setSubject("[SPAM] " + safe(message.getSubject()));
                    }
                    statuses.add("ROBOT_SPAM@" + signal);
                    return statuses;
                }
            }
        }

        if (settings != null && settings.isFolderRulesEnabled()) {
            for (RobotFolderRule rule : parseFolderRules(settings.getFolderRulesJson())) {
                if (rule.matches(haystack)) {
                    String folder = safe(rule.folder()).trim();
                    if (!folder.isBlank()) {
                        if (!safe(message.getSubject()).toUpperCase(Locale.ROOT).contains("[ПАПКА:")) {
                            message.setSubject("[Папка:" + folder + "] " + safe(message.getSubject()));
                        }
                        statuses.add("ROBOT_FOLDER@" + folder);
                    }
                    break;
                }
            }
        }

        if (settings != null && settings.isPriorityRulesEnabled()) {
            for (RobotPriorityRule rule : parsePriorityRules(settings.getPriorityRulesJson())) {
                if (rule.matches(haystack)) {
                    message.setPriority(normalizePriority(rule.priority()));
                    statuses.add("ROBOT_PRIORITY@" + message.getPriority());
                    break;
                }
            }
        }

        return statuses;
    }

    private void maybeSendAutoReply(MailMessage message) {
        if (message == null) return;
        if (safe(message.getSubject()).toUpperCase(Locale.ROOT).startsWith("[AUTO-REPLY]")) return;
        if (message.getSender() == null || message.getRecipient() == null) return;
        if (message.getSender().equalsIgnoreCase(message.getRecipient())) return;

        MailboxRobotSettings settings = mailboxRobotSettingsRepository.findByMailbox(message.getRecipient()).orElse(null);
        if (settings == null || !settings.isAutoReplyEnabled()) {
            return;
        }
        if (!shouldAutoReply(message.getRecipient(), message.getSender())) {
            return;
        }

        send(new SendMailRequest(
                message.getRecipient(),
                message.getRecipient(),
                message.getSender(),
                null,
                null,
                "[AUTO-REPLY] " + safe(message.getSubject()),
                safe(settings.getAutoReplyText()),
                List.of(),
                message.getId(),
                null,
                "NORMAL",
                true,
                false,
                false,
                false,
                false,
                false,
                null,
                List.of("mail-service", "robot-autoreply")
        ));
    }

    private boolean shouldAutoReply(String mailbox, String peerMailbox) {
        OffsetDateTime now = OffsetDateTime.now();
        MailAutoReplyLog log = mailAutoReplyLogRepository.findByMailboxAndPeerMailbox(mailbox, peerMailbox).orElse(null);
        if (log != null && log.getLastRepliedAt() != null && log.getLastRepliedAt().isAfter(now.minusHours(12))) {
            return false;
        }
        if (log == null) {
            log = new MailAutoReplyLog();
            log.setMailbox(mailbox);
            log.setPeerMailbox(peerMailbox);
        }
        log.setLastRepliedAt(now);
        mailAutoReplyLogRepository.save(log);
        return true;
    }

    private void initializeTransportHops(MailMessage message, List<String> route) {
        List<String> nodes = normalizeTransportRoute(route);
        OffsetDateTime now = OffsetDateTime.now();
        for (int i = 0; i < nodes.size(); i++) {
            MailTransportHop hop = mailTransportHopRepository.findByMailIdAndHopIndex(message.getId(), i + 1)
                    .orElseGet(MailTransportHop::new);
            hop.setMailId(message.getId());
            hop.setSender(message.getSender());
            hop.setRecipient(message.getRecipient());
            hop.setHopIndex(i + 1);
            hop.setTotalHops(nodes.size());
            hop.setNodeName(nodes.get(i));
            hop.setStatus(HOP_STATUS_PENDING);
            hop.setAttempts(0);
            hop.setMaxAttempts(TRANSPORT_HOP_MAX_ATTEMPTS);
            hop.setNextAttemptAt(now);
            hop.setLastError(null);
            hop.setCreatedAt(now);
            hop.setStartedAt(null);
            hop.setCompletedAt(null);
            mailTransportHopRepository.save(hop);
        }
    }

    private List<String> normalizeTransportRoute(List<String> route) {
        if (route == null || route.isEmpty()) {
            return List.of("gateway-service", "mail-service");
        }
        Set<String> unique = new HashSet<>();
        List<String> ordered = new ArrayList<>();
        for (String value : route) {
            String node = safe(value).trim();
            if (node.isBlank()) continue;
            if (unique.add(node)) {
                ordered.add(node);
            }
        }
        return ordered.isEmpty() ? List.of("gateway-service", "mail-service") : ordered;
    }

    private void processSingleTransportHop(MailTransportHop hop) {
        OffsetDateTime now = OffsetDateTime.now();
        if (!isPreviousHopCompleted(hop)) {
            return;
        }
        MailMessage message = mailMessageRepository.findById(hop.getMailId()).orElse(null);
        if (message == null) {
            hop.setStatus(HOP_STATUS_FAILED);
            hop.setLastError("Message not found");
            hop.setCompletedAt(now);
            hop.setNextAttemptAt(now);
            mailTransportHopRepository.save(hop);
            return;
        }

        int attempts = hop.getAttempts() == null ? 0 : hop.getAttempts();
        hop.setAttempts(attempts + 1);
        if (hop.getStartedAt() == null) {
            hop.setStartedAt(now);
        }
        hop.setStatus(HOP_STATUS_IN_PROGRESS);
        mailTransportHopRepository.save(hop);

        try {
            if (shouldFailHop(hop)) {
                throw new IllegalStateException("Node unavailable: " + hop.getNodeName());
            }

            hop.setStatus(HOP_STATUS_DONE);
            hop.setCompletedAt(now);
            hop.setNextAttemptAt(now);
            hop.setLastError(null);
            mailTransportHopRepository.save(hop);
            publishStatus(
                    message.getId(),
                    message.getSender(),
                    message.getRecipient(),
                    "HOP " + hop.getHopIndex() + "/" + hop.getTotalHops() + "@" + hop.getNodeName(),
                    now
            );

            if (isLastHop(hop) && !hasFailedHops(message.getId())) {
                if (outboundRelayService.isEnabled() && outboundRelayService.isExternalRecipient(message.getRecipient())) {
                    publishStatus(message.getId(), message.getSender(), message.getRecipient(), "OUTBOUND_RELAYING", now);
                    outboundRelayService.sendExternal(
                            message.getSender(),
                            message.getRecipient(),
                            message.getSubject(),
                            decodeBody(message.getBody(), message.isBodyCompressed())
                    );
                    publishStatus(message.getId(), message.getSender(), message.getRecipient(), "OUTBOUND_RELAY_SENT", OffsetDateTime.now());
                }
                message.setStatus(MESSAGE_STATUS_DELIVERED);
                message.setDeliveredAt(now);
                mailMessageRepository.save(message);
                publishStatus(message.getId(), message.getSender(), message.getRecipient(), MESSAGE_STATUS_DELIVERED, now);
                maybeSendStatusReceiptEmail(message, MESSAGE_STATUS_DELIVERED, now);
                maybeSendAutoReply(message);
            }
        } catch (Exception ex) {
            int maxAttempts = hop.getMaxAttempts() == null ? TRANSPORT_HOP_MAX_ATTEMPTS : hop.getMaxAttempts();
            if (hop.getAttempts() >= maxAttempts) {
                hop.setStatus(HOP_STATUS_FAILED);
                hop.setLastError(ex.getMessage());
                hop.setCompletedAt(now);
                hop.setNextAttemptAt(now);
                mailTransportHopRepository.save(hop);

                message.setStatus(MESSAGE_STATUS_FAILED);
                mailMessageRepository.save(message);
                publishStatus(
                        message.getId(),
                        message.getSender(),
                        message.getRecipient(),
                        MESSAGE_STATUS_FAILED + "@" + hop.getNodeName(),
                        now
                );
            } else {
                long delaySeconds = TRANSPORT_HOP_RETRY_BASE_SECONDS * (1L << Math.max(0, hop.getAttempts() - 1));
                hop.setStatus(HOP_STATUS_RETRY);
                hop.setLastError(ex.getMessage());
                hop.setNextAttemptAt(now.plusSeconds(delaySeconds));
                mailTransportHopRepository.save(hop);
                publishStatus(
                        message.getId(),
                        message.getSender(),
                        message.getRecipient(),
                        "HOP_RETRY " + hop.getHopIndex() + "/" + hop.getTotalHops() + "@" + hop.getNodeName(),
                        now
                );
            }
        }
    }

    private boolean isPreviousHopCompleted(MailTransportHop hop) {
        if (hop.getHopIndex() == null || hop.getHopIndex() <= 1) {
            return true;
        }
        return mailTransportHopRepository.findByMailIdAndHopIndex(hop.getMailId(), hop.getHopIndex() - 1)
                .map(prev -> HOP_STATUS_DONE.equals(prev.getStatus()))
                .orElse(false);
    }

    private boolean isLastHop(MailTransportHop hop) {
        if (hop.getHopIndex() == null || hop.getTotalHops() == null) {
            return false;
        }
        return hop.getHopIndex().equals(hop.getTotalHops());
    }

    private boolean hasFailedHops(Long mailId) {
        return mailTransportHopRepository.findFirstByMailIdAndStatusOrderByHopIndexAsc(mailId, HOP_STATUS_FAILED).isPresent();
    }

    private boolean shouldFailHop(MailTransportHop hop) {
        String node = safe(hop.getNodeName()).toLowerCase(Locale.ROOT);
        return node.contains("down") || node.contains("fail");
    }

    private void ensureCanRead(String actor, String mailbox) {
        PolicyDecision decision = evaluateMailboxPolicy(actor, mailbox);
        if (decision.canRead()) {
            return;
        }
        throw new IllegalArgumentException("No read permission for mailbox");
    }

    private boolean canReadMailbox(String actor, String mailbox) {
        return evaluateMailboxPolicy(actor, mailbox).canRead();
    }

    private void ensureCanSend(String actor, String mailbox) {
        PolicyDecision decision = evaluateMailboxPolicy(actor, mailbox);
        if (decision.canSend()) {
            return;
        }
        throw new IllegalArgumentException("No send permission for mailbox");
    }

    private void ensureCanAdminMailbox(String actor, String mailbox) {
        PolicyDecision decision = evaluateMailboxPolicy(actor, mailbox);
        if (decision.canAdmin()) {
            return;
        }
        throw new IllegalArgumentException("Only mailbox owner can manage access and quotas");
    }

    private List<String> actorAliases(String actor, String mailbox) {
        String normalizedActor = normalizeMailbox(actor);
        String normalizedMailbox = normalizeMailbox(mailbox);
        Set<String> aliases = new HashSet<>();
        aliases.add(normalizedActor);
        aliases.add(normalizedMailbox);
        aliases.add(canonicalizeMailbox(normalizedMailbox, normalizedActor));
        aliases.add(canonicalizeMailbox(normalizedMailbox, localPart(normalizedActor)));
        aliases.add(localPart(normalizedActor));
        return aliases.stream().filter(v -> v != null && !v.isBlank()).toList();
    }

    private boolean isSameMailboxIdentity(String actor, String mailbox) {
        String normalizedActor = normalizeMailbox(actor);
        String normalizedMailbox = normalizeMailbox(mailbox);
        if (normalizedActor.equals(normalizedMailbox)) {
            return true;
        }
        return localPart(normalizedActor).equals(localPart(normalizedMailbox));
    }

    private String localPart(String mailbox) {
        int at = mailbox.indexOf('@');
        return at > 0 ? mailbox.substring(0, at) : mailbox;
    }

    private PolicyDecision evaluateMailboxPolicy(String actor, String mailbox) {
        String normalizedActor = normalizeMailbox(actor);
        String normalizedMailbox = normalizeMailbox(mailbox);
        if (isSameMailboxIdentity(normalizedActor, normalizedMailbox)) {
            return new PolicyDecision(
                    true,
                    true,
                    true,
                    true,
                    List.of("OWNER"),
                    List.of(),
                    "owner"
            );
        }

        boolean canRead = false;
        boolean canSend = false;
        boolean canAdmin = false;
        List<String> directRoles = new ArrayList<>();
        List<String> matchedGroups = new ArrayList<>();
        List<String> aliases = actorAliases(normalizedActor, normalizedMailbox);

        for (String alias : aliases) {
            MailboxAccess access = mailboxAccessRepository.findByMailboxAndGrantee(normalizedMailbox, alias).orElse(null);
            if (access == null) {
                continue;
            }
            canRead = canRead || access.isCanRead();
            canSend = canSend || access.isCanSend();
            canAdmin = canAdmin || access.isCanAdmin();
            directRoles.add(normalizeAccessRole(access.getAccessRole()));
        }

        List<MailboxGroup> groups = mailboxGroupRepository.findByMailboxOrderByGroupNameAsc(normalizedMailbox);
        for (MailboxGroup group : groups) {
            for (String alias : aliases) {
                if (!mailboxGroupMemberRepository.existsByGroupIdAndMemberMailbox(group.getId(), alias)) {
                    continue;
                }
                canRead = canRead || group.isCanRead();
                canSend = canSend || group.isCanSend();
                canAdmin = canAdmin || group.isCanAdmin();
                matchedGroups.add(group.getGroupName() + ":" + normalizeAccessRole(group.getAccessRole()));
                break;
            }
        }

        String decision = canAdmin ? "granted-by-admin" : (canSend ? "granted-by-send" : (canRead ? "granted-by-read" : "denied"));
        return new PolicyDecision(
                false,
                canRead,
                canSend,
                canAdmin,
                directRoles.stream().distinct().toList(),
                matchedGroups.stream().distinct().toList(),
                decision
        );
    }

    private AccessProfile resolveAccessProfile(String roleRaw, boolean canRead, boolean canSend, boolean canAdmin) {
        String role = normalizeAccessRole(roleRaw);
        return switch (role) {
            case ACCESS_ROLE_VIEWER -> new AccessProfile(true, false, false, ACCESS_ROLE_VIEWER);
            case ACCESS_ROLE_SENDER -> new AccessProfile(true, true, false, ACCESS_ROLE_SENDER);
            case ACCESS_ROLE_MANAGER -> new AccessProfile(true, true, true, ACCESS_ROLE_MANAGER);
            default -> new AccessProfile(canRead, canSend, canAdmin, inferRoleFromPermissions(canRead, canSend, canAdmin));
        };
    }

    private String inferRoleFromPermissions(boolean canRead, boolean canSend, boolean canAdmin) {
        if (canAdmin) {
            return ACCESS_ROLE_MANAGER;
        }
        if (canSend) {
            return ACCESS_ROLE_SENDER;
        }
        if (canRead) {
            return ACCESS_ROLE_VIEWER;
        }
        return ACCESS_ROLE_CUSTOM;
    }

    private String normalizeAccessRole(String role) {
        if (role == null || role.isBlank()) {
            return ACCESS_ROLE_CUSTOM;
        }
        String value = role.trim().toUpperCase(Locale.ROOT);
        if (ACCESS_ROLE_VIEWER.equals(value) || ACCESS_ROLE_SENDER.equals(value) || ACCESS_ROLE_MANAGER.equals(value) || ACCESS_ROLE_CUSTOM.equals(value)) {
            return value;
        }
        return ACCESS_ROLE_CUSTOM;
    }

    private void validateMigrationRequest(String actor, String source, String target) {
        if (source.equals(target)) {
            throw new IllegalArgumentException("Source and target mailboxes must differ");
        }
        ensureCanRead(actor, source);
        ensureCanSend(actor, target);
    }

    private String normalizeGroupName(String groupName) {
        if (groupName == null || groupName.isBlank()) {
            throw new IllegalArgumentException("Group name is required");
        }
        return groupName.trim().toLowerCase(Locale.ROOT);
    }

    private void ensureWithinQuota(String recipient, long nextMessageSize) {
        MailboxAccess quota = mailboxAccessRepository.findByMailboxAndGrantee(recipient, recipient).orElse(null);
        if (quota == null) {
            return;
        }
        if (quota.getQuotaMessages() != null) {
            long currentCount = mailMessageRepository.countByRecipient(recipient);
            if (currentCount + 1 > quota.getQuotaMessages()) {
                throw new IllegalArgumentException("Mailbox message quota exceeded: " + recipient);
            }
        }
        if (quota.getQuotaBytes() != null) {
            long currentBytes = mailMessageRepository.sumSizeBytesByRecipient(recipient);
            if (currentBytes + nextMessageSize > quota.getQuotaBytes()) {
                throw new IllegalArgumentException("Mailbox size quota exceeded: " + recipient);
            }
        }
    }

    private String normalizeMailbox(String mailbox) {
        if (mailbox == null || mailbox.isBlank()) {
            throw new IllegalArgumentException("Mailbox is required");
        }
        return mailbox.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeActor(String actor, String fallbackMailbox) {
        if (actor == null || actor.isBlank()) {
            return fallbackMailbox;
        }
        return actor.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeAddressList(String senderMailbox, String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return String.join(", ", parseRecipients(senderMailbox, raw));
    }

    private List<String> mergeRecipients(String senderMailbox, String to, String cc, String bcc) {
        List<String> all = new ArrayList<>();
        all.addAll(parseRecipients(senderMailbox, to));
        all.addAll(parseRecipients(senderMailbox, cc));
        all.addAll(parseRecipients(senderMailbox, bcc));
        return all.stream().distinct().toList();
    }

    private List<String> parseRecipients(String senderMailbox, String rawRecipients) {
        if (rawRecipients == null) {
            return List.of();
        }
        return List.of(rawRecipients.replace(";", ",").split(","))
                .stream()
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .map(value -> canonicalizeMailbox(senderMailbox, value))
                .toList();
    }

    private String canonicalizeMailbox(String senderMailbox, String value) {
        String normalized = normalizeMailbox(value);
        if (normalized.contains("@")) {
            return normalized;
        }
        int at = senderMailbox.indexOf('@');
        if (at > 0 && at < senderMailbox.length() - 1) {
            return normalized + senderMailbox.substring(at);
        }
        return normalized;
    }

    private String replaceMailboxAlias(String value, String source, String target) {
        String normalized = normalizeMailbox(value);
        return normalized.equals(source) ? target : normalized;
    }

    private String replaceMailboxAliasInList(String raw, String source, String target) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return String.join(", ", parseRecipients(target, raw).stream()
                .map(item -> item.equals(source) ? target : item)
                .toList());
    }

    private String normalizePriority(String priority) {
        if (priority == null || priority.isBlank()) {
            return "NORMAL";
        }
        String normalized = priority.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "LOW", "NORMAL", "HIGH", "URGENT" -> normalized;
            default -> "NORMAL";
        };
    }

    private long estimateMessageSize(String subject, String body) {
        String safeSubject = subject == null ? "" : subject;
        String safeBody = body == null ? "" : body;
        return safeSubject.getBytes(StandardCharsets.UTF_8).length + safeBody.getBytes(StandardCharsets.UTF_8).length;
    }

    private String serializeAttachmentIds(List<Long> ids) {
        try {
            return objectMapper.writeValueAsString(ids == null ? List.of() : ids);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Invalid attachment IDs");
        }
    }

    private List<Long> deserializeAttachmentIds(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Long>>() {});
        } catch (JsonProcessingException e) {
            return Collections.emptyList();
        }
    }

    private PreparedBody maybeCompressBody(String body) {
        if (body == null || body.isBlank()) {
            return new PreparedBody("", false);
        }
        byte[] source = body.getBytes(StandardCharsets.UTF_8);
        if (source.length < COMPRESS_THRESHOLD_BYTES) {
            return new PreparedBody(body, false);
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
                gzip.write(source);
            }
            return new PreparedBody(Base64.getEncoder().encodeToString(out.toByteArray()), true);
        } catch (Exception ex) {
            return new PreparedBody(body, false);
        }
    }

    private String decodeBody(String payload, boolean compressed) {
        if (!compressed || payload == null || payload.isBlank()) {
            return payload == null ? "" : payload;
        }
        try {
            byte[] zipped = Base64.getDecoder().decode(payload);
            try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(zipped))) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (Exception ex) {
            return payload;
        }
    }

    private void publishStatus(Long mailId, String sender, String recipient, String status, OffsetDateTime happenedAt) {
        MailStatusNotification notification = new MailStatusNotification();
        notification.setMailId(mailId);
        notification.setSender(sender);
        notification.setRecipient(recipient);
        notification.setStatus(status);
        notification.setHappenedAt(happenedAt);
        notification.setCreatedAt(OffsetDateTime.now());
        mailStatusNotificationRepository.save(notification);

        rabbitTemplate.convertAndSend(
                RabbitConfig.MAIL_EXCHANGE,
                RabbitConfig.MAIL_STATUS_ROUTING_KEY,
                new MailStatusEvent(mailId, sender, recipient, status, happenedAt)
        );
    }

    private void maybeSendStatusReceiptEmail(MailMessage message, String status, OffsetDateTime happenedAt) {
        if (message == null || !outboundRelayService.isEnabled()) {
            return;
        }
        boolean requested;
        if ("READ".equals(status)) {
            requested = message.isReadReceiptRequested();
        } else if (MESSAGE_STATUS_DELIVERED.equals(status)) {
            requested = message.isDeliveryReceiptRequested();
        } else {
            requested = false;
        }
        if (!requested) {
            return;
        }

        String senderMailbox = safe(message.getSender()).trim().toLowerCase(Locale.ROOT);
        if (senderMailbox.isBlank() || !outboundRelayService.isExternalRecipient(senderMailbox)) {
            return;
        }

        String envelopeSender = safe(message.getRecipient()).trim().toLowerCase(Locale.ROOT);
        if (envelopeSender.isBlank()) {
            envelopeSender = "no-reply@mail.local";
        }

        String subjectPrefix = "READ".equals(status) ? "Read receipt" : "Delivery receipt";
        String subject = subjectPrefix + ": " + safe(message.getSubject());
        String body = "Status: " + status + "\n"
                + "Message-Id: " + message.getId() + "\n"
                + "Original-Sender: " + safe(message.getSender()) + "\n"
                + "Original-Recipient: " + safe(message.getRecipient()) + "\n"
                + "At: " + happenedAt + "\n";

        try {
            outboundRelayService.sendExternal(envelopeSender, senderMailbox, subject, body);
            publishStatus(
                    message.getId(),
                    message.getSender(),
                    message.getRecipient(),
                    "RECEIPT_EMAIL_SENT@" + status,
                    OffsetDateTime.now()
            );
        } catch (Exception ex) {
            log.warn("Failed to send external receipt email for message {} status {}: {}", message.getId(), status, ex.getMessage());
            publishStatus(
                    message.getId(),
                    message.getSender(),
                    message.getRecipient(),
                    "RECEIPT_EMAIL_FAILED@" + status,
                    OffsetDateTime.now()
            );
        }
    }

    private void runImapImportJob(MailboxMigrationJob job) throws Exception {
        if (job.getSourceConfigJson() == null || job.getSourceConfigJson().isBlank()) {
            throw new IllegalArgumentException("IMAP migration config is empty");
        }
        ImapImportRequest cfg = objectMapper.readValue(job.getSourceConfigJson(), ImapImportRequest.class);
        appendMigrationDiagnostic(job, "CONFIG_LOADED", "INFO", "IMAP import config loaded");
        int imported = importFromRemoteImap(
                normalizeMailbox(cfg.actor()),
                normalizeMailbox(cfg.targetMailbox()),
                cfg.sourceHost(),
                cfg.sourcePort(),
                cfg.useTls(),
                cfg.allowInsecureTls(),
                cfg.username(),
                cfg.password(),
                cfg.folder(),
                cfg.limit() == null ? 200 : cfg.limit(),
                job
        );
        job.setImportedCount(imported);
        job.setStatus("DONE");
        job.setCurrentStep("COMPLETED");
        job.setFinishedAt(OffsetDateTime.now());
    }

    private void runImapToImapJob(MailboxMigrationJob job) throws Exception {
        if (job.getSourceConfigJson() == null || job.getSourceConfigJson().isBlank()) {
            throw new IllegalArgumentException("IMAP-to-IMAP migration config is empty");
        }
        ImapToImapMigrationRequest cfg = objectMapper.readValue(job.getSourceConfigJson(), ImapToImapMigrationRequest.class);
        appendMigrationDiagnostic(job, "CONFIG_LOADED", "INFO", "IMAP-to-IMAP config loaded");
        int moved = migrateRemoteImapToRemoteImap(cfg, job);
        job.setImportedCount(moved);
        job.setStatus("DONE");
        job.setCurrentStep("COMPLETED");
        job.setFinishedAt(OffsetDateTime.now());
    }

    private int migrateRemoteImapToRemoteImap(ImapToImapMigrationRequest cfg, MailboxMigrationJob job) {
        int safeLimit = Math.max(1, Math.min(cfg.limit() == null ? 200 : cfg.limit(), 5000));
        Properties srcProps = imapStoreProperties(cfg.sourceUseTls(), cfg.sourceAllowInsecureTls());
        Properties dstProps = imapStoreProperties(cfg.targetUseTls(), cfg.targetAllowInsecureTls());
        String srcProtocol = cfg.sourceUseTls() ? "imaps" : "imap";
        String dstProtocol = cfg.targetUseTls() ? "imaps" : "imap";
        String srcFolderName = cfg.sourceFolder() == null || cfg.sourceFolder().isBlank() ? "INBOX" : cfg.sourceFolder().trim();
        String dstFolderName = cfg.targetFolder() == null || cfg.targetFolder().isBlank() ? "INBOX" : cfg.targetFolder().trim();

        try (
                Store srcStore = Session.getInstance(srcProps).getStore(srcProtocol);
                Store dstStore = Session.getInstance(dstProps).getStore(dstProtocol)
        ) {
            updateMigrationStep(job, "CONNECTING_SOURCE", "INFO", "Connecting to source IMAP " + cfg.sourceHost() + ":" + cfg.sourcePort());
            srcStore.connect(cfg.sourceHost(), cfg.sourcePort(), cfg.sourceUsername(), cfg.sourcePassword());

            updateMigrationStep(job, "CONNECTING_TARGET", "INFO", "Connecting to target IMAP " + cfg.targetHost() + ":" + cfg.targetPort());
            dstStore.connect(cfg.targetHost(), cfg.targetPort(), cfg.targetUsername(), cfg.targetPassword());

            Folder srcFolder = srcStore.getFolder(srcFolderName);
            if (srcFolder == null || !srcFolder.exists()) {
                throw new IllegalArgumentException("Source folder not found: " + srcFolderName);
            }
            srcFolder.open(Folder.READ_ONLY);

            Folder dstFolder = dstStore.getFolder(dstFolderName);
            if (dstFolder == null) {
                throw new IllegalArgumentException("Target folder unavailable: " + dstFolderName);
            }
            if (!dstFolder.exists()) {
                dstFolder.create(Folder.HOLDS_MESSAGES);
            }
            dstFolder.open(Folder.READ_WRITE);
            try {
                Message[] messages = srcFolder.getMessages();
                int start = Math.max(1, messages.length - safeLimit + 1);
                int total = Math.max(messages.length - start + 1, 0);
                job.setTotalCount(total);
                job.setProcessedCount(0);
                updateMigrationStep(job, "COPYING_MESSAGES", "INFO", "Copying " + total + " messages from " + srcFolderName + " to " + dstFolderName);
                mailboxMigrationJobRepository.save(job);

                int copied = 0;
                for (int i = messages.length; i >= start; i--) {
                    Message sourceMessage = messages[i - 1];
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    sourceMessage.writeTo(out);
                    MimeMessage clone = new MimeMessage(Session.getInstance(new Properties()), new ByteArrayInputStream(out.toByteArray()));
                    dstFolder.appendMessages(new Message[]{clone});
                    copied++;
                    job.setProcessedCount(copied);
                    job.setImportedCount(copied);
                    mailboxMigrationJobRepository.save(job);
                }
                appendMigrationDiagnostic(job, "COPYING_MESSAGES", "INFO", "Copied " + copied + " message(s)");
                return copied;
            } finally {
                dstFolder.close(false);
                srcFolder.close(false);
            }
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("IMAP-to-IMAP migration failed: " + ex.getMessage());
        }
    }

    private Properties imapStoreProperties(boolean useTls, boolean allowInsecureTls) {
        String protocolPrefix = useTls ? "mail.imaps" : "mail.imap";
        Properties props = new Properties();
        props.put("mail.store.protocol", useTls ? "imaps" : "imap");
        if (useTls && allowInsecureTls) {
            props.put(protocolPrefix + ".ssl.trust", "*");
            props.put(protocolPrefix + ".ssl.checkserveridentity", "false");
        }
        if (!useTls) {
            props.put("mail.imap.starttls.enable", "true");
            props.put("mail.imap.starttls.required", "false");
            if (allowInsecureTls) {
                props.put("mail.imap.ssl.trust", "*");
                props.put("mail.imap.ssl.checkserveridentity", "false");
            }
        }
        return props;
    }

    private int importFromRemoteImap(
            String actor,
            String targetMailbox,
            String host,
            int port,
            boolean useTls,
            boolean allowInsecureTls,
            String username,
            String password,
            String folderName,
            int limit,
            MailboxMigrationJob job
    ) {
        if (host == null || host.isBlank()) throw new IllegalArgumentException("sourceHost is required");
        if (username == null || username.isBlank()) throw new IllegalArgumentException("username is required");
        if (password == null || password.isBlank()) throw new IllegalArgumentException("password is required");
        int safeLimit = Math.max(1, Math.min(limit, 5000));
        String protocol = useTls ? "imaps" : "imap";

        Properties props = new Properties();
        props.put("mail.store.protocol", protocol);
        if (useTls && allowInsecureTls) {
            props.put("mail.imaps.ssl.trust", "*");
            props.put("mail.imaps.ssl.checkserveridentity", "false");
        }
        if (!useTls) {
            props.put("mail.imap.starttls.enable", "true");
            props.put("mail.imap.starttls.required", "false");
            if (allowInsecureTls) {
                props.put("mail.imap.ssl.trust", "*");
                props.put("mail.imap.ssl.checkserveridentity", "false");
            }
        }
        Session session = Session.getInstance(props);

        try (Store store = session.getStore(protocol)) {
            if (job != null) {
                updateMigrationStep(job, "CONNECTING", "INFO", "Connecting to remote IMAP " + host + ":" + port);
            }
            store.connect(host, port, username, password);
            String mailboxFolder = (folderName == null || folderName.isBlank()) ? "INBOX" : folderName.trim();
            Folder folder = store.getFolder(mailboxFolder);
            if (folder == null || !folder.exists()) {
                throw new IllegalArgumentException("Remote folder not found: " + mailboxFolder);
            }
            folder.open(Folder.READ_ONLY);
            try {
                if (job != null) {
                    updateMigrationStep(job, "READING_HEADERS", "INFO", "Reading folder " + mailboxFolder);
                }
                Message[] messages = folder.getMessages();
                int start = Math.max(1, messages.length - safeLimit + 1);
                int imported = 0;
                int total = messages.length - start + 1;
                if (job != null) {
                    job.setTotalCount(Math.max(total, 0));
                    job.setProcessedCount(0);
                    updateMigrationStep(job, "IMPORTING_MESSAGES", "INFO", "Importing " + Math.max(total, 0) + " message(s) from " + mailboxFolder);
                    mailboxMigrationJobRepository.save(job);
                }
                for (int i = messages.length; i >= start; i--) {
                    Message msg = messages[i - 1];
                    String subject = msg.getSubject() == null ? "" : msg.getSubject();
                    String body = extractMailText(msg);
                    String sender = firstAddress(msg.getFrom(), actor);
                    String recipient = targetMailbox;
                    Date sentDate = msg.getSentDate();
                    OffsetDateTime createdAt = sentDate == null
                            ? OffsetDateTime.now()
                            : sentDate.toInstant().atOffset(ZoneOffset.UTC);

                    MailMessage importedMessage = new MailMessage();
                    importedMessage.setSender(canonicalizeMailbox(targetMailbox, sender));
                    importedMessage.setRecipient(canonicalizeMailbox(targetMailbox, recipient));
                    importedMessage.setSubject(subject.isBlank() ? "(no subject)" : subject);
                    PreparedBody payload = maybeCompressBody(body);
                    importedMessage.setBody(payload.payload());
                    importedMessage.setBodyCompressed(payload.compressed());
                    importedMessage.setStatus("IMPORTED");
                    importedMessage.setPriority("NORMAL");
                    importedMessage.setDeliveryReceiptRequested(false);
                    importedMessage.setReadReceiptRequested(false);
                    importedMessage.setReplyRequired(false);
                    importedMessage.setPgpSigned(false);
                    importedMessage.setPgpEncrypted(false);
                    importedMessage.setCreatedAt(createdAt);
                    importedMessage.setDeliveredAt(createdAt);
                    importedMessage.setReadAt(null);
                    importedMessage.setAttachmentIdsJson("[]");
                    importedMessage.setSizeBytes(estimateMessageSize(subject, body));
                    mailMessageRepository.save(importedMessage);
                    imported++;
                    if (job != null) {
                        job.setProcessedCount(imported);
                        job.setImportedCount(imported);
                        mailboxMigrationJobRepository.save(job);
                    }
                }
                if (job != null) {
                    appendMigrationDiagnostic(job, "IMPORTING_MESSAGES", "INFO", "Imported " + imported + " message(s)");
                }
                return imported;
            } finally {
                folder.close(false);
            }
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("IMAP import failed: " + ex.getMessage());
        }
    }

    private String extractMailText(Message message) {
        try {
            if (message.isMimeType("text/plain")) {
                Object content = message.getContent();
                return content == null ? "" : content.toString();
            }
            if (message.isMimeType("text/html")) {
                Object content = message.getContent();
                return content == null ? "" : stripHtml(content.toString());
            }
            if (message instanceof MimeMessage mime) {
                Object content = mime.getContent();
                if (content instanceof jakarta.mail.Multipart multipart) {
                    for (int i = 0; i < multipart.getCount(); i++) {
                        jakarta.mail.BodyPart part = multipart.getBodyPart(i);
                        if (part.isMimeType("text/plain")) {
                            Object partContent = part.getContent();
                            return partContent == null ? "" : partContent.toString();
                        }
                        if (part.isMimeType("text/html")) {
                            Object partContent = part.getContent();
                            if (partContent != null) return stripHtml(partContent.toString());
                        }
                    }
                } else if (content instanceof InputStream stream) {
                    return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
                } else if (content != null) {
                    return content.toString();
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private String stripHtml(String html) {
        String value = html == null ? "" : html;
        return value.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim();
    }

    private String firstAddress(jakarta.mail.Address[] addresses, String fallback) {
        if (addresses == null || addresses.length == 0 || addresses[0] == null) {
            return fallback;
        }
        String value = addresses[0].toString();
        int lt = value.indexOf('<');
        int gt = value.indexOf('>');
        if (lt >= 0 && gt > lt) {
            value = value.substring(lt + 1, gt);
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private String defaultAutoReplyText(String value) {
        if (value == null || value.isBlank()) {
            return "Получено автоматически. Ваше письмо принято.";
        }
        return value.trim();
    }

    private String normalizeRulesJson(String value) {
        if (value == null || value.isBlank()) {
            return "[]";
        }
        try {
            objectMapper.readTree(value);
            return value;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Некорректный JSON правил роботов");
        }
    }

    private String safeRulesJson(String value) {
        try {
            return normalizeRulesJson(value);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private List<RobotFolderRule> parseFolderRules(String json) {
        try {
            List<RobotFolderRulePayload> payload = objectMapper.readValue(
                    normalizeRulesJson(json),
                    new TypeReference<List<RobotFolderRulePayload>>() {}
            );
            List<RobotFolderRule> rules = new ArrayList<>();
            for (RobotFolderRulePayload item : payload) {
                String folder = safe(item.folder()).trim();
                if (folder.isBlank()) continue;
                List<String> keywords = splitKeywords(item.keywords());
                if (keywords.isEmpty()) continue;
                rules.add(new RobotFolderRule(folder, keywords));
            }
            return rules;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<RobotPriorityRule> parsePriorityRules(String json) {
        try {
            List<RobotPriorityRulePayload> payload = objectMapper.readValue(
                    normalizeRulesJson(json),
                    new TypeReference<List<RobotPriorityRulePayload>>() {}
            );
            List<RobotPriorityRule> rules = new ArrayList<>();
            for (RobotPriorityRulePayload item : payload) {
                String priority = normalizePriority(item.priority());
                List<String> keywords = splitKeywords(item.keywords());
                if (keywords.isEmpty()) continue;
                rules.add(new RobotPriorityRule(priority, keywords));
            }
            return rules;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<String> splitKeywords(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return List.of(raw.replace(";", ",").split(","))
                .stream()
                .map(v -> safe(v).trim().toLowerCase(Locale.ROOT))
                .filter(v -> !v.isBlank())
                .toList();
    }

    private List<String> normalizeUiFolders(List<String> folders) {
        if (folders == null || folders.isEmpty()) {
            return List.of();
        }
        return folders.stream()
                .map(this::normalizeUiFolderName)
                .filter(v -> v != null && !v.isBlank())
                .distinct()
                .toList();
    }

    private Map<String, MailboxUiMessageMetaDto> normalizeUiMessageMeta(Map<String, MailboxUiMessageMetaDto> raw) {
        if (raw == null || raw.isEmpty()) {
            return Map.of();
        }
        Map<String, MailboxUiMessageMetaDto> normalized = new LinkedHashMap<>();
        for (Map.Entry<String, MailboxUiMessageMetaDto> entry : raw.entrySet()) {
            String messageId = safe(entry.getKey()).trim();
            if (messageId.isBlank()) {
                continue;
            }
            MailboxUiMessageMetaDto value = entry.getValue();
            if (value == null) {
                continue;
            }
            String folder = normalizeUiFolderName(value.folder());
            Boolean starred = value.starred() == null ? Boolean.FALSE : value.starred();
            Boolean forceUnread = value.forceUnread() == null ? Boolean.FALSE : value.forceUnread();
            Boolean deleted = value.deleted() == null ? Boolean.FALSE : value.deleted();
            boolean hasAnyFlag = starred || forceUnread || deleted || (folder != null && !folder.isBlank());
            if (!hasAnyFlag) {
                continue;
            }
            normalized.put(messageId, new MailboxUiMessageMetaDto(starred, forceUnread, folder, deleted));
        }
        return normalized;
    }

    private String normalizeUiFolderName(String value) {
        String input = safe(value).trim().toLowerCase(Locale.ROOT);
        if (input.isBlank()) {
            return null;
        }
        if (List.of("inbox", "outbox", "drafts", "spam", "archive", "favorites", "trash").contains(input)) {
            return input;
        }
        if (input.startsWith("local:")) {
            return input;
        }
        return "local:" + input;
    }

    private String serializeUiFolders(List<String> folders) {
        try {
            return objectMapper.writeValueAsString(normalizeUiFolders(folders));
        } catch (JsonProcessingException ex) {
            return "[]";
        }
    }

    private String serializeUiMessageMeta(Map<String, MailboxUiMessageMetaDto> map) {
        try {
            return objectMapper.writeValueAsString(normalizeUiMessageMeta(map));
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    private List<String> parseUiFolders(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> parsed = objectMapper.readValue(json, new TypeReference<List<String>>() {});
            return normalizeUiFolders(parsed);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private Map<String, MailboxUiMessageMetaDto> parseUiMessageMeta(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, MailboxUiMessageMetaDto> parsed = objectMapper.readValue(
                    json,
                    new TypeReference<Map<String, MailboxUiMessageMetaDto>>() {}
            );
            return normalizeUiMessageMeta(parsed);
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private long migrationRetryBackoffSeconds(int attemptCount) {
        int boundedAttempt = Math.max(1, attemptCount);
        long multiplier = 1L << Math.min(boundedAttempt - 1, 6);
        return MIGRATION_JOB_RETRY_BASE_SECONDS * multiplier;
    }

    private void updateMigrationStep(MailboxMigrationJob job, String step, String level, String details) {
        if (job == null) {
            return;
        }
        job.setCurrentStep(step);
        appendMigrationDiagnostic(job, step, level, details);
        mailboxMigrationJobRepository.save(job);
    }

    private void appendMigrationDiagnostic(MailboxMigrationJob job, String step, String level, String details) {
        if (job == null) {
            return;
        }
        List<MigrationDiagnosticItem> diagnostics = new ArrayList<>();
        String raw = job.getDiagnosticsJson();
        if (raw != null && !raw.isBlank()) {
            try {
                diagnostics = objectMapper.readValue(raw, new TypeReference<List<MigrationDiagnosticItem>>() {});
            } catch (Exception ignored) {
                diagnostics = new ArrayList<>();
            }
        }
        diagnostics.add(new MigrationDiagnosticItem(
                OffsetDateTime.now(),
                safe(step),
                safe(level),
                shortText(safe(details), MIGRATION_DIAGNOSTICS_MAX_TEXT)
        ));
        if (diagnostics.size() > MIGRATION_DIAGNOSTICS_MAX_ITEMS) {
            diagnostics = new ArrayList<>(diagnostics.subList(diagnostics.size() - MIGRATION_DIAGNOSTICS_MAX_ITEMS, diagnostics.size()));
        }
        try {
            job.setDiagnosticsJson(objectMapper.writeValueAsString(diagnostics));
        } catch (JsonProcessingException ignored) {
        }
    }

    private String shortText(String value, int maxLength) {
        String normalized = safe(value);
        if (normalized.length() <= maxLength) {
            return normalized;
        }
        return normalized.substring(0, Math.max(0, maxLength - 3)) + "...";
    }

    private void validateRetentionPolicy(Integer archiveAfterDays, Integer purgeAfterDays) {
        if (archiveAfterDays != null && archiveAfterDays < 1) {
            throw new IllegalArgumentException("archiveAfterDays must be >= 1");
        }
        if (purgeAfterDays != null && purgeAfterDays < 1) {
            throw new IllegalArgumentException("purgeAfterDays must be >= 1");
        }
        if (archiveAfterDays != null && purgeAfterDays != null && purgeAfterDays < archiveAfterDays) {
            throw new IllegalArgumentException("purgeAfterDays must be >= archiveAfterDays");
        }
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private record MigrationDiagnosticItem(OffsetDateTime at, String step, String level, String details) {
    }

    private record RobotFolderRulePayload(String folder, String keywords) {
    }

    private record RobotPriorityRulePayload(String priority, String keywords) {
    }

    private record RobotFolderRule(String folder, List<String> keywords) {
        boolean matches(String haystack) {
            for (String keyword : keywords) {
                if (haystack.contains(keyword)) {
                    return true;
                }
            }
            return false;
        }
    }

    private record RobotPriorityRule(String priority, List<String> keywords) {
        boolean matches(String haystack) {
            for (String keyword : keywords) {
                if (haystack.contains(keyword)) {
                    return true;
                }
            }
            return false;
        }
    }

    private record AccessProfile(boolean canRead, boolean canSend, boolean canAdmin, String role) {
    }

    private record PolicyDecision(
            boolean owner,
            boolean canRead,
            boolean canSend,
            boolean canAdmin,
            List<String> matchedDirectRoles,
            List<String> matchedGroups,
            String decision
    ) {
    }

    private static final class SharedMailboxAccumulator {
        private boolean canRead;
        private boolean canSend;
        private boolean canAdmin;
        private final Set<String> sources = new HashSet<>();
    }

    private record PreparedBody(String payload, boolean compressed) {
    }

    private record RetentionRunStats(long archivedCount, long purgedCount) {
    }
}


