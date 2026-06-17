import { api, clearAuth, getAuth, isAuthorized } from "./api.js";

if (!isAuthorized()) {
  location.replace("/login.html");
}

const state = {
  ...getAuth(),
  ownMailboxes: [],
  delegatedAccess: [],
  activeMailbox: "",
  box: "inbox",
  boxCounts: {},
  items: [],
  selectedId: null,
  refreshTimerId: null,
  metaState: {
    customFoldersByMailbox: {},
    messageMetaByMailbox: {}
  },
  metaLoadedMailboxes: {},
  robotSettingsByMailbox: {},
  settings: {
    theme: "light",
    density: "comfortable",
    previewLines: "1",
    autoRefreshSeconds: 0,
    signature: ""
  },
  compose: {
    mode: "new",
    replyToMessageId: null,
    forwardOfMessageId: null,
    attachments: []
  },
  migration: {
    imapJobId: null,
    imapToImapJobId: null
  },
  linkedAccountsByMailbox: {},
  retentionDryRunHistoryByMailbox: {}
};

const mailboxRegex = /^[a-zA-Z0-9._%+\-@]+$/;
const ALL_MAILBOXES_VALUE = "__ALL_MAILBOXES__";
const THEME_LIGHT = "light";
const THEME_DARK = "dark";
const UI_META_LEGACY_STORAGE_KEY = "mailClientUiMetaState.v1";
const metaLoadPromises = new Map();
const metaPersistTimers = new Map();
const SYSTEM_BOXES = ["inbox", "outbox", "drafts", "spam", "archive", "favorites", "trash"];
const LOCAL_BOX_PREFIX = "local:";

const els = {
  userAvatar: document.getElementById("userAvatar"),
  userName: document.getElementById("userName"),
  userEmail: document.getElementById("userEmail"),
  userState: document.getElementById("userState"),
  mainMsg: document.getElementById("mainMsg"),
  listTitle: document.getElementById("listTitle"),
  listBadge: document.getElementById("listBadge"),
  boxTag: document.getElementById("boxTag"),
  list: document.getElementById("list"),
  reader: document.getElementById("reader"),
  search: document.getElementById("search"),
  inboxCount: document.getElementById("inboxCount"),
  outboxCount: document.getElementById("outboxCount"),
  draftsCount: document.getElementById("draftsCount"),
  spamCount: document.getElementById("spamCount"),
  archiveCount: document.getElementById("archiveCount"),
  favoritesCount: document.getElementById("favoritesCount"),
  trashCount: document.getElementById("trashCount"),
  sidebarComposeBtn: document.getElementById("sidebarComposeBtn"),
  openAdminPanelBtn: document.getElementById("openAdminPanelBtn"),
  localFolderName: document.getElementById("localFolderName"),
  createLocalFolderBtn: document.getElementById("createLocalFolderBtn"),
  localFoldersList: document.getElementById("localFoldersList"),
  railComposeBtn: document.getElementById("railComposeBtn"),
  railSettingsBtn: document.getElementById("railSettingsBtn"),
  composeModal: document.getElementById("composeModal"),
  composeMsg: document.getElementById("composeMsg"),
  to: document.getElementById("to"),
  subject: document.getElementById("subject"),
  body: document.getElementById("body"),
  priority: document.getElementById("priority"),
  readReceiptRequested: document.getElementById("readReceiptRequested"),
  replyRequired: document.getElementById("replyRequired"),
  pgpSignRequested: document.getElementById("pgpSignRequested"),
  pgpEncryptRequested: document.getElementById("pgpEncryptRequested"),
  files: document.getElementById("files"),
  composeAttachments: document.getElementById("composeAttachments"),
  saveDraftBtn: document.getElementById("saveDraftBtn"),
  replyBtn: document.getElementById("replyBtn"),
  replyAllBtn: document.getElementById("replyAllBtn"),
  forwardBtn: document.getElementById("forwardBtn"),
  starBtn: document.getElementById("starBtn"),
  markUnreadBtn: document.getElementById("markUnreadBtn"),
  moveToArchiveBtn: document.getElementById("moveToArchiveBtn"),
  moveToTrashBtn: document.getElementById("moveToTrashBtn"),
  deleteForeverBtn: document.getElementById("deleteForeverBtn"),
  clearTrashBtn: document.getElementById("clearTrashBtn"),
  mailboxSelect: document.getElementById("mailboxSelect"),
  settingsModal: document.getElementById("settingsModal"),
  settingsMsg: document.getElementById("settingsMsg"),
  setAppThemeLightBtn: document.getElementById("setAppThemeLightBtn"),
  setAppThemeDarkBtn: document.getElementById("setAppThemeDarkBtn"),
  settingTheme: document.getElementById("settingTheme"),
  settingDensity: document.getElementById("settingDensity"),
  settingPreviewLines: document.getElementById("settingPreviewLines"),
  settingAutoRefresh: document.getElementById("settingAutoRefresh"),
  settingSignature: document.getElementById("settingSignature"),
  delegatedMailboxes: document.getElementById("delegatedMailboxes"),
  accessGrantee: document.getElementById("accessGrantee"),
  accessRole: document.getElementById("accessRole"),
  accessCanRead: document.getElementById("accessCanRead"),
  accessCanSend: document.getElementById("accessCanSend"),
  accessCanAdmin: document.getElementById("accessCanAdmin"),
  accessQuotaMessages: document.getElementById("accessQuotaMessages"),
  accessQuotaBytesMb: document.getElementById("accessQuotaBytesMb"),
  grantAccessBtn: document.getElementById("grantAccessBtn"),
  revokeAccessBtn: document.getElementById("revokeAccessBtn"),
  refreshAccessBtn: document.getElementById("refreshAccessBtn"),
  ownedMailboxAccessList: document.getElementById("ownedMailboxAccessList"),
  mailboxQuotaMessages: document.getElementById("mailboxQuotaMessages"),
  mailboxQuotaBytesMb: document.getElementById("mailboxQuotaBytesMb"),
  saveMailboxQuotaBtn: document.getElementById("saveMailboxQuotaBtn"),
  refreshMailboxQuotaBtn: document.getElementById("refreshMailboxQuotaBtn"),
  mailboxQuotaInfo: document.getElementById("mailboxQuotaInfo"),
  retentionArchiveDays: document.getElementById("retentionArchiveDays"),
  retentionPurgeDays: document.getElementById("retentionPurgeDays"),
  saveRetentionPolicyBtn: document.getElementById("saveRetentionPolicyBtn"),
  refreshRetentionPolicyBtn: document.getElementById("refreshRetentionPolicyBtn"),
  dryRunRetentionPolicyBtn: document.getElementById("dryRunRetentionPolicyBtn"),
  retentionPolicyInfo: document.getElementById("retentionPolicyInfo"),
  retentionDryRunLog: document.getElementById("retentionDryRunLog"),
  migrationSource: document.getElementById("migrationSource"),
  migrationTarget: document.getElementById("migrationTarget"),
  migrateMailboxBtn: document.getElementById("migrateMailboxBtn"),
  migrationResult: document.getElementById("migrationResult"),
  rbacGroupName: document.getElementById("rbacGroupName"),
  rbacGroupRole: document.getElementById("rbacGroupRole"),
  rbacGroupCanRead: document.getElementById("rbacGroupCanRead"),
  rbacGroupCanSend: document.getElementById("rbacGroupCanSend"),
  rbacGroupCanAdmin: document.getElementById("rbacGroupCanAdmin"),
  rbacGroupMember: document.getElementById("rbacGroupMember"),
  saveRbacGroupBtn: document.getElementById("saveRbacGroupBtn"),
  deleteRbacGroupBtn: document.getElementById("deleteRbacGroupBtn"),
  addRbacGroupMemberBtn: document.getElementById("addRbacGroupMemberBtn"),
  removeRbacGroupMemberBtn: document.getElementById("removeRbacGroupMemberBtn"),
  refreshRbacGroupsBtn: document.getElementById("refreshRbacGroupsBtn"),
  rbacGroupsList: document.getElementById("rbacGroupsList"),
  robotSpamFilterEnabled: document.getElementById("robotSpamFilterEnabled"),
  robotAutoReplyEnabled: document.getElementById("robotAutoReplyEnabled"),
  robotAutoReplyText: document.getElementById("robotAutoReplyText"),
  robotFolderRulesEnabled: document.getElementById("robotFolderRulesEnabled"),
  robotFolderRulesJson: document.getElementById("robotFolderRulesJson"),
  robotPriorityRulesEnabled: document.getElementById("robotPriorityRulesEnabled"),
  robotPriorityRulesJson: document.getElementById("robotPriorityRulesJson"),
  saveRobotSettingsBtn: document.getElementById("saveRobotSettingsBtn"),
  refreshRobotSettingsBtn: document.getElementById("refreshRobotSettingsBtn"),
  robotSettingsResult: document.getElementById("robotSettingsResult"),
  imapSourceHost: document.getElementById("imapSourceHost"),
  imapSourcePort: document.getElementById("imapSourcePort"),
  imapUseTls: document.getElementById("imapUseTls"),
  imapAllowInsecureTls: document.getElementById("imapAllowInsecureTls"),
  imapSourceUser: document.getElementById("imapSourceUser"),
  imapSourcePassword: document.getElementById("imapSourcePassword"),
  imapSourceFolder: document.getElementById("imapSourceFolder"),
  imapSourceLimit: document.getElementById("imapSourceLimit"),
  startImapMigrationBtn: document.getElementById("startImapMigrationBtn"),
  checkImapMigrationBtn: document.getElementById("checkImapMigrationBtn"),
  imapMigrationResult: document.getElementById("imapMigrationResult"),
  imap2SourceHost: document.getElementById("imap2SourceHost"),
  imap2SourcePort: document.getElementById("imap2SourcePort"),
  imap2SourceTls: document.getElementById("imap2SourceTls"),
  imap2SourceInsecureTls: document.getElementById("imap2SourceInsecureTls"),
  imap2SourceUser: document.getElementById("imap2SourceUser"),
  imap2SourcePassword: document.getElementById("imap2SourcePassword"),
  imap2SourceFolder: document.getElementById("imap2SourceFolder"),
  imap2TargetHost: document.getElementById("imap2TargetHost"),
  imap2TargetPort: document.getElementById("imap2TargetPort"),
  imap2TargetTls: document.getElementById("imap2TargetTls"),
  imap2TargetInsecureTls: document.getElementById("imap2TargetInsecureTls"),
  imap2TargetUser: document.getElementById("imap2TargetUser"),
  imap2TargetPassword: document.getElementById("imap2TargetPassword"),
  imap2TargetFolder: document.getElementById("imap2TargetFolder"),
  imap2Limit: document.getElementById("imap2Limit"),
  startImap2MigrationBtn: document.getElementById("startImap2MigrationBtn"),
  checkImap2MigrationBtn: document.getElementById("checkImap2MigrationBtn"),
  imap2MigrationResult: document.getElementById("imap2MigrationResult"),
  linkedAccountId: document.getElementById("linkedAccountId"),
  linkedSourceHost: document.getElementById("linkedSourceHost"),
  linkedSourcePort: document.getElementById("linkedSourcePort"),
  linkedUseTls: document.getElementById("linkedUseTls"),
  linkedAllowInsecureTls: document.getElementById("linkedAllowInsecureTls"),
  linkedUsername: document.getElementById("linkedUsername"),
  linkedPassword: document.getElementById("linkedPassword"),
  linkedFolder: document.getElementById("linkedFolder"),
  linkedSyncLimit: document.getElementById("linkedSyncLimit"),
  linkedSyncIntervalMinutes: document.getElementById("linkedSyncIntervalMinutes"),
  saveLinkedAccountBtn: document.getElementById("saveLinkedAccountBtn"),
  syncLinkedAccountBtn: document.getElementById("syncLinkedAccountBtn"),
  deleteLinkedAccountBtn: document.getElementById("deleteLinkedAccountBtn"),
  refreshLinkedAccountsBtn: document.getElementById("refreshLinkedAccountsBtn"),
  linkedAccountsResult: document.getElementById("linkedAccountsResult"),
  linkedAccountsList: document.getElementById("linkedAccountsList"),
  mailContextMenu: document.getElementById("mailContextMenu")
};

const escapeHtml = (value) => (value || "")
  .replaceAll("&", "&amp;")
  .replaceAll("<", "&lt;")
  .replaceAll(">", "&gt;");

function setMessage(target, text, kind = "") {
  target.className = `msg ${kind}`;
  target.textContent = text || "";
}

function selfMailbox() {
  return state.email || state.username || "";
}

function activeMailboxKey() {
  if (state.activeMailbox && state.activeMailbox !== ALL_MAILBOXES_VALUE) {
    return state.activeMailbox;
  }
  return selfMailbox();
}

function loadLegacyMetaState() {
  try {
    const raw = localStorage.getItem(UI_META_LEGACY_STORAGE_KEY);
    if (!raw) return;
    const parsed = JSON.parse(raw);
    state.metaState = {
      customFoldersByMailbox: parsed.customFoldersByMailbox || {},
      messageMetaByMailbox: parsed.messageMetaByMailbox || {}
    };
  } catch (_) {
  }
}

function mergeMailboxMetaState(mailbox, payload) {
  const key = String(mailbox || "").trim().toLowerCase();
  if (!key) return;
  const folders = Array.isArray(payload?.customFolders)
    ? payload.customFolders.map((item) => normalizeFolderName(item)).filter(Boolean)
    : [];
  const incomingMeta = payload?.messageMetaByMessageId && typeof payload.messageMetaByMessageId === "object"
    ? payload.messageMetaByMessageId
    : {};
  const normalizedMeta = {};
  Object.entries(incomingMeta).forEach(([messageId, meta]) => {
    const id = String(messageId || "").trim();
    if (!id || !meta || typeof meta !== "object") return;
    const folder = normalizeFolderName(meta.folder || "");
    const next = {
      starred: !!meta.starred,
      forceUnread: !!meta.forceUnread,
      deleted: !!meta.deleted
    };
    if (folder) {
      next.folder = folder;
    }
    if (next.starred || next.forceUnread || next.deleted || next.folder) {
      normalizedMeta[id] = next;
    }
  });
  state.metaState.customFoldersByMailbox[key] = [...new Set(folders)];
  state.metaState.messageMetaByMailbox[key] = normalizedMeta;
}

function mailboxMetaPayload(mailbox) {
  const key = String(mailbox || "").trim().toLowerCase();
  if (!key) {
    return {
      mailbox: "",
      customFolders: [],
      messageMetaByMessageId: {}
    };
  }
  const customFolders = getCustomFolders(key);
  const byMessage = state.metaState.messageMetaByMailbox[key] || {};
  return {
    mailbox: key,
    customFolders,
    messageMetaByMessageId: byMessage
  };
}

async function ensureMailboxMetaLoaded(mailbox) {
  const key = String(mailbox || "").trim().toLowerCase();
  if (!key || state.metaLoadedMailboxes[key]) return;
  if (metaLoadPromises.has(key)) {
    await metaLoadPromises.get(key);
    return;
  }
  const loadTask = (async () => {
    const actor = selfMailbox();
    if (!actor) return;
    const legacyFolders = [...getCustomFolders(key)];
    const legacyMeta = { ...(state.metaState.messageMetaByMailbox[key] || {}) };
    try {
      const payload = await api(`/api/mails/ui-state/${encodeURIComponent(key)}?actor=${encodeURIComponent(actor)}`);
      mergeMailboxMetaState(key, payload);
      const hasServerFolders = Array.isArray(payload?.customFolders) && payload.customFolders.length > 0;
      const hasServerMeta = payload?.messageMetaByMessageId && Object.keys(payload.messageMetaByMessageId).length > 0;
      if (!hasServerFolders && !hasServerMeta && (legacyFolders.length || Object.keys(legacyMeta).length)) {
        state.metaState.customFoldersByMailbox[key] = legacyFolders;
        state.metaState.messageMetaByMailbox[key] = legacyMeta;
        queueMailboxMetaPersist(key);
      }
    } catch (_) {
    } finally {
      state.metaLoadedMailboxes[key] = true;
    }
  })();
  metaLoadPromises.set(key, loadTask);
  try {
    await loadTask;
  } finally {
    metaLoadPromises.delete(key);
  }
}

async function ensureMailboxMetaLoadedFor(mailboxes) {
  const targets = [...new Set((mailboxes || [])
    .map((item) => String(item || "").trim().toLowerCase())
    .filter(Boolean))];
  if (!targets.length) return;
  await Promise.all(targets.map((mailbox) => ensureMailboxMetaLoaded(mailbox)));
}

async function persistMailboxMeta(mailbox) {
  const key = String(mailbox || "").trim().toLowerCase();
  const actor = selfMailbox();
  if (!key || !actor) return;
  await api(`/api/mails/ui-state?actor=${encodeURIComponent(actor)}`, {
    method: "POST",
    body: JSON.stringify(mailboxMetaPayload(key))
  });
}

function queueMailboxMetaPersist(mailbox) {
  const key = String(mailbox || "").trim().toLowerCase();
  if (!key) return;
  const current = metaPersistTimers.get(key);
  if (current) {
    clearTimeout(current);
  }
  const timer = setTimeout(async () => {
    metaPersistTimers.delete(key);
    try {
      await persistMailboxMeta(key);
    } catch (_) {
    }
  }, 160);
  metaPersistTimers.set(key, timer);
}

function normalizeFolderName(value) {
  const input = String(value || "").trim().toLowerCase();
  if (!input) return "";
  if (SYSTEM_BOXES.includes(input)) return input;
  if (input.startsWith(LOCAL_BOX_PREFIX)) return input;
  return `${LOCAL_BOX_PREFIX}${input}`;
}

function getCustomFolders(mailbox = activeMailboxKey()) {
  const key = String(mailbox || "").trim().toLowerCase();
  if (!key) return [];
  return state.metaState.customFoldersByMailbox[key] || [];
}

function ensureCustomFolder(mailbox, folderName) {
  const normalized = normalizeFolderName(folderName);
  const mailboxKey = String(mailbox || "").trim().toLowerCase();
  if (!normalized || !normalized.startsWith(LOCAL_BOX_PREFIX) || !mailboxKey) return null;
  const list = getCustomFolders(mailboxKey);
  if (!list.includes(normalized)) {
    state.metaState.customFoldersByMailbox[mailboxKey] = [...list, normalized];
    queueMailboxMetaPersist(mailboxKey);
  }
  return normalized;
}

function removeCustomFolder(mailbox, folderName) {
  const mailboxKey = String(mailbox || "").trim().toLowerCase();
  if (!mailboxKey) return;
  const normalized = normalizeFolderName(folderName);
  const list = getCustomFolders(mailboxKey);
  state.metaState.customFoldersByMailbox[mailboxKey] = list.filter((item) => item !== normalized);
  const byMailbox = state.metaState.messageMetaByMailbox[mailboxKey] || {};
  Object.keys(byMailbox).forEach((key) => {
    if (byMailbox[key]?.folder === normalized) {
      delete byMailbox[key].folder;
    }
  });
  queueMailboxMetaPersist(mailboxKey);
}

function messageMetaBucket(mailbox = activeMailboxKey()) {
  const key = String(mailbox || "").trim().toLowerCase();
  if (!key) return {};
  if (!state.metaState.messageMetaByMailbox[key]) {
    state.metaState.messageMetaByMailbox[key] = {};
  }
  return state.metaState.messageMetaByMailbox[key];
}

function stableMessageId(item) {
  if (!item) return "";
  const numeric = messageNumericId(item);
  if (numeric != null) return String(numeric);
  return String(item._rowId ?? item.id ?? "");
}

function getMessageMeta(item) {
  const mailbox = String(item?._mailbox || activeMailboxKey() || "").trim().toLowerCase();
  if (!mailbox) return {};
  const id = stableMessageId(item);
  if (!id) return {};
  return messageMetaBucket(mailbox)[id] || {};
}

function setMessageMeta(item, patch) {
  const mailbox = String(item?._mailbox || activeMailboxKey() || "").trim().toLowerCase();
  const id = stableMessageId(item);
  if (!mailbox || !id) return;
  const bucket = messageMetaBucket(mailbox);
  const next = { ...(bucket[id] || {}), ...patch };
  bucket[id] = next;
  queueMailboxMetaPersist(mailbox);
}

function clearMessageMeta(item) {
  const mailbox = String(item?._mailbox || activeMailboxKey() || "").trim().toLowerCase();
  const id = stableMessageId(item);
  if (!mailbox || !id) return;
  const bucket = messageMetaBucket(mailbox);
  delete bucket[id];
  queueMailboxMetaPersist(mailbox);
}

function isLocalBox(box) {
  return String(box || "").startsWith(LOCAL_BOX_PREFIX);
}

function humanFolderName(box) {
  if (!box) return "";
  if (!isLocalBox(box)) return boxTitle(box);
  return box.slice(LOCAL_BOX_PREFIX.length) || "Локальная папка";
}

function collectOwnMailboxes() {
  const own = [];
  if (state.email) {
    own.push(state.email.trim().toLowerCase());
  }
  if (!state.email && state.username) {
    own.push(state.username.trim().toLowerCase());
  }
  return [...new Set(own.filter(Boolean))];
}

function renderMailboxOptions() {
  const options = [...new Set([
    ...state.ownMailboxes,
    ...state.delegatedAccess.map((item) => (item.mailbox || "").trim().toLowerCase()).filter(Boolean)
  ])];

  if (!options.length) {
    options.push(selfMailbox().trim().toLowerCase());
  }

  const selectable = [ALL_MAILBOXES_VALUE, ...options];
  const current = state.activeMailbox && selectable.includes(state.activeMailbox)
    ? state.activeMailbox
    : (selectable[0] || "");

  state.activeMailbox = current;
  const renderedOptions = [
    { value: ALL_MAILBOXES_VALUE, label: "Все доступные ящики" },
    ...options.map((mailbox) => ({ value: mailbox, label: mailbox }))
  ];
  els.mailboxSelect.innerHTML = renderedOptions
    .map((item) => `<option value="${escapeHtml(item.value)}">${escapeHtml(item.label)}</option>`)
    .join("");
  els.mailboxSelect.value = current;
}

function renderDelegatedMailboxes() {
  if (!state.delegatedAccess.length) {
    els.delegatedMailboxes.textContent = "Нет делегированных ящиков";
    return;
  }
  els.delegatedMailboxes.innerHTML = state.delegatedAccess.map((item) => {
    const rights = [
      item.canRead ? "чтение" : "",
      item.canSend ? "отправка" : "",
      item.canAdmin ? "админ" : ""
    ].filter(Boolean).join(", ") || "без прав";
    const sources = Array.isArray(item.sources) && item.sources.length
      ? `<br><small>${escapeHtml(item.sources.join(", "))}</small>`
      : "";
    return `<div class="att-item"><span>${escapeHtml(item.mailbox)} (${escapeHtml(rights)})${sources}</span></div>`;
  }).join("");
}

function bytesToMb(value) {
  if (value == null || Number.isNaN(Number(value))) return "";
  return Math.round((Number(value) / (1024 * 1024)) * 100) / 100;
}

function mbToBytes(value) {
  if (value == null || value === "") return null;
  const numeric = Number(value);
  if (!Number.isFinite(numeric) || numeric < 0) {
    throw new Error("Квота объема должна быть числом от 0");
  }
  return Math.round(numeric * 1024 * 1024);
}

function renderOwnedMailboxAccess(items) {
  if (!items.length) {
    els.ownedMailboxAccessList.textContent = "Нет выданных доступов";
    return;
  }
  els.ownedMailboxAccessList.innerHTML = items.map((item) => {
    const rights = [
      item.canRead ? "чтение" : "без чтения",
      item.canSend ? "отправка" : "без отправки",
      item.canAdmin ? "админ" : "без админ-доступа"
    ].join(", ");
    const role = item.accessRole || "CUSTOM";
    const quotas = [
      item.quotaMessages != null ? `лимит писем: ${item.quotaMessages}` : "лимит писем: нет",
      item.quotaBytes != null ? `лимит объема: ${bytesToMb(item.quotaBytes)} МБ` : "лимит объема: нет"
    ].join(" | ");
    return `<div class="att-item"><span>${escapeHtml(item.grantee)} (${escapeHtml(rights)}; роль: ${escapeHtml(role)})<br><small>${escapeHtml(quotas)}</small></span></div>`;
  }).join("");
}

async function loadOwnedMailboxAccess() {
  const mailbox = selectedMailboxForActions();
  if (!mailbox) {
    renderOwnedMailboxAccess([]);
    return [];
  }
  const actor = selfMailbox();
  const access = await api(`/api/mails/access/by-mailbox/${encodeURIComponent(mailbox)}?actor=${encodeURIComponent(actor)}`);
  const list = Array.isArray(access) ? access : [];
  renderOwnedMailboxAccess(list);
  return list;
}

function renderMailboxQuotaInfo(quota) {
  if (!quota) {
    els.mailboxQuotaInfo.textContent = "Квота не загружена";
    return;
  }
  const msgs = quota.quotaMessages == null
    ? `сообщения: ${quota.usedMessages} / без лимита`
    : `сообщения: ${quota.usedMessages} / ${quota.quotaMessages} (осталось ${quota.remainingMessages ?? 0})`;
  const bytesUsedMb = bytesToMb(quota.usedBytes || 0);
  const quotaMb = quota.quotaBytes == null ? null : bytesToMb(quota.quotaBytes);
  const bytesText = quotaMb == null
    ? `объем: ${bytesUsedMb} МБ / без лимита`
    : `объем: ${bytesUsedMb} МБ / ${quotaMb} МБ (осталось ${bytesToMb(quota.remainingBytes || 0)} МБ)`;
  els.mailboxQuotaInfo.innerHTML = `<div class="att-item"><span>${escapeHtml(msgs)}<br>${escapeHtml(bytesText)}</span></div>`;
}

async function loadMailboxQuota() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  if (!mailbox) {
    renderMailboxQuotaInfo(null);
    return null;
  }
  const quota = await api(`/api/mails/quota/${encodeURIComponent(mailbox)}?actor=${encodeURIComponent(actor)}`);
  els.mailboxQuotaMessages.value = quota.quotaMessages == null ? "" : String(quota.quotaMessages);
  els.mailboxQuotaBytesMb.value = quota.quotaBytes == null ? "" : String(bytesToMb(quota.quotaBytes));
  renderMailboxQuotaInfo(quota);
  return quota;
}

function renderRetentionPolicyInfo(policy) {
  if (!policy) {
    els.retentionPolicyInfo.textContent = "Retention policy не загружена";
    return;
  }
  const archive = policy.archiveAfterDays == null ? "off" : `${policy.archiveAfterDays} дн`;
  const purge = policy.purgeAfterDays == null ? "off" : `${policy.purgeAfterDays} дн`;
  const lastRunAt = policy.lastRunAt ? new Date(policy.lastRunAt).toLocaleString("ru-RU") : "нет данных";
  const lastArchived = policy.lastArchivedCount == null ? "-" : String(policy.lastArchivedCount);
  const lastPurged = policy.lastPurgedCount == null ? "-" : String(policy.lastPurgedCount);
  els.retentionPolicyInfo.innerHTML = `<div class="att-item"><span>archive: ${escapeHtml(archive)} | purge: ${escapeHtml(purge)}<br>last run: ${escapeHtml(lastRunAt)} | archived: ${escapeHtml(lastArchived)} | purged: ${escapeHtml(lastPurged)}</span></div>`;
}

function renderRetentionDryRunLog(mailbox) {
  if (!els.retentionDryRunLog) return;
  const key = String(mailbox || "").trim().toLowerCase();
  const history = key ? (state.retentionDryRunHistoryByMailbox[key] || []) : [];
  if (!history.length) {
    els.retentionDryRunLog.textContent = "Dry-run журнал пуст";
    return;
  }
  els.retentionDryRunLog.innerHTML = history.map((item) => {
    return `<div class="att-item"><span>${escapeHtml(item.at)} | archive: ${escapeHtml(String(item.archiveCandidates))} | purge: ${escapeHtml(String(item.purgeCandidates))}</span></div>`;
  }).join("");
}

function appendRetentionDryRunLog(mailbox, result) {
  const key = String(mailbox || "").trim().toLowerCase();
  if (!key) return;
  const at = result?.generatedAt
    ? new Date(result.generatedAt).toLocaleString("ru-RU")
    : new Date().toLocaleString("ru-RU");
  const archiveCandidates = Number(result?.archiveCandidates || 0);
  const purgeCandidates = Number(result?.purgeCandidates || 0);
  const next = [{ at, archiveCandidates, purgeCandidates }, ...(state.retentionDryRunHistoryByMailbox[key] || [])]
    .slice(0, 12);
  state.retentionDryRunHistoryByMailbox[key] = next;
  renderRetentionDryRunLog(key);
}

async function loadRetentionPolicy() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  if (!mailbox) {
    renderRetentionPolicyInfo(null);
    renderRetentionDryRunLog("");
    return null;
  }
  const policy = await api(`/api/mails/retention/${encodeURIComponent(mailbox)}?actor=${encodeURIComponent(actor)}`);
  els.retentionArchiveDays.value = policy.archiveAfterDays == null ? "" : String(policy.archiveAfterDays);
  els.retentionPurgeDays.value = policy.purgeAfterDays == null ? "" : String(policy.purgeAfterDays);
  renderRetentionPolicyInfo(policy);
  renderRetentionDryRunLog(mailbox);
  return policy;
}

async function dryRunRetentionPolicy() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  if (!mailbox) {
    throw new Error("Не выбран почтовый ящик");
  }
  const result = await api(`/api/mails/retention/${encodeURIComponent(mailbox)}?actor=${encodeURIComponent(actor)}&dryRun=true`);
  const archiveCandidates = Number(result.archiveCandidates || 0);
  const purgeCandidates = Number(result.purgeCandidates || 0);
  appendRetentionDryRunLog(mailbox, result);
  setMessage(
    els.settingsMsg,
    `Dry-run: archive candidates = ${archiveCandidates}, purge candidates = ${purgeCandidates}`,
    "ok"
  );
  return result;
}

function renderRbacGroups(groups) {
  if (!groups.length) {
    els.rbacGroupsList.textContent = "Группы не настроены";
    return;
  }
  els.rbacGroupsList.innerHTML = groups.map((group) => {
    const rights = [
      group.canRead ? "чтение" : "без чтения",
      group.canSend ? "отправка" : "без отправки",
      group.canAdmin ? "админ" : "без админ-доступа"
    ].join(", ");
    const role = group.accessRole || "CUSTOM";
    const members = Array.isArray(group.members) && group.members.length
      ? group.members.join(", ")
      : "участников нет";
    return `<div class="att-item"><span><b>${escapeHtml(group.groupName)}</b> (${escapeHtml(rights)}; роль: ${escapeHtml(role)})<br><small>${escapeHtml(members)}</small></span></div>`;
  }).join("");
}

async function loadRbacGroups() {
  const mailbox = selectedMailboxForActions();
  if (!mailbox) {
    renderRbacGroups([]);
    return [];
  }
  const actor = selfMailbox();
  const response = await api(`/api/mails/access/groups/${encodeURIComponent(mailbox)}?actor=${encodeURIComponent(actor)}`);
  const groups = Array.isArray(response) ? response : [];
  renderRbacGroups(groups);
  return groups;
}

function setRobotSettingsForm(data) {
  els.robotSpamFilterEnabled.value = data?.spamFilterEnabled ? "true" : "false";
  els.robotAutoReplyEnabled.value = data?.autoReplyEnabled ? "true" : "false";
  els.robotAutoReplyText.value = data?.autoReplyText || "Получено автоматически. Ваше письмо принято.";
  els.robotFolderRulesEnabled.value = data?.folderRulesEnabled ? "true" : "false";
  els.robotFolderRulesJson.value = data?.folderRulesJson || "[]";
  els.robotPriorityRulesEnabled.value = data?.priorityRulesEnabled ? "true" : "false";
  els.robotPriorityRulesJson.value = data?.priorityRulesJson || "[]";
}

async function loadRobotSettings() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  if (!mailbox) {
    return null;
  }
  const response = await api(`/api/mails/robots/${encodeURIComponent(mailbox)}?actor=${encodeURIComponent(actor)}`);
  state.robotSettingsByMailbox[mailbox] = response || {};
  setRobotSettingsForm(response || {});
  return response;
}

async function loadMailboxAccess() {
  state.ownMailboxes = collectOwnMailboxes();
  const grantee = selfMailbox();
  if (!grantee) {
    renderMailboxOptions();
    renderDelegatedMailboxes();
    return;
  }

  try {
    const access = await api(`/api/mails/shared/${encodeURIComponent(grantee)}`);
    state.delegatedAccess = Array.isArray(access) ? access : [];
  } catch (_) {
    state.delegatedAccess = [];
  }

  renderMailboxOptions();
  renderDelegatedMailboxes();
  renderLocalFolders();
}

function loadSettings() {
  try {
    const raw = localStorage.getItem("mailClientSettings");
    if (!raw) return;
    const parsed = JSON.parse(raw);
    state.settings = {
      ...state.settings,
      ...parsed,
      theme: normalizeTheme(parsed.theme),
      autoRefreshSeconds: Number(parsed.autoRefreshSeconds || 0)
    };
  } catch (_) {
  }
}

function saveSettings() {
  localStorage.setItem("mailClientSettings", JSON.stringify(state.settings));
}

function applySettings() {
  state.settings.theme = normalizeTheme(state.settings.theme);
  document.body.dataset.theme = state.settings.theme;
  document.body.dataset.density = state.settings.density;
  document.body.dataset.previewLines = state.settings.previewLines;
  if (els.settingTheme) {
    els.settingTheme.value = state.settings.theme;
  }
  updateAppThemeButtons();
  updateThemeToggleLabel();
  restartAutoRefresh();
}

function restartAutoRefresh() {
  if (state.refreshTimerId) {
    clearInterval(state.refreshTimerId);
    state.refreshTimerId = null;
  }
  if (state.settings.autoRefreshSeconds > 0) {
    state.refreshTimerId = setInterval(() => {
      loadCurrentBox();
    }, state.settings.autoRefreshSeconds * 1000);
  }
}

function fillSettingsForm() {
  els.settingTheme.value = normalizeTheme(state.settings.theme);
  updateAppThemeButtons();
  els.settingDensity.value = state.settings.density;
  els.settingPreviewLines.value = state.settings.previewLines;
  els.settingAutoRefresh.value = String(state.settings.autoRefreshSeconds);
  els.settingSignature.value = state.settings.signature;
}

function updateAppThemeButtons() {
  const theme = normalizeTheme(els.settingTheme.value || state.settings.theme);
  els.setAppThemeLightBtn?.classList.toggle("primary", theme === THEME_LIGHT);
  els.setAppThemeLightBtn?.classList.toggle("ghost", theme !== THEME_LIGHT);
  els.setAppThemeDarkBtn?.classList.toggle("primary", theme === THEME_DARK);
  els.setAppThemeDarkBtn?.classList.toggle("ghost", theme !== THEME_DARK);
}

function previewTheme(theme) {
  state.settings.theme = normalizeTheme(theme);
  saveSettings();
  applySettings();
  setMessage(els.settingsMsg, `Тема переключена: ${state.settings.theme === THEME_DARK ? "темная" : "светлая"}`, "ok");
}

function selectedItem() {
  return state.items.find((item) => item.id === state.selectedId) || null;
}

function messageNumericId(item) {
  const raw = item?._rowId ?? item?.id;
  const value = Number(raw);
  return Number.isFinite(value) ? value : null;
}

function updateComposeAttachmentView() {
  if (!state.compose.attachments.length) {
    els.composeAttachments.innerHTML = "Вложения не добавлены";
    return;
  }
  els.composeAttachments.innerHTML = state.compose.attachments
    .map((att) => `<div class="att-item"><span>${escapeHtml(att.originalFilename)} (${Math.round((att.sizeBytes || 0) / 1024)} КБ)</span><button class="btn mini" data-remove-attachment="${att.id}">Удалить</button></div>`)
    .join("");

  els.composeAttachments.querySelectorAll("[data-remove-attachment]").forEach((button) => {
    button.onclick = () => {
      const id = Number(button.dataset.removeAttachment);
      state.compose.attachments = state.compose.attachments.filter((att) => att.id !== id);
      updateComposeAttachmentView();
    };
  });
}

function resetCompose() {
  state.compose = {
    mode: "new",
    replyToMessageId: null,
    forwardOfMessageId: null,
    attachments: []
  };
  els.to.value = "";
  els.subject.value = "";
  els.body.value = "";
  els.priority.value = "NORMAL";
  els.readReceiptRequested.checked = false;
  els.replyRequired.checked = false;
  els.pgpSignRequested.checked = false;
  els.pgpEncryptRequested.checked = false;
  els.files.value = "";
  updateComposeAttachmentView();
  if (state.settings.signature?.trim()) {
    els.body.value = `\n\n${state.settings.signature.trim()}`;
  }
}

function toDisplayName() {
  return state.username || state.email || "Гость";
}

function updateProfile() {
  const name = toDisplayName();
  const initials = name
    .split(/[._\s@-]+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0].toUpperCase())
    .join("") || "?";

  els.userAvatar.textContent = initials;
  els.userName.textContent = state.username || "Гость";
  const profileMail = state.email || state.username || "";
  const activeLabel = state.activeMailbox
    ? ` | Ящик: ${state.activeMailbox === ALL_MAILBOXES_VALUE ? "все доступные" : state.activeMailbox}`
    : "";
  els.userEmail.textContent = profileMail ? `Почта: ${profileMail}${activeLabel}` : "Почта не указана";
  els.userState.textContent = `Авторизован (${state.provider || "LOCAL"})`;
}

function boxTitle(box) {
  if (box === "inbox") return "Входящие";
  if (box === "outbox") return "Отправленные";
  if (box === "drafts") return "Черновики";
  if (box === "spam") return "Спам";
  if (box === "archive") return "Архив";
  if (box === "favorites") return "Избранное";
  if (box === "trash") return "Корзина";
  if (isLocalBox(box)) return humanFolderName(box);
  return "Почта";
}

function isMailBox(box) {
  return SYSTEM_BOXES.includes(box) || isLocalBox(box);
}

function updateReaderActionAvailability(item = null) {
  const canReply = !!item && isMailBox(state.box);
  [els.replyBtn, els.replyAllBtn, els.forwardBtn].forEach((button) => {
    if (!button) return;
    button.disabled = !canReply;
    button.style.display = isMailBox(state.box) ? "inline-flex" : "none";
    button.style.opacity = canReply ? "1" : ".45";
    button.style.pointerEvents = canReply ? "auto" : "none";
  });
  if (els.clearTrashBtn) {
    els.clearTrashBtn.style.display = state.box === "trash" ? "inline-flex" : "none";
  }
}

function renderLocalFolders() {
  if (!els.localFoldersList) return;
  const mailbox = activeMailboxKey();
  const folders = getCustomFolders(mailbox);
  if (!folders.length) {
    els.localFoldersList.innerHTML = '<div class="tb-tree-placeholder">Нет локальных папок</div>';
    return;
  }
  els.localFoldersList.innerHTML = folders.map((folder) => {
    const active = state.box === folder ? "active" : "";
    const title = folder.slice(LOCAL_BOX_PREFIX.length);
    const count = state.boxCounts[folder] || 0;
    return `<div class="local-folder-row"><button class="tb-tree-item ${active}" data-local-box="${escapeHtml(folder)}"><span>${escapeHtml(title)}</span><span class="tree-count">${escapeHtml(String(count))}</span></button><button class="local-folder-delete" data-remove-local-box="${escapeHtml(folder)}" title="Удалить папку">×</button></div>`;
  }).join("");

  els.localFoldersList.querySelectorAll("[data-local-box]").forEach((button) => {
    button.addEventListener("click", () => activateBox(button.dataset.localBox));
  });
  els.localFoldersList.querySelectorAll("[data-remove-local-box]").forEach((button) => {
    button.addEventListener("click", (event) => {
      event.stopPropagation();
      const folder = button.dataset.removeLocalBox;
      removeCustomFolder(activeMailboxKey(), folder);
      if (state.box === folder) {
        state.box = "inbox";
      }
      loadCurrentBox();
    });
  });
}

function setActiveBoxButtons(box) {
  document.querySelectorAll("[data-box]").forEach((node) => {
    node.classList.toggle("active", node.dataset.box === box);
  });
}

function activateBox(box, load = true) {
  state.box = box;
  state.selectedId = null;
  setActiveBoxButtons(box);
  updateReaderActionAvailability(null);
  if (load) {
    loadCurrentBox();
  }
}

function updateCounters() {
  els.inboxCount.textContent = String(state.boxCounts.inbox || 0);
  els.outboxCount.textContent = String(state.boxCounts.outbox || 0);
  els.draftsCount.textContent = String(state.boxCounts.drafts || 0);
  if (els.spamCount) els.spamCount.textContent = String(state.boxCounts.spam || 0);
  if (els.archiveCount) els.archiveCount.textContent = String(state.boxCounts.archive || 0);
  if (els.favoritesCount) els.favoritesCount.textContent = String(state.boxCounts.favorites || 0);
  if (els.trashCount) els.trashCount.textContent = String(state.boxCounts.trash || 0);
  els.listBadge.textContent = String(state.items.length);
  renderLocalFolders();
}

function attachmentLinks(ids) {
  if (!ids?.length) {
    return "";
  }
  return `<div class="mail-attachments"><strong>Вложения:</strong><br>${ids.map((id) => `<a href="/api/attachments/${id}/download" target="_blank">Скачать вложение #${id}</a>`).join("<br>")}</div>`;
}

function mailBadges(item) {
  const badges = [];
  if (item.priority && item.priority !== "NORMAL") {
    badges.push(`Приоритет: ${item.priority}`);
  }
  if (item.replyRequired) {
    badges.push("Требуется ответ");
  }
  if (item.readReceiptRequested) {
    badges.push(item.readAt ? "Прочитано" : "Запрошено прочтение");
  }
  if (item.pgpSigned) {
    badges.push("Подписано OpenPGP");
  }
  if (item.pgpEncrypted) {
    badges.push("Зашифровано OpenPGP");
  }
  if (!badges.length) {
    return "";
  }
  return `<div class="info">${badges.map(escapeHtml).join(" | ")}</div>`;
}

function isMessageUnread(item) {
  const meta = getMessageMeta(item);
  if (meta.forceUnread) return true;
  return !item.readAt && item._baseFolder !== "outbox";
}

function renderReader(item) {
  if (!item) {
    updateReaderActionAvailability(null);
    els.reader.innerHTML = '<div class="empty">Выберите письмо в списке слева.</div>';
    return;
  }

  updateReaderActionAvailability(item);
  const meta = getMessageMeta(item);
  const side = state.box === "inbox"
    ? `От: ${item.sender || "-"}`
    : `Кому: ${item.recipient || "-"}`;
  const toLine = `Кому: ${item.recipient || "-"}`;
  const ccLine = item.cc ? `CC: ${item.cc}` : "";
  const bccLine = item.bcc ? `BCC: ${item.bcc}` : "";
  const mailboxHint = item._mailbox ? ` | Ящик: ${item._mailbox}` : "";
  const created = item.createdAt ? new Date(item.createdAt).toLocaleString("ru-RU") : "";
  const relation = [
    item.replyToMessageId ? `Ответ на #${item.replyToMessageId}` : "",
    item.forwardOfMessageId ? `Пересылка #${item.forwardOfMessageId}` : ""
  ].filter(Boolean).join(" | ");
  const metaLine = [
    meta.starred ? "Звезда" : "",
    isMessageUnread(item) ? "Не прочитано" : "Прочитано",
    item._effectiveFolder && item._effectiveFolder !== item._baseFolder ? `Папка: ${humanFolderName(item._effectiveFolder)}` : ""
  ].filter(Boolean).join(" | ");
  els.reader.innerHTML = `<div class="mail"><h3>${escapeHtml(item.subject || "Без темы")}</h3><div class="info">${escapeHtml(side)}<br>${escapeHtml(toLine)}${ccLine ? `<br>${escapeHtml(ccLine)}` : ""}${bccLine ? `<br>${escapeHtml(bccLine)}` : ""}<br>${escapeHtml(created)}${escapeHtml(mailboxHint)}${relation ? ` | ${escapeHtml(relation)}` : ""}${metaLine ? `<br>${escapeHtml(metaLine)}` : ""}</div>${mailBadges(item)}<div class="text">${escapeHtml(item.body || "")}</div>${attachmentLinks(item.attachmentIds)}</div>`;

  if ((state.box === "inbox" || state.box === "spam" || state.box === "archive" || state.box === "favorites" || state.box === "trash" || isLocalBox(state.box)) && !item.readAt) {
    const mailboxKey = item._mailbox || state.activeMailbox || selfMailbox();
    const actor = selfMailbox();
    const id = messageNumericId(item);
    if (!id) return;
    api(`/api/mails/${id}/read?recipient=${encodeURIComponent(mailboxKey)}&actor=${encodeURIComponent(actor)}`, {
      method: "POST"
    }).catch(() => {});
    if (isMessageUnread(item)) {
      setMessageMeta(item, { forceUnread: false });
    }
  }
}

function renderList() {
  const query = els.search.value.trim().toLowerCase();
  const visible = query
    ? state.items.filter((item) => JSON.stringify(item).toLowerCase().includes(query))
    : state.items;

  closeMailContextMenu();
  els.list.innerHTML = "";
  if (!visible.length) {
    els.list.innerHTML = '<div class="empty">Ничего не найдено</div>';
    renderReader(null);
    return;
  }

  visible.forEach((item) => {
    const createdSource = item.createdAt || item.happenedAt;
    const created = createdSource ? new Date(createdSource).toLocaleString("ru-RU") : "";
    const line = item._baseFolder === "inbox"
      ? `От: ${item.sender || "-"}`
      : `Кому: ${item.recipient || "-"}`;
    const mailboxTag = item._mailbox ? ` | Ящик: ${item._mailbox}` : "";
    const subject = item.subject || "Без темы";
    const preview = item.body || "";
    const unread = isMessageUnread(item);
    const starred = !!getMessageMeta(item).starred;
    const starLabel = starred ? "★ " : "";
    const unreadClass = unread ? " unread" : "";

    const row = document.createElement("article");
    row.className = `mail-item${state.selectedId === item.id ? " active" : ""}${unreadClass}`;
    row.dataset.messageId = String(item.id ?? "");
    row.innerHTML = `<div class="meta">${escapeHtml(line)}${escapeHtml(mailboxTag)} | ${escapeHtml(created)}</div><div class="subject">${escapeHtml(starLabel)}${escapeHtml(subject)}</div><div class="preview">${escapeHtml(preview)}</div>`;
    row.onclick = () => {
      state.selectedId = item.id;
      renderList();
      renderReader(item);
    };
    row.addEventListener("contextmenu", (event) => {
      event.preventDefault();
      state.selectedId = item.id;
      els.list.querySelectorAll(".mail-item.active").forEach((node) => node.classList.remove("active"));
      row.classList.add("active");
      renderReader(item);
      openMailContextMenu(event, row);
    });
    els.list.appendChild(row);
  });

  const selected = visible.find((x) => x.id === state.selectedId) || visible[0];
  state.selectedId = selected?.id || null;
  renderReader(selected);
}

function sortByDateDesc(items) {
  const resolveDate = (item) => item.createdAt || item.happenedAt || 0;
  return items.slice().sort((a, b) => new Date(resolveDate(b)) - new Date(resolveDate(a)));
}

function availableMailboxes() {
  return [...new Set([
    ...state.ownMailboxes,
    ...state.delegatedAccess.map((item) => (item.mailbox || "").trim().toLowerCase()).filter(Boolean)
  ])];
}

function selectedMailboxForActions() {
  if (state.activeMailbox && state.activeMailbox !== ALL_MAILBOXES_VALUE) {
    return state.activeMailbox;
  }
  return selfMailbox();
}

async function fetchMailbox(pathFactory, mailboxOverride = null) {
  const mailbox = mailboxOverride || state.activeMailbox || selfMailbox();
  const actor = encodeURIComponent(selfMailbox());
  const payload = await api(pathFactory(mailbox, actor));
  const items = Array.isArray(payload) ? payload : [];
  return items.map((item, idx) => ({ ...item, _mailbox: mailbox, _rowId: item.id ?? `${mailbox}:${idx}` }));
}

async function fetchAllMailboxes(pathFactory) {
  const mailboxes = availableMailboxes();
  const batches = await Promise.all(
    mailboxes.map((mailbox) => fetchMailbox(pathFactory, mailbox).catch(() => []))
  );
  return batches.flat();
}

function normalizeRowsForUi(items, prefix = "") {
  return items.map((item, index) => ({
    ...item,
    _baseFolder: prefix.replace(":", ""),
    id: `${prefix}${item._mailbox || ""}:${item._rowId || item.id || index}`
  }));
}

function parseRobotFolderRules(json) {
  try {
    const parsed = JSON.parse(json || "[]");
    return Array.isArray(parsed) ? parsed : [];
  } catch (_) {
    return [];
  }
}

function normalizeKeywords(value) {
  return String(value || "")
    .split(",")
    .map((part) => part.trim().toLowerCase())
    .filter(Boolean);
}

function detectFolderByRules(item, mailbox) {
  const settings = state.robotSettingsByMailbox[mailbox] || {};
  const text = `${item.subject || ""}\n${item.body || ""}`.toLowerCase();
  if (settings.folderRulesEnabled) {
    const rules = parseRobotFolderRules(settings.folderRulesJson);
    for (const rule of rules) {
      const keywords = normalizeKeywords(rule?.keywords);
      if (!keywords.length) continue;
      if (keywords.some((keyword) => text.includes(keyword))) {
        return normalizeFolderName(rule.folder || "");
      }
    }
  }
  if (settings.spamFilterEnabled) {
    const spamKeywords = ["viagra", "casino", "win money", "free crypto", "urgent payment", "lottery"];
    if (spamKeywords.some((keyword) => text.includes(keyword))) {
      return "spam";
    }
  }
  return "";
}

async function preloadRobotSettings(mailboxes) {
  const actor = selfMailbox();
  await Promise.all(mailboxes.map(async (mailbox) => {
    if (!mailbox || state.robotSettingsByMailbox[mailbox]) return;
    try {
      const response = await api(`/api/mails/robots/${encodeURIComponent(mailbox)}?actor=${encodeURIComponent(actor)}`);
      state.robotSettingsByMailbox[mailbox] = response || {};
    } catch (_) {
      state.robotSettingsByMailbox[mailbox] = {};
    }
  }));
}

function effectiveFolderForItem(item) {
  const meta = getMessageMeta(item);
  if (meta.deleted) return "deleted";
  if (meta.folder) return normalizeFolderName(meta.folder) || item._baseFolder || "inbox";
  if (item._baseFolder === "inbox") {
    const byRule = detectFolderByRules(item, item._mailbox);
    if (byRule) return byRule;
  }
  return item._baseFolder || "inbox";
}

function includeItemForCurrentBox(item, folder) {
  if (state.box === "favorites") {
    return !!getMessageMeta(item).starred && folder !== "trash";
  }
  if (isLocalBox(state.box)) {
    return folder === state.box;
  }
  return folder === state.box;
}

function buildBoxCounts(items, localFolders) {
  const counts = {
    inbox: 0,
    outbox: 0,
    drafts: 0,
    spam: 0,
    archive: 0,
    favorites: 0,
    trash: 0
  };
  localFolders.forEach((folder) => {
    counts[folder] = 0;
  });

  items.forEach((item) => {
    const folder = effectiveFolderForItem(item);
    if (folder === "deleted") return;
    if (!(folder in counts)) {
      counts[folder] = 0;
    }
    counts[folder] += 1;
    if (getMessageMeta(item).starred && folder !== "trash") {
      counts.favorites += 1;
    }
  });
  return counts;
}

async function loadCurrentBox() {
  if (state.box && !SYSTEM_BOXES.includes(state.box) && !isLocalBox(state.box)) {
    state.box = "inbox";
  }
  els.listTitle.textContent = boxTitle(state.box);
  els.boxTag.textContent = (isLocalBox(state.box) ? "LOCAL" : state.box.toUpperCase());

  try {
    const useAllMailboxes = state.activeMailbox === ALL_MAILBOXES_VALUE;
    const fetchByType = (type) => useAllMailboxes
      ? fetchAllMailboxes((key, actor) => `/api/mails/${type}/${encodeURIComponent(key)}?actor=${actor}`)
      : fetchMailbox((key, actor) => `/api/mails/${type}/${encodeURIComponent(key)}?actor=${actor}`);

    const [inboxRows, outboxRows, draftsRows] = await Promise.all([
      fetchByType("inbox"),
      fetchByType("outbox"),
      fetchByType("drafts")
    ]);

    const allRows = [
      ...normalizeRowsForUi(inboxRows, "inbox:"),
      ...normalizeRowsForUi(outboxRows, "outbox:"),
      ...normalizeRowsForUi(draftsRows, "drafts:")
    ];
    const mailboxes = [...new Set([
      activeMailboxKey(),
      ...allRows.map((item) => item._mailbox)
    ].filter(Boolean))];
    await ensureMailboxMetaLoadedFor(mailboxes);
    await preloadRobotSettings(mailboxes);

    const localFolders = getCustomFolders(activeMailboxKey());
    state.boxCounts = buildBoxCounts(allRows, localFolders);

    state.items = sortByDateDesc(allRows.filter((item) => {
      const folder = effectiveFolderForItem(item);
      item._effectiveFolder = folder;
      return includeItemForCurrentBox(item, folder);
    }));

    updateCounters();
    updateReaderActionAvailability(selectedItem());
    renderList();
    if (!els.mainMsg.textContent.includes("недоступна")) {
      setMessage(els.mainMsg, "Данные обновлены", "ok");
    }
  } catch (error) {
    if (error.message.includes("401") || error.message.includes("Требуется авторизация")) {
      clearAuth();
      location.replace("/login.html");
      return;
    }
    state.items = [];
    state.boxCounts = {};
    updateCounters();
    updateReaderActionAvailability(null);
    renderList();
    setMessage(els.mainMsg, error.message, "error");
    els.reader.innerHTML = `<div class="empty">${escapeHtml(error.message)}</div>`;
  }
}

function openCompose() {
  els.composeModal.classList.add("open");
  els.composeModal.setAttribute("aria-hidden", "false");
  setMessage(els.composeMsg, "");
}

function closeCompose() {
  els.composeModal.classList.remove("open");
  els.composeModal.setAttribute("aria-hidden", "true");
}

async function openSettings() {
  fillSettingsForm();
  renderDelegatedMailboxes();
  els.migrationSource.value = selectedMailboxForActions();
  els.migrationTarget.value = selfMailbox();
  els.imapSourceHost.value = els.imapSourceHost.value || "protocol-gateway-service";
  els.imapSourcePort.value = els.imapSourcePort.value || "1993";
  els.imapUseTls.value = els.imapUseTls.value || "true";
  els.imapAllowInsecureTls.value = els.imapAllowInsecureTls.value || "true";
  els.imapSourceFolder.value = els.imapSourceFolder.value || "INBOX";
  els.imapSourceLimit.value = els.imapSourceLimit.value || "200";
  els.imap2SourceHost.value = els.imap2SourceHost.value || "protocol-gateway-service";
  els.imap2SourcePort.value = els.imap2SourcePort.value || "1993";
  els.imap2SourceTls.value = els.imap2SourceTls.value || "true";
  els.imap2SourceInsecureTls.value = els.imap2SourceInsecureTls.value || "true";
  els.imap2SourceFolder.value = els.imap2SourceFolder.value || "INBOX";
  els.imap2TargetHost.value = els.imap2TargetHost.value || "protocol-gateway-service";
  els.imap2TargetPort.value = els.imap2TargetPort.value || "1993";
  els.imap2TargetTls.value = els.imap2TargetTls.value || "true";
  els.imap2TargetInsecureTls.value = els.imap2TargetInsecureTls.value || "true";
  els.imap2TargetFolder.value = els.imap2TargetFolder.value || "INBOX";
  els.imap2Limit.value = els.imap2Limit.value || "500";
  els.linkedAccountId.value = "";
  els.linkedPassword.value = "";
  els.linkedSourcePort.value = els.linkedSourcePort.value || "993";
  els.linkedUseTls.value = els.linkedUseTls.value || "true";
  els.linkedAllowInsecureTls.value = els.linkedAllowInsecureTls.value || "false";
  els.linkedFolder.value = els.linkedFolder.value || "INBOX";
  els.linkedSyncLimit.value = els.linkedSyncLimit.value || "200";
  els.linkedSyncIntervalMinutes.value = els.linkedSyncIntervalMinutes.value || "10";
  setMessage(els.migrationResult, "");
  setMessage(els.imapMigrationResult, "");
  setMessage(els.imap2MigrationResult, "");
  setMessage(els.linkedAccountsResult, "");
  setMessage(els.robotSettingsResult, "");
  els.accessRole.value = "CUSTOM";
  els.rbacGroupRole.value = "CUSTOM";
  try {
    await loadOwnedMailboxAccess();
    await loadMailboxQuota();
    await loadRetentionPolicy();
    await loadRbacGroups();
    await loadRobotSettings();
    await loadLinkedAccounts();
  } catch (error) {
    renderOwnedMailboxAccess([]);
    renderMailboxQuotaInfo(null);
    renderRetentionPolicyInfo(null);
    renderRetentionDryRunLog("");
    renderRbacGroups([]);
    setRobotSettingsForm({});
    renderLinkedAccounts([]);
    setMessage(els.settingsMsg, error.message, "error");
  }
  setMessage(els.settingsMsg, "");
  els.settingsModal.classList.add("open");
  els.settingsModal.setAttribute("aria-hidden", "false");
}

function closeSettings() {
  els.settingsModal.classList.remove("open");
  els.settingsModal.setAttribute("aria-hidden", "true");
}

function persistSettingsFromForm() {
  state.settings.theme = normalizeTheme(els.settingTheme.value);
  state.settings.density = els.settingDensity.value;
  state.settings.previewLines = els.settingPreviewLines.value;
  state.settings.autoRefreshSeconds = Number(els.settingAutoRefresh.value || "0");
  state.settings.signature = els.settingSignature.value.trim();
  saveSettings();
  applySettings();
  setMessage(els.settingsMsg, "Настройки сохранены", "ok");
}

function resetSettingsToDefaults() {
  state.settings = {
    theme: THEME_LIGHT,
    density: "comfortable",
    previewLines: "1",
    autoRefreshSeconds: 0,
    signature: ""
  };
  saveSettings();
  applySettings();
  fillSettingsForm();
  setMessage(els.settingsMsg, "Настройки сброшены", "ok");
}

function normalizeTheme(value) {
  const source = (value || "").toLowerCase().trim();
  if (source === "dark" || source === "slate") {
    return THEME_DARK;
  }
  return THEME_LIGHT;
}

function updateThemeToggleLabel() {
  if (!els.themeToggleBtn) return;
  els.themeToggleBtn.textContent = state.settings.theme === THEME_DARK
    ? "Светлая тема"
    : "Темная тема";
}

function toggleTheme() {
  state.settings.theme = state.settings.theme === THEME_DARK ? THEME_LIGHT : THEME_DARK;
  saveSettings();
  applySettings();
  if (els.settingsModal.classList.contains("open")) {
    fillSettingsForm();
  }
}

function quoteOriginal(message) {
  const created = message.createdAt ? new Date(message.createdAt).toLocaleString("ru-RU") : "";
  return `\n\n--- Исходное сообщение ---\nОт: ${message.sender || "-"}\nКому: ${message.recipient || "-"}\nДата: ${created}\nТема: ${message.subject || ""}\n\n${message.body || ""}`;
}

function prepareReply(mode) {
  const current = selectedItem();
  if (!current) {
    setMessage(els.mainMsg, "Выберите письмо для этого действия", "error");
    return;
  }
  resetCompose();
  state.compose.mode = mode;
  state.compose.replyToMessageId = messageNumericId(current);

  if (mode === "reply") {
    els.to.value = current.sender || "";
  } else if (mode === "replyAll") {
    const recipients = [...new Set([current.sender, current.recipient].filter(Boolean))];
    const withoutSelf = recipients.filter((mail) => mail !== selfMailbox() && mail !== state.activeMailbox);
    els.to.value = (withoutSelf.length ? withoutSelf : [current.sender || ""]).join(", ");
  } else if (mode === "forward") {
    state.compose.replyToMessageId = null;
    state.compose.forwardOfMessageId = messageNumericId(current);
    els.to.value = "";
  }

  const prefix = mode === "forward" ? "Fwd:" : "Re:";
  els.subject.value = current.subject?.startsWith(prefix) ? current.subject : `${prefix} ${current.subject || ""}`.trim();
  els.body.value = mode === "forward" ? quoteOriginal(current) : `\n\n${quoteOriginal(current)}`;
  els.priority.value = current.priority || "NORMAL";
  els.readReceiptRequested.checked = !!current.readReceiptRequested;
  els.replyRequired.checked = false;
  els.pgpSignRequested.checked = !!current.pgpSigned;
  els.pgpEncryptRequested.checked = false;
  openCompose();
}

function selectedItemAndAssert() {
  const item = selectedItem();
  if (!item) {
    throw new Error("Сначала выберите письмо");
  }
  return item;
}

function toggleSelectedStar() {
  try {
    const item = selectedItemAndAssert();
    const meta = getMessageMeta(item);
    setMessageMeta(item, { starred: !meta.starred });
    renderList();
    setMessage(els.mainMsg, meta.starred ? "Звезда снята" : "Добавлено в избранное", "ok");
  } catch (error) {
    setMessage(els.mainMsg, error.message, "error");
  }
}

async function toggleSelectedUnread() {
  try {
    const item = selectedItemAndAssert();
    const unread = isMessageUnread(item);
    if (unread) {
      const mailboxKey = item._mailbox || activeMailboxKey();
      const actor = selfMailbox();
      const id = messageNumericId(item);
      if (id) {
        await api(`/api/mails/${id}/read?recipient=${encodeURIComponent(mailboxKey)}&actor=${encodeURIComponent(actor)}`, {
          method: "POST"
        });
      }
      setMessageMeta(item, { forceUnread: false });
      item.readAt = item.readAt || new Date().toISOString();
      setMessage(els.mainMsg, "Отмечено как прочитанное", "ok");
    } else {
      setMessageMeta(item, { forceUnread: true });
      setMessage(els.mainMsg, "Отмечено как непрочитанное", "ok");
    }
    renderList();
  } catch (error) {
    setMessage(els.mainMsg, error.message, "error");
  }
}

function moveSelectedToFolder(folder) {
  try {
    const item = selectedItemAndAssert();
    const normalized = normalizeFolderName(folder);
    if (!normalized) {
      throw new Error("Не удалось определить папку");
    }
    if (normalized.startsWith(LOCAL_BOX_PREFIX)) {
      ensureCustomFolder(item._mailbox || activeMailboxKey(), normalized);
    }
    setMessageMeta(item, { folder: normalized, deleted: false });
    setMessage(els.mainMsg, `Письмо перемещено в "${humanFolderName(normalized)}"`, "ok");
    loadCurrentBox();
  } catch (error) {
    setMessage(els.mainMsg, error.message, "error");
  }
}

function deleteSelectedForever() {
  try {
    const item = selectedItemAndAssert();
    setMessageMeta(item, { deleted: true, starred: false, forceUnread: false });
    state.selectedId = null;
    setMessage(els.mainMsg, "Письмо удалено навсегда", "ok");
    loadCurrentBox();
  } catch (error) {
    setMessage(els.mainMsg, error.message, "error");
  }
}

function clearTrashMessages() {
  try {
    const trashItems = state.items.filter((item) => effectiveFolderForItem(item) === "trash");
    if (!trashItems.length) {
      setMessage(els.mainMsg, "Корзина уже пуста", "ok");
      return;
    }
    trashItems.forEach((item) => {
      setMessageMeta(item, { deleted: true, starred: false, forceUnread: false });
    });
    state.selectedId = null;
    setMessage(els.mainMsg, `Корзина очищена: ${trashItems.length} писем`, "ok");
    loadCurrentBox();
  } catch (error) {
    setMessage(els.mainMsg, error.message, "error");
  }
}

function openMailContextMenu(event, row) {
  if (!els.mailContextMenu) return;
  closeMailContextMenu();
  row.classList.add("context-open");
  els.mailContextMenu.classList.add("open");
  els.mailContextMenu.setAttribute("aria-hidden", "false");
  const menuRect = { width: 220, height: 280 };
  const left = Math.max(8, Math.min(event.clientX, window.innerWidth - menuRect.width - 8));
  const top = Math.max(8, Math.min(event.clientY, window.innerHeight - menuRect.height - 8));
  els.mailContextMenu.style.left = `${left}px`;
  els.mailContextMenu.style.top = `${top}px`;
}

function closeMailContextMenu() {
  document.querySelectorAll(".mail-item.context-open").forEach((node) => node.classList.remove("context-open"));
  if (!els.mailContextMenu) return;
  els.mailContextMenu.classList.remove("open");
  els.mailContextMenu.setAttribute("aria-hidden", "true");
}

function executeContextMenuAction(action) {
  closeMailContextMenu();
  switch (action) {
    case "reply":
      prepareReply("reply");
      break;
    case "replyAll":
      prepareReply("replyAll");
      break;
    case "forward":
      prepareReply("forward");
      break;
    case "star":
      toggleSelectedStar();
      break;
    case "unread":
      toggleSelectedUnread();
      break;
    case "archive":
      moveSelectedToFolder("archive");
      break;
    case "trash":
      moveSelectedToFolder("trash");
      break;
    case "deleteForever":
      deleteSelectedForever();
      break;
    default:
      break;
  }
}

function createLocalFolderFromInput() {
  const value = (els.localFolderName?.value || "").trim();
  if (!value) return;
  const mailbox = activeMailboxKey();
  if (!mailbox) {
    setMessage(els.mainMsg, "Не выбран ящик для локальной папки", "error");
    return;
  }
  const folder = ensureCustomFolder(mailbox, value);
  if (!folder) {
    setMessage(els.mainMsg, "Не удалось создать папку", "error");
    return;
  }
  els.localFolderName.value = "";
  activateBox(folder);
}

async function uploadFiles(files) {
  if (!files.length) {
    return;
  }
  const owner = state.activeMailbox || selfMailbox();
  for (const file of files) {
    const form = new FormData();
    form.append("file", file);
    const uploaded = await api(`/api/attachments/upload?owner=${encodeURIComponent(owner)}`, {
      method: "POST",
      body: form
    });
    state.compose.attachments.push(uploaded);
  }
  updateComposeAttachmentView();
  setMessage(els.composeMsg, "Вложения загружены", "ok");
}

async function sendMail(saveAsDraft = false) {
  try {
    const senderMailbox = selectedMailboxForActions();
    if (!senderMailbox) {
      throw new Error("Не удалось определить ящик отправителя");
    }
    const recipient = els.to.value.trim();
    const subject = els.subject.value.trim();
    const body = els.body.value.trim();
    const priority = els.priority.value;
    const readReceiptRequested = !!els.readReceiptRequested.checked;
    const replyRequired = !!els.replyRequired.checked;
    const pgpSignRequested = !!els.pgpSignRequested.checked;
    const pgpEncryptRequested = !!els.pgpEncryptRequested.checked;

    if (!saveAsDraft && (!recipient || !subject || !body)) {
      throw new Error("Заполните все поля письма");
    }
    const recipients = recipient
      .replaceAll(";", ",")
      .split(",")
      .map((item) => item.trim())
      .filter(Boolean);
    if (!saveAsDraft && (!recipients.length || recipients.some((mail) => !mailboxRegex.test(mail)))) {
      throw new Error("Укажите корректные адреса получателей (email или логин ящика)");
    }

    await api("/api/mails", {
      method: "POST",
      body: JSON.stringify({
        actor: selfMailbox(),
        sender: senderMailbox,
        recipient: recipients.join(", ") || senderMailbox,
        subject: subject || "(черновик)",
        body: body || " ",
        attachmentIds: state.compose.attachments.map((att) => att.id),
        replyToMessageId: state.compose.replyToMessageId,
        forwardOfMessageId: state.compose.forwardOfMessageId,
        priority,
        deliveryReceiptRequested: true,
        readReceiptRequested,
        replyRequired,
        pgpSignRequested,
        pgpEncryptRequested,
        saveAsDraft
      })
    });

    setMessage(els.composeMsg, saveAsDraft ? "Черновик сохранен" : "Письмо отправлено", "ok");
    resetCompose();

    if (state.box === "outbox" || state.box === "drafts") {
      await loadCurrentBox();
    }
  } catch (error) {
    setMessage(els.composeMsg, error.message, "error");
  }
}

async function grantMailboxAccess() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  const grantee = els.accessGrantee.value.trim().toLowerCase();
  if (!mailbox || !grantee) {
    throw new Error("Укажите почту получателя доступа");
  }
  const canRead = els.accessCanRead.value === "true";
  const canSend = els.accessCanSend.value === "true";
  const canAdmin = els.accessCanAdmin.value === "true";
  const accessRole = (els.accessRole.value || "CUSTOM").toUpperCase();
  const quotaMessages = els.accessQuotaMessages.value.trim() === "" ? null : Number(els.accessQuotaMessages.value);
  if (quotaMessages != null && (!Number.isInteger(quotaMessages) || quotaMessages < 0)) {
    throw new Error("Квота сообщений должна быть целым числом от 0");
  }
  const quotaBytes = mbToBytes(els.accessQuotaBytesMb.value.trim());

  await api(`/api/mails/access?actor=${encodeURIComponent(actor)}`, {
    method: "POST",
    body: JSON.stringify({
      mailbox,
      grantee,
      canRead,
      canSend,
      canAdmin,
      accessRole,
      quotaMessages,
      quotaBytes
    })
  });
  await loadOwnedMailboxAccess();
  setMessage(els.settingsMsg, "Права обновлены", "ok");
}

async function revokeMailboxAccess() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  const grantee = els.accessGrantee.value.trim().toLowerCase();
  if (!mailbox || !grantee) {
    throw new Error("Укажите почту, у которой нужно отозвать доступ");
  }
  await api(`/api/mails/access/revoke?mailbox=${encodeURIComponent(mailbox)}&grantee=${encodeURIComponent(grantee)}&actor=${encodeURIComponent(actor)}`, {
    method: "POST"
  });
  await loadOwnedMailboxAccess();
  setMessage(els.settingsMsg, "Доступ отозван", "ok");
}

async function saveMailboxQuota() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  if (!mailbox) {
    throw new Error("Не выбран почтовый ящик");
  }
  const quotaMessages = els.mailboxQuotaMessages.value.trim() === "" ? null : Number(els.mailboxQuotaMessages.value);
  if (quotaMessages != null && (!Number.isInteger(quotaMessages) || quotaMessages < 0)) {
    throw new Error("Лимит сообщений должен быть целым числом от 0");
  }
  const quotaBytes = mbToBytes(els.mailboxQuotaBytesMb.value.trim());
  const updated = await api(`/api/mails/quota?actor=${encodeURIComponent(actor)}`, {
    method: "POST",
    body: JSON.stringify({
      mailbox,
      quotaMessages,
      quotaBytes
    })
  });
  renderMailboxQuotaInfo(updated);
  setMessage(els.settingsMsg, "Квота сохранена", "ok");
}

async function saveRetentionPolicy() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  if (!mailbox) {
    throw new Error("Не выбран почтовый ящик");
  }
  const archiveAfterDays = els.retentionArchiveDays.value.trim() === "" ? null : Number(els.retentionArchiveDays.value);
  const purgeAfterDays = els.retentionPurgeDays.value.trim() === "" ? null : Number(els.retentionPurgeDays.value);
  if (archiveAfterDays != null && (!Number.isInteger(archiveAfterDays) || archiveAfterDays < 1)) {
    throw new Error("archiveAfterDays должен быть целым числом >= 1");
  }
  if (purgeAfterDays != null && (!Number.isInteger(purgeAfterDays) || purgeAfterDays < 1)) {
    throw new Error("purgeAfterDays должен быть целым числом >= 1");
  }
  const updated = await api(`/api/mails/retention?actor=${encodeURIComponent(actor)}`, {
    method: "POST",
    body: JSON.stringify({
      mailbox,
      archiveAfterDays,
      purgeAfterDays
    })
  });
  renderRetentionPolicyInfo(updated);
  setMessage(els.settingsMsg, "Retention policy сохранена", "ok");
}

async function migrateMailbox() {
  const actor = selfMailbox();
  const sourceMailbox = els.migrationSource.value.trim().toLowerCase();
  const targetMailbox = els.migrationTarget.value.trim().toLowerCase();
  if (!sourceMailbox || !targetMailbox) {
    throw new Error("Укажите исходный и целевой ящики");
  }
  if (sourceMailbox === ALL_MAILBOXES_VALUE.toLowerCase()) {
    throw new Error("Для миграции выберите конкретный исходный ящик");
  }
  const response = await api("/api/mails/migrate", {
    method: "POST",
    body: JSON.stringify({ actor, sourceMailbox, targetMailbox })
  });
  setMessage(
    els.migrationResult,
    `Миграция завершена: ${response.importedMessages ?? 0} сообщений (${response.sourceMailbox} -> ${response.targetMailbox})`,
    "ok"
  );
}

async function saveRbacGroup() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  const groupName = els.rbacGroupName.value.trim().toLowerCase();
  if (!mailbox || !groupName) {
    throw new Error("Укажите mailbox и название группы");
  }
  const canRead = els.rbacGroupCanRead.value === "true";
  const canSend = els.rbacGroupCanSend.value === "true";
  const canAdmin = els.rbacGroupCanAdmin.value === "true";
  const accessRole = (els.rbacGroupRole.value || "CUSTOM").toUpperCase();
  await api(`/api/mails/access/groups?actor=${encodeURIComponent(actor)}`, {
    method: "POST",
    body: JSON.stringify({ mailbox, groupName, canRead, canSend, canAdmin, accessRole })
  });
  await loadRbacGroups();
  setMessage(els.settingsMsg, "Группа сохранена", "ok");
}

async function deleteRbacGroup() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  const groupName = els.rbacGroupName.value.trim().toLowerCase();
  if (!mailbox || !groupName) {
    throw new Error("Укажите название группы для удаления");
  }
  await api(`/api/mails/access/groups/delete?mailbox=${encodeURIComponent(mailbox)}&groupName=${encodeURIComponent(groupName)}&actor=${encodeURIComponent(actor)}`, {
    method: "POST"
  });
  await loadRbacGroups();
  setMessage(els.settingsMsg, "Группа удалена", "ok");
}

async function addRbacGroupMember() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  const groupName = els.rbacGroupName.value.trim().toLowerCase();
  const memberMailbox = els.rbacGroupMember.value.trim().toLowerCase();
  if (!mailbox || !groupName || !memberMailbox) {
    throw new Error("Укажите группу и участника");
  }
  await api(`/api/mails/access/groups/member?actor=${encodeURIComponent(actor)}`, {
    method: "POST",
    body: JSON.stringify({ mailbox, groupName, memberMailbox })
  });
  await loadRbacGroups();
  setMessage(els.settingsMsg, "Участник добавлен в группу", "ok");
}

async function removeRbacGroupMember() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  const groupName = els.rbacGroupName.value.trim().toLowerCase();
  const memberMailbox = els.rbacGroupMember.value.trim().toLowerCase();
  if (!mailbox || !groupName || !memberMailbox) {
    throw new Error("Укажите группу и участника");
  }
  await api(`/api/mails/access/groups/member/revoke?mailbox=${encodeURIComponent(mailbox)}&groupName=${encodeURIComponent(groupName)}&member=${encodeURIComponent(memberMailbox)}&actor=${encodeURIComponent(actor)}`, {
    method: "POST"
  });
  await loadRbacGroups();
  setMessage(els.settingsMsg, "Участник удален из группы", "ok");
}

async function saveRobotSettings() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  if (!mailbox) {
    throw new Error("Не удалось определить ящик для настроек роботов");
  }
  const body = {
    mailbox,
    spamFilterEnabled: els.robotSpamFilterEnabled.value === "true",
    autoReplyEnabled: els.robotAutoReplyEnabled.value === "true",
    autoReplyText: els.robotAutoReplyText.value.trim(),
    folderRulesEnabled: els.robotFolderRulesEnabled.value === "true",
    folderRulesJson: els.robotFolderRulesJson.value.trim() || "[]",
    priorityRulesEnabled: els.robotPriorityRulesEnabled.value === "true",
    priorityRulesJson: els.robotPriorityRulesJson.value.trim() || "[]"
  };
  let parsed;
  try {
    JSON.parse(body.folderRulesJson);
    JSON.parse(body.priorityRulesJson);
    parsed = body;
  } catch (_) {
    throw new Error("JSON правил роботов некорректный");
  }
  const response = await api(`/api/mails/robots?actor=${encodeURIComponent(actor)}`, {
    method: "POST",
    body: JSON.stringify(parsed)
  });
  state.robotSettingsByMailbox[mailbox] = response || parsed;
  setRobotSettingsForm(response || body);
  setMessage(els.robotSettingsResult, "Настройки роботов сохранены", "ok");
}

async function startImapMigration() {
  const actor = selfMailbox();
  const targetMailbox = selectedMailboxForActions();
  const sourceHost = els.imapSourceHost.value.trim();
  const sourcePort = Number(els.imapSourcePort.value || "0");
  const useTls = els.imapUseTls.value === "true";
  const allowInsecureTls = els.imapAllowInsecureTls.value === "true";
  const username = els.imapSourceUser.value.trim();
  const password = els.imapSourcePassword.value;
  const folder = els.imapSourceFolder.value.trim() || "INBOX";
  const limit = Number(els.imapSourceLimit.value || "200");

  if (!targetMailbox || !sourceHost || !sourcePort || !username || !password) {
    throw new Error("Заполните host/port/login/password для IMAP-миграции");
  }

  const response = await api("/api/mails/migrate/imap/async", {
    method: "POST",
    body: JSON.stringify({
      actor,
      targetMailbox,
      sourceHost,
      sourcePort,
      useTls,
      allowInsecureTls,
      username,
      password,
      folder,
      limit
    })
  });
  state.migration.imapJobId = response.id;
  setMessage(
    els.imapMigrationResult,
    `IMAP-миграция запущена, job #${response.id}. Статус: ${response.status}`,
    "ok"
  );
}

async function checkImapMigration() {
  const actor = selfMailbox();
  const jobId = state.migration.imapJobId;
  if (!jobId) {
    throw new Error("Сначала запустите IMAP-миграцию");
  }
  const response = await api(`/api/mails/migrate/jobs/${jobId}?actor=${encodeURIComponent(actor)}`);
  const text = formatMigrationJobStatus(response);
  setMessage(els.imapMigrationResult, text, response.status === "FAILED" ? "error" : "ok");
}

async function startImapToImapMigration() {
  const actor = selfMailbox();
  const sourceHost = els.imap2SourceHost.value.trim();
  const sourcePort = Number(els.imap2SourcePort.value || "0");
  const sourceUseTls = els.imap2SourceTls.value === "true";
  const sourceAllowInsecureTls = els.imap2SourceInsecureTls.value === "true";
  const sourceUsername = els.imap2SourceUser.value.trim();
  const sourcePassword = els.imap2SourcePassword.value;
  const sourceFolder = els.imap2SourceFolder.value.trim() || "INBOX";

  const targetHost = els.imap2TargetHost.value.trim();
  const targetPort = Number(els.imap2TargetPort.value || "0");
  const targetUseTls = els.imap2TargetTls.value === "true";
  const targetAllowInsecureTls = els.imap2TargetInsecureTls.value === "true";
  const targetUsername = els.imap2TargetUser.value.trim();
  const targetPassword = els.imap2TargetPassword.value;
  const targetFolder = els.imap2TargetFolder.value.trim() || "INBOX";
  const limit = Number(els.imap2Limit.value || "500");

  if (!sourceHost || !sourcePort || !sourceUsername || !sourcePassword || !targetHost || !targetPort || !targetUsername || !targetPassword) {
    throw new Error("Заполните source/target host, port, login, password для IMAP-to-IMAP");
  }

  const response = await api("/api/mails/migrate/imap-to-imap/async", {
    method: "POST",
    body: JSON.stringify({
      actor,
      sourceHost,
      sourcePort,
      sourceUseTls,
      sourceAllowInsecureTls,
      sourceUsername,
      sourcePassword,
      sourceFolder,
      targetHost,
      targetPort,
      targetUseTls,
      targetAllowInsecureTls,
      targetUsername,
      targetPassword,
      targetFolder,
      limit
    })
  });

  state.migration.imapToImapJobId = response.id;
  setMessage(
    els.imap2MigrationResult,
    `IMAP-to-IMAP запущена, job #${response.id}. Статус: ${response.status}`,
    "ok"
  );
}

async function checkImapToImapMigration() {
  const actor = selfMailbox();
  const jobId = state.migration.imapToImapJobId;
  if (!jobId) {
    throw new Error("Сначала запустите IMAP-to-IMAP миграцию");
  }
  const response = await api(`/api/mails/migrate/jobs/${jobId}?actor=${encodeURIComponent(actor)}`);
  const text = formatMigrationJobStatus(response);
  setMessage(els.imap2MigrationResult, text, response.status === "FAILED" ? "error" : "ok");
}

function selectedLinkedAccountId() {
  const raw = (els.linkedAccountId?.value || "").trim();
  if (!raw) return null;
  const value = Number(raw);
  if (!Number.isInteger(value) || value <= 0) {
    throw new Error("ID linked-аккаунта должен быть положительным числом");
  }
  return value;
}

function renderLinkedAccounts(accounts) {
  const list = Array.isArray(accounts) ? accounts : [];
  const mailbox = selectedMailboxForActions();
  if (!els.linkedAccountsList) return;
  if (!list.length) {
    els.linkedAccountsList.innerHTML = "Linked-аккаунты не настроены";
    return;
  }
  els.linkedAccountsList.innerHTML = list.map((item) => {
    const status = item.enabled ? "enabled" : "disabled";
    const lastSync = item.lastSyncAt ? new Date(item.lastSyncAt).toLocaleString("ru-RU") : "никогда";
    const imported = Number(item.lastImportedCount || 0);
    const error = item.lastError ? ` | ошибка: ${escapeHtml(item.lastError)}` : "";
    return `<button class="attach-chip" data-linked-id="${item.id}" title="Выбрать linked-аккаунт #${item.id}">#${item.id} ${escapeHtml(item.username)}@${escapeHtml(item.sourceHost)}:${escapeHtml(String(item.sourcePort))} | ${escapeHtml(status)} | last sync: ${escapeHtml(lastSync)} | imported: ${escapeHtml(String(imported))}${error}</button>`;
  }).join("");
  els.linkedAccountsList.querySelectorAll("[data-linked-id]").forEach((button) => {
    button.onclick = () => {
      const id = Number(button.dataset.linkedId);
      const selected = list.find((item) => Number(item.id) === id);
      if (!selected) return;
      els.linkedAccountId.value = String(selected.id);
      els.linkedSourceHost.value = selected.sourceHost || "";
      els.linkedSourcePort.value = String(selected.sourcePort || 993);
      els.linkedUseTls.value = selected.useTls ? "true" : "false";
      els.linkedAllowInsecureTls.value = selected.allowInsecureTls ? "true" : "false";
      els.linkedUsername.value = selected.username || "";
      els.linkedPassword.value = "";
      els.linkedFolder.value = selected.folder || "INBOX";
      els.linkedSyncLimit.value = String(selected.syncLimit || 200);
      els.linkedSyncIntervalMinutes.value = String(selected.syncIntervalMinutes || 10);
      setMessage(els.linkedAccountsResult, `Выбран linked-аккаунт #${selected.id} для mailbox ${mailbox}`, "ok");
    };
  });
}

async function loadLinkedAccounts() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  if (!mailbox) {
    renderLinkedAccounts([]);
    return;
  }
  const data = await api(`/api/mails/linked-accounts/${encodeURIComponent(mailbox)}?actor=${encodeURIComponent(actor)}`);
  state.linkedAccountsByMailbox[mailbox] = Array.isArray(data) ? data : [];
  renderLinkedAccounts(state.linkedAccountsByMailbox[mailbox]);
}

async function saveLinkedAccount() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  if (!mailbox) {
    throw new Error("Не выбран mailbox для linked-аккаунта");
  }
  const id = selectedLinkedAccountId();
  const sourceHost = els.linkedSourceHost.value.trim();
  const sourcePort = Number(els.linkedSourcePort.value || "0");
  const useTls = els.linkedUseTls.value === "true";
  const allowInsecureTls = els.linkedAllowInsecureTls.value === "true";
  const username = els.linkedUsername.value.trim();
  const password = els.linkedPassword.value;
  const folder = els.linkedFolder.value.trim() || "INBOX";
  const syncLimit = Number(els.linkedSyncLimit.value || "200");
  const syncIntervalMinutes = Number(els.linkedSyncIntervalMinutes.value || "10");
  if (!sourceHost || !sourcePort || !username || !password) {
    throw new Error("Заполните host/port/login/password linked-аккаунта");
  }
  const body = {
    id,
    mailbox,
    sourceHost,
    sourcePort,
    useTls,
    allowInsecureTls,
    username,
    password,
    folder,
    syncLimit,
    syncIntervalMinutes,
    enabled: true
  };
  const response = await api(`/api/mails/linked-accounts?actor=${encodeURIComponent(actor)}`, {
    method: "POST",
    body: JSON.stringify(body)
  });
  els.linkedAccountId.value = String(response.id || "");
  els.linkedPassword.value = "";
  await loadLinkedAccounts();
  setMessage(els.linkedAccountsResult, `Linked-аккаунт #${response.id} сохранен`, "ok");
}

async function syncLinkedAccountNow() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  const id = selectedLinkedAccountId();
  if (!mailbox || !id) {
    throw new Error("Выберите linked-аккаунт для синхронизации");
  }
  const limitRaw = (els.linkedSyncLimit.value || "").trim();
  const suffix = limitRaw ? `&limit=${encodeURIComponent(limitRaw)}` : "";
  const response = await api(`/api/mails/linked-accounts/${encodeURIComponent(mailbox)}/sync/${id}?actor=${encodeURIComponent(actor)}${suffix}`, {
    method: "POST"
  });
  await loadCurrentBox();
  await loadLinkedAccounts();
  setMessage(els.linkedAccountsResult, `Sync завершен: imported ${response.lastImportedCount || 0}`, "ok");
}

async function deleteLinkedAccount() {
  const mailbox = selectedMailboxForActions();
  const actor = selfMailbox();
  const id = selectedLinkedAccountId();
  if (!mailbox || !id) {
    throw new Error("Выберите linked-аккаунт для удаления");
  }
  await api(`/api/mails/linked-accounts/${encodeURIComponent(mailbox)}/delete/${id}?actor=${encodeURIComponent(actor)}`, {
    method: "POST"
  });
  els.linkedAccountId.value = "";
  els.linkedPassword.value = "";
  await loadLinkedAccounts();
  setMessage(els.linkedAccountsResult, `Linked-аккаунт #${id} удален`, "ok");
}

function formatMigrationJobStatus(response) {
  const progress = response.totalCount
    ? `${response.processedCount || 0}/${response.totalCount}`
    : `${response.processedCount || 0}`;
  const attempts = `${response.attemptCount || 0}/${response.maxAttempts || "-"}`;
  const retryAt = response.nextRunAt ? ` | след. попытка: ${new Date(response.nextRunAt).toLocaleString("ru-RU")}` : "";
  let diag = "";
  if (response.diagnosticsJson) {
    try {
      const items = JSON.parse(response.diagnosticsJson);
      if (Array.isArray(items) && items.length) {
        const last = items[items.length - 1];
        const details = last?.details ? ` (${last.details})` : "";
        diag = ` | diag: ${last?.step || "-"} ${last?.level || ""}${details}`;
      }
    } catch (_) {
    }
  }
  const error = response.errorMessage ? ` | ошибка: ${response.errorMessage}` : "";
  const errorStep = response.lastErrorStep ? ` | шаг ошибки: ${response.lastErrorStep}` : "";
  return `Job #${response.id} [${response.jobType}] ${response.status} | шаг: ${response.currentStep || "-"} | прогресс: ${progress} | импорт: ${response.importedCount || 0} | попытки: ${attempts}${retryAt}${error}${errorStep}${diag}`;
}

document.querySelectorAll("[data-box]").forEach((button) => {
  button.addEventListener("click", () => {
    activateBox(button.dataset.box);
  });
});

document.getElementById("refreshBtn").onclick = () => loadCurrentBox();
if (els.openAdminPanelBtn) {
  els.openAdminPanelBtn.onclick = () => {
    location.href = "/admin.html";
  };
}
if (els.createLocalFolderBtn) {
  els.createLocalFolderBtn.onclick = () => createLocalFolderFromInput();
}
if (els.localFolderName) {
  els.localFolderName.addEventListener("keydown", (event) => {
    if (event.key === "Enter") {
      event.preventDefault();
      createLocalFolderFromInput();
    }
  });
}
els.mailboxSelect.onchange = async () => {
  state.activeMailbox = els.mailboxSelect.value;
  state.selectedId = null;
  updateProfile();
  await loadCurrentBox();
  if (els.settingsModal.classList.contains("open")) {
    els.migrationSource.value = selectedMailboxForActions();
    try {
      await loadOwnedMailboxAccess();
      await loadMailboxQuota();
      await loadRetentionPolicy();
      await loadRbacGroups();
      await loadLinkedAccounts();
    } catch (_) {
      renderOwnedMailboxAccess([]);
      renderMailboxQuotaInfo(null);
      renderRetentionPolicyInfo(null);
      renderRetentionDryRunLog("");
      renderRbacGroups([]);
      renderLinkedAccounts([]);
    }
  }
};
document.getElementById("logoutBtn").onclick = () => {
  clearAuth();
  location.replace("/login.html");
};
document.getElementById("openComposeBtn").onclick = () => {
  resetCompose();
  openCompose();
};
if (els.sidebarComposeBtn) {
  els.sidebarComposeBtn.onclick = () => {
    resetCompose();
    openCompose();
  };
}
if (els.railComposeBtn) {
  els.railComposeBtn.onclick = () => {
    resetCompose();
    openCompose();
  };
}
document.getElementById("closeComposeBtn").onclick = closeCompose;
document.getElementById("sendBtn").onclick = () => sendMail(false);
els.saveDraftBtn.onclick = () => sendMail(true);
document.getElementById("openSettingsBtn").onclick = () => openSettings();
if (els.railSettingsBtn) {
  els.railSettingsBtn.onclick = () => openSettings();
}
document.getElementById("closeSettingsBtn").onclick = closeSettings;
document.getElementById("saveSettingsBtn").onclick = persistSettingsFromForm;
document.getElementById("resetSettingsBtn").onclick = resetSettingsToDefaults;
if (els.setAppThemeLightBtn && els.setAppThemeDarkBtn) {
  els.setAppThemeLightBtn.onclick = () => {
    previewTheme(THEME_LIGHT);
  };
  els.setAppThemeDarkBtn.onclick = () => {
    previewTheme(THEME_DARK);
  };
}
els.replyBtn.onclick = () => prepareReply("reply");
els.replyAllBtn.onclick = () => prepareReply("replyAll");
els.forwardBtn.onclick = () => prepareReply("forward");
if (els.clearTrashBtn) {
  els.clearTrashBtn.onclick = () => clearTrashMessages();
}
els.grantAccessBtn.onclick = async () => {
  try {
    await grantMailboxAccess();
  } catch (error) {
    setMessage(els.settingsMsg, error.message, "error");
  }
};
els.revokeAccessBtn.onclick = async () => {
  try {
    await revokeMailboxAccess();
  } catch (error) {
    setMessage(els.settingsMsg, error.message, "error");
  }
};
els.refreshAccessBtn.onclick = async () => {
  try {
    await loadOwnedMailboxAccess();
    await loadMailboxQuota();
    await loadRetentionPolicy();
    setMessage(els.settingsMsg, "Список доступов обновлен", "ok");
  } catch (error) {
    setMessage(els.settingsMsg, error.message, "error");
  }
};
els.saveMailboxQuotaBtn.onclick = async () => {
  try {
    await saveMailboxQuota();
  } catch (error) {
    setMessage(els.settingsMsg, error.message, "error");
  }
};
els.refreshMailboxQuotaBtn.onclick = async () => {
  try {
    await loadMailboxQuota();
    setMessage(els.settingsMsg, "Квота обновлена", "ok");
  } catch (error) {
    setMessage(els.settingsMsg, error.message, "error");
  }
};
if (els.saveRetentionPolicyBtn) {
  els.saveRetentionPolicyBtn.onclick = async () => {
    try {
      await saveRetentionPolicy();
    } catch (error) {
      setMessage(els.settingsMsg, error.message, "error");
    }
  };
}
if (els.refreshRetentionPolicyBtn) {
  els.refreshRetentionPolicyBtn.onclick = async () => {
    try {
      await loadRetentionPolicy();
      setMessage(els.settingsMsg, "Retention policy обновлена", "ok");
    } catch (error) {
      setMessage(els.settingsMsg, error.message, "error");
    }
  };
}
if (els.dryRunRetentionPolicyBtn) {
  els.dryRunRetentionPolicyBtn.onclick = async () => {
    try {
      await dryRunRetentionPolicy();
    } catch (error) {
      setMessage(els.settingsMsg, error.message, "error");
    }
  };
}
els.accessRole.onchange = () => {
  const role = (els.accessRole.value || "CUSTOM").toUpperCase();
  if (role === "VIEWER") {
    els.accessCanRead.value = "true";
    els.accessCanSend.value = "false";
    els.accessCanAdmin.value = "false";
  } else if (role === "SENDER") {
    els.accessCanRead.value = "true";
    els.accessCanSend.value = "true";
    els.accessCanAdmin.value = "false";
  } else if (role === "MANAGER") {
    els.accessCanRead.value = "true";
    els.accessCanSend.value = "true";
    els.accessCanAdmin.value = "true";
  }
};
els.rbacGroupRole.onchange = () => {
  const role = (els.rbacGroupRole.value || "CUSTOM").toUpperCase();
  if (role === "VIEWER") {
    els.rbacGroupCanRead.value = "true";
    els.rbacGroupCanSend.value = "false";
    els.rbacGroupCanAdmin.value = "false";
  } else if (role === "SENDER") {
    els.rbacGroupCanRead.value = "true";
    els.rbacGroupCanSend.value = "true";
    els.rbacGroupCanAdmin.value = "false";
  } else if (role === "MANAGER") {
    els.rbacGroupCanRead.value = "true";
    els.rbacGroupCanSend.value = "true";
    els.rbacGroupCanAdmin.value = "true";
  }
};
els.migrateMailboxBtn.onclick = async () => {
  try {
    await migrateMailbox();
  } catch (error) {
    setMessage(els.migrationResult, error.message, "error");
  }
};
els.saveRbacGroupBtn.onclick = async () => {
  try {
    await saveRbacGroup();
  } catch (error) {
    setMessage(els.settingsMsg, error.message, "error");
  }
};
els.deleteRbacGroupBtn.onclick = async () => {
  try {
    await deleteRbacGroup();
  } catch (error) {
    setMessage(els.settingsMsg, error.message, "error");
  }
};
els.addRbacGroupMemberBtn.onclick = async () => {
  try {
    await addRbacGroupMember();
  } catch (error) {
    setMessage(els.settingsMsg, error.message, "error");
  }
};
els.removeRbacGroupMemberBtn.onclick = async () => {
  try {
    await removeRbacGroupMember();
  } catch (error) {
    setMessage(els.settingsMsg, error.message, "error");
  }
};
els.refreshRbacGroupsBtn.onclick = async () => {
  try {
    await loadRbacGroups();
    setMessage(els.settingsMsg, "Список RBAC-групп обновлен", "ok");
  } catch (error) {
    setMessage(els.settingsMsg, error.message, "error");
  }
};
els.saveRobotSettingsBtn.onclick = async () => {
  try {
    await saveRobotSettings();
    setMessage(els.settingsMsg, "Роботы обновлены", "ok");
  } catch (error) {
    setMessage(els.robotSettingsResult, error.message, "error");
  }
};
els.refreshRobotSettingsBtn.onclick = async () => {
  try {
    await loadRobotSettings();
    setMessage(els.robotSettingsResult, "Настройки роботов обновлены", "ok");
  } catch (error) {
    setMessage(els.robotSettingsResult, error.message, "error");
  }
};
els.startImapMigrationBtn.onclick = async () => {
  try {
    await startImapMigration();
  } catch (error) {
    setMessage(els.imapMigrationResult, error.message, "error");
  }
};
els.checkImapMigrationBtn.onclick = async () => {
  try {
    await checkImapMigration();
  } catch (error) {
    setMessage(els.imapMigrationResult, error.message, "error");
  }
};
els.startImap2MigrationBtn.onclick = async () => {
  try {
    await startImapToImapMigration();
  } catch (error) {
    setMessage(els.imap2MigrationResult, error.message, "error");
  }
};
els.checkImap2MigrationBtn.onclick = async () => {
  try {
    await checkImapToImapMigration();
  } catch (error) {
    setMessage(els.imap2MigrationResult, error.message, "error");
  }
};
if (els.saveLinkedAccountBtn) {
  els.saveLinkedAccountBtn.onclick = async () => {
    try {
      await saveLinkedAccount();
    } catch (error) {
      setMessage(els.linkedAccountsResult, error.message, "error");
    }
  };
}
if (els.syncLinkedAccountBtn) {
  els.syncLinkedAccountBtn.onclick = async () => {
    try {
      await syncLinkedAccountNow();
    } catch (error) {
      setMessage(els.linkedAccountsResult, error.message, "error");
    }
  };
}
if (els.deleteLinkedAccountBtn) {
  els.deleteLinkedAccountBtn.onclick = async () => {
    try {
      await deleteLinkedAccount();
    } catch (error) {
      setMessage(els.linkedAccountsResult, error.message, "error");
    }
  };
}
if (els.refreshLinkedAccountsBtn) {
  els.refreshLinkedAccountsBtn.onclick = async () => {
    try {
      await loadLinkedAccounts();
      setMessage(els.linkedAccountsResult, "Linked-аккаунты обновлены", "ok");
    } catch (error) {
      setMessage(els.linkedAccountsResult, error.message, "error");
    }
  };
}

els.files.addEventListener("change", async () => {
  try {
    await uploadFiles([...els.files.files]);
    els.files.value = "";
  } catch (error) {
    setMessage(els.composeMsg, error.message, "error");
  }
});

els.search.oninput = renderList;
document.addEventListener("click", (event) => {
  if (!els.mailContextMenu?.classList.contains("open")) return;
  if (els.mailContextMenu.contains(event.target)) return;
  closeMailContextMenu();
});
document.addEventListener("keydown", (event) => {
  if (event.key === "Escape") {
    closeMailContextMenu();
  }
});
els.mailContextMenu?.querySelectorAll("[data-mail-action]").forEach((button) => {
  button.addEventListener("click", () => executeContextMenuAction(button.dataset.mailAction));
});
els.composeModal.addEventListener("click", (event) => {
  if (event.target === els.composeModal) {
    closeCompose();
  }
});
els.settingsModal.addEventListener("click", (event) => {
  if (event.target === els.settingsModal) {
    closeSettings();
  }
});

loadSettings();
loadLegacyMetaState();
applySettings();
updateComposeAttachmentView();
setActiveBoxButtons(state.box);

(async () => {
  await loadMailboxAccess();
  updateProfile();
  await loadCurrentBox();
})();


