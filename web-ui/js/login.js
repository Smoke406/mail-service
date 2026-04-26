import { api, isAuthorized, saveAuth } from "./api.js";

if (isAuthorized()) {
  location.replace("/app.html");
}

const LOGIN_SETTINGS_KEY = "loginUiSettings";

const PROVIDER_LABELS = {
  AUTO: "Автовыбор (LOCAL/LDAP/OIDC)",
  LOCAL: "Локальный аккаунт",
  LDAP: "LDAP / AD",
  OIDC: "OAuth2 / OIDC"
};

function loadLoginSettings() {
  const defaults = { provider: "AUTO" };
  try {
    const raw = localStorage.getItem(LOGIN_SETTINGS_KEY);
    if (!raw) return defaults;
    const parsed = JSON.parse(raw);
    const provider = String(parsed.provider || defaults.provider).toUpperCase();
    return {
      provider: ["AUTO", "LOCAL", "LDAP", "OIDC"].includes(provider) ? provider : defaults.provider
    };
  } catch (_) {
    return defaults;
  }
}

function saveLoginSettings(settings) {
  localStorage.setItem(LOGIN_SETTINGS_KEY, JSON.stringify(settings));
}

function getGlobalTheme() {
  try {
    const raw = localStorage.getItem("mailClientSettings");
    if (!raw) return "light";
    const parsed = JSON.parse(raw);
    const source = String(parsed.theme || "").toLowerCase();
    return source === "dark" || source === "slate" ? "dark" : "light";
  } catch (_) {
    return "light";
  }
}

function setGlobalTheme(theme) {
  if (!["light", "dark"].includes(theme)) {
    return;
  }
  let settings = {};
  try {
    const raw = localStorage.getItem("mailClientSettings");
    settings = raw ? JSON.parse(raw) : {};
  } catch (_) {
    settings = {};
  }
  settings.theme = theme;
  localStorage.setItem("mailClientSettings", JSON.stringify(settings));
}

function applyGlobalTheme() {
  document.body.dataset.theme = getGlobalTheme();
}

const msg = document.getElementById("msg");
const form = document.getElementById("loginForm");
const usernameInput = document.getElementById("username");
const passwordInput = document.getElementById("password");
const showPasswordInput = document.getElementById("showPassword");
const activeProviderHint = document.getElementById("activeProviderHint");

const openLoginSettingsBtn = document.getElementById("openLoginSettingsBtn");
const loginSettingsModal = document.getElementById("loginSettingsModal");
const closeLoginSettingsBtn = document.getElementById("closeLoginSettingsBtn");
const saveLoginSettingsBtn = document.getElementById("saveLoginSettingsBtn");
const settingProvider = document.getElementById("settingProvider");
const setThemeLightBtn = document.getElementById("setThemeLightBtn");
const setThemeDarkBtn = document.getElementById("setThemeDarkBtn");

const params = new URLSearchParams(location.search);
const usernameFromQuery = params.get("username");
if (usernameFromQuery) {
  usernameInput.value = usernameFromQuery;
}

const providerFromQuery = params.get("provider");
const stored = loadLoginSettings();
let currentSettings = {
  ...stored,
  provider: providerFromQuery ? providerFromQuery.toUpperCase() : stored.provider
};
if (!["AUTO", "LOCAL", "LDAP", "OIDC"].includes(currentSettings.provider)) {
  currentSettings.provider = "AUTO";
}

applyGlobalTheme();

function setMessage(text, kind = "") {
  msg.className = `msg ${kind}`;
  msg.textContent = text || "";
}

function updateProviderHint() {
  const label = PROVIDER_LABELS[currentSettings.provider] || PROVIDER_LABELS.AUTO;
  activeProviderHint.textContent = `Режим входа: ${label}`;
}

function refreshThemeButtons() {
  const theme = getGlobalTheme();
  setThemeLightBtn.classList.toggle("primary", theme === "light");
  setThemeDarkBtn.classList.toggle("primary", theme === "dark");
  setThemeLightBtn.classList.toggle("ghost", theme !== "light");
  setThemeDarkBtn.classList.toggle("ghost", theme !== "dark");
}

function openSettingsModal() {
  settingProvider.value = currentSettings.provider;
  refreshThemeButtons();
  loginSettingsModal.classList.add("open");
  loginSettingsModal.setAttribute("aria-hidden", "false");
}

function closeSettingsModal() {
  loginSettingsModal.classList.remove("open");
  loginSettingsModal.setAttribute("aria-hidden", "true");
}

showPasswordInput.addEventListener("change", () => {
  passwordInput.type = showPasswordInput.checked ? "text" : "password";
});

openLoginSettingsBtn.addEventListener("click", openSettingsModal);
closeLoginSettingsBtn.addEventListener("click", closeSettingsModal);

setThemeLightBtn.addEventListener("click", () => {
  setGlobalTheme("light");
  applyGlobalTheme();
  refreshThemeButtons();
});

setThemeDarkBtn.addEventListener("click", () => {
  setGlobalTheme("dark");
  applyGlobalTheme();
  refreshThemeButtons();
});

saveLoginSettingsBtn.addEventListener("click", () => {
  currentSettings = {
    provider: settingProvider.value
  };
  saveLoginSettings(currentSettings);
  localStorage.setItem("lastAuthProvider", currentSettings.provider);
  updateProviderHint();
  closeSettingsModal();
  setMessage("Настройки входа сохранены", "ok");
});

loginSettingsModal.addEventListener("click", (event) => {
  if (event.target === loginSettingsModal) {
    closeSettingsModal();
  }
});

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  const username = usernameInput.value.trim();
  const password = passwordInput.value;
  const provider = currentSettings.provider;

  if (!username || !password) {
    setMessage("Введите логин (или email) и пароль", "error");
    return;
  }

  try {
    localStorage.setItem("lastAuthProvider", provider);
    const response = await api("/api/auth/login", {
      method: "POST",
      body: JSON.stringify({ username, password, provider })
    }, false);

    if (!response.accessToken) {
      throw new Error("API вернул пустой токен");
    }

    saveAuth(response.accessToken, response.username || username, response.email || "", response.provider || provider);
    setMessage("Вход выполнен, перенаправляю...", "ok");
    setTimeout(() => location.replace("/app.html"), 250);
  } catch (error) {
    setMessage(error.message, "error");
  }
});

updateProviderHint();
