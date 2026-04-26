import { api, clearAuth, getAuth, isAuthorized } from "./api.js";

if (!isAuthorized()) {
  location.replace("/login.html");
}

const auth = getAuth();
const ALL_MAILBOXES_VALUE = "__ALL_MAILBOXES__";

const state = {
  box: "status",
  items: [],
  ownMailboxes: []
};

const els = {
  backToMailBtn: document.getElementById("backToMailBtn"),
  refreshAdminBtn: document.getElementById("refreshAdminBtn"),
  adminSearch: document.getElementById("adminSearch"),
  adminMailboxSelect: document.getElementById("adminMailboxSelect"),
  adminListTitle: document.getElementById("adminListTitle"),
  adminListBadge: document.getElementById("adminListBadge"),
  adminList: document.getElementById("adminList")
};

const escapeHtml = (value) => (value || "")
  .replaceAll("&", "&amp;")
  .replaceAll("<", "&lt;")
  .replaceAll(">", "&gt;");

function selfMailbox() {
  return auth.email || auth.username || "";
}

function renderMailboxOptions() {
  const own = [];
  if (auth.email) own.push(auth.email.trim().toLowerCase());
  if (!auth.email && auth.username) own.push(auth.username.trim().toLowerCase());
  state.ownMailboxes = [...new Set(own.filter(Boolean))];
  const options = [ALL_MAILBOXES_VALUE, ...state.ownMailboxes];
  els.adminMailboxSelect.innerHTML = options
    .map((mailbox) => `<option value="${escapeHtml(mailbox)}">${escapeHtml(mailbox === ALL_MAILBOXES_VALUE ? "Все доступные ящики" : mailbox)}</option>`)
    .join("");
}

function setActiveAdminBox(box) {
  state.box = box;
  document.querySelectorAll("[data-admin-box]").forEach((node) => {
    node.classList.toggle("active", node.dataset.adminBox === box);
  });
  els.adminListTitle.textContent = box === "audit" ? "Аудит действий" : "События доставки";
}

async function fetchStatus() {
  const actor = encodeURIComponent(selfMailbox());
  const mailbox = els.adminMailboxSelect.value;
  if (mailbox === ALL_MAILBOXES_VALUE) {
    const responses = await Promise.all(state.ownMailboxes.map(async (mb) => {
      try {
        const rows = await api(`/api/mails/status/${encodeURIComponent(mb)}?actor=${actor}`);
        return (Array.isArray(rows) ? rows : []).map((item, index) => ({ ...item, _mailbox: mb, id: `${mb}:${index}:${item.mailId || "x"}` }));
      } catch (_) {
        return [];
      }
    }));
    return responses.flat();
  }
  const rows = await api(`/api/mails/status/${encodeURIComponent(mailbox)}?actor=${actor}`);
  return (Array.isArray(rows) ? rows : []).map((item, index) => ({ ...item, _mailbox: mailbox, id: `${mailbox}:${index}:${item.mailId || "x"}` }));
}

function sortByDateDesc(items) {
  return items.slice().sort((a, b) => new Date(b.createdAt || b.happenedAt || 0) - new Date(a.createdAt || a.happenedAt || 0));
}

async function loadCurrentAdminBox() {
  try {
    if (state.box === "audit") {
      const rows = await api("/api/audit");
      state.items = sortByDateDesc(Array.isArray(rows) ? rows : []);
    } else {
      state.items = sortByDateDesc(await fetchStatus());
    }
    renderAdminList();
  } catch (error) {
    if (error.message.includes("401") || error.message.includes("Требуется авторизация")) {
      clearAuth();
      location.replace("/login.html");
      return;
    }
    els.adminList.innerHTML = `<div class="empty">${escapeHtml(error.message)}</div>`;
  }
}

function renderAdminList() {
  const query = (els.adminSearch.value || "").trim().toLowerCase();
  const visible = query
    ? state.items.filter((item) => JSON.stringify(item).toLowerCase().includes(query))
    : state.items;

  els.adminListBadge.textContent = String(visible.length);
  if (!visible.length) {
    els.adminList.innerHTML = '<div class="empty">Нет данных</div>';
    return;
  }

  els.adminList.innerHTML = visible.map((item) => {
    if (state.box === "audit") {
      const happened = item.createdAt ? new Date(item.createdAt).toLocaleString("ru-RU") : "";
      return `<article class="mail-item"><div class="meta">${escapeHtml(item.actor || "-")} -> ${escapeHtml(item.target || "-")} | ${escapeHtml(happened)}</div><div class="subject">${escapeHtml(item.eventType || "Событие")}</div><div class="preview">${escapeHtml(item.payload || "")}</div></article>`;
    }
    const happened = item.happenedAt ? new Date(item.happenedAt).toLocaleString("ru-RU") : "";
    return `<article class="mail-item"><div class="meta">Ящик: ${escapeHtml(item._mailbox || "-")} | ${escapeHtml(happened)}</div><div class="subject">${escapeHtml(item.status || "Статус")}</div><div class="preview">mailId=${escapeHtml(String(item.mailId || "-"))}, recipient=${escapeHtml(item.recipient || "-")}</div></article>`;
  }).join("");
}

els.backToMailBtn.onclick = () => {
  location.href = "/app.html";
};
els.refreshAdminBtn.onclick = () => loadCurrentAdminBox();
els.adminSearch.oninput = () => renderAdminList();
els.adminMailboxSelect.onchange = () => loadCurrentAdminBox();
document.querySelectorAll("[data-admin-box]").forEach((button) => {
  button.addEventListener("click", () => {
    setActiveAdminBox(button.dataset.adminBox);
    loadCurrentAdminBox();
  });
});

renderMailboxOptions();
setActiveAdminBox("status");
loadCurrentAdminBox();
