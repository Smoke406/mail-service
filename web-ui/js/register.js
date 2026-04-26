import { api, isAuthorized } from "./api.js";

if (isAuthorized()) {
  location.replace("/app.html");
}

function applySavedTheme() {
  try {
    const raw = localStorage.getItem("mailClientSettings");
    if (!raw) return;
    const parsed = JSON.parse(raw);
    const source = String(parsed.theme || "").toLowerCase();
    const theme = source === "dark" || source === "slate" ? "dark" : "light";
    document.body.dataset.theme = theme;
  } catch (_) {
  }
}

applySavedTheme();

const msg = document.getElementById("msg");
const form = document.getElementById("registerForm");

function setMessage(text, kind = "") {
  msg.className = `msg ${kind}`;
  msg.textContent = text || "";
}

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  const username = document.getElementById("username").value.trim();
  const email = document.getElementById("email").value.trim();
  const password = document.getElementById("password").value;

  if (!username || !email || !password) {
    setMessage("Заполните логин, email и пароль", "error");
    return;
  }

  try {
    await api("/api/auth/register", {
      method: "POST",
      body: JSON.stringify({ username, email, password })
    }, false);

    setMessage("Регистрация успешна. Переходим на страницу входа...", "ok");
    setTimeout(() => {
      location.replace(`/login.html?username=${encodeURIComponent(username)}`);
    }, 450);
  } catch (error) {
    setMessage(error.message, "error");
  }
});
