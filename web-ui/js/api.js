const API_BASE_CANDIDATES = (() => {
  const candidates = [""];
  if (location.protocol.startsWith("http")) {
    candidates.push(`${location.protocol}//${location.hostname}:8080`);
  }
  candidates.push("http://localhost:8080");
  return [...new Set(candidates)];
})();

let activeApiBase = localStorage.getItem("apiBase") || "";

function localizeError(text) {
  const source = (text || "").trim();
  if (!source) return "Неизвестная ошибка";

  const dictionary = new Map([
    ["Internal Server Error", "Внутренняя ошибка сервера"],
    ["Internal server error", "Внутренняя ошибка сервера"],
    ["Invalid credentials", "Неверный логин или пароль"],
    ["Unknown auth provider", "Неизвестный способ входа"],
    ["Validation failed", "Ошибка валидации данных"],
    ["User data conflicts with existing records", "Пользователь с такими данными уже существует"],
    ["Email already exists", "Пользователь с такой почтой уже существует"],
    ["Username already exists", "Пользователь с таким логином уже существует"],
    ["Unauthorized", "Требуется авторизация"],
    ["Forbidden", "Доступ запрещен"],
    ["Request processing failed", "Ошибка обработки запроса"],
    ["Name for argument of type", "Ошибка параметров запроса на сервере"],
    ["No static resource", "Запрошенный ресурс не найден"],
    ["Failed to fetch", "Не удалось выполнить запрос к серверу"],
    ["Could not connect", "Не удалось подключиться к серверу"],
    ["Recipient list is empty", "Не указан получатель письма"],
    ["Mailbox is required", "Почтовый ящик не указан"],
    ["No access to mailbox", "Нет доступа к почтовому ящику"],
    ["No read permission for mailbox", "Нет прав на чтение почтового ящика"],
    ["No send permission for mailbox", "Нет прав на отправку от имени почтового ящика"],
    ["Mailbox message quota exceeded", "Превышена квота количества сообщений"],
    ["Mailbox size quota exceeded", "Превышена квота объема почтового ящика"],
    ["Message not found", "Письмо не найдено"],
    ["Invalid request parameters", "Некорректные параметры запроса"],
    ["Missing bearer token", "Токен авторизации не передан"],
    ["413 Request Entity Too Large", "Файл слишком большой для загрузки"],
    ["Payload Too Large", "Файл слишком большой для загрузки"]
  ]);

  for (const [key, value] of dictionary.entries()) {
    if (source.includes(key)) {
      return value;
    }
  }
  return source;
}

const resolveUrl = (base, path) => {
  const normalizedPath = path.startsWith("/") ? path : `/${path}`;
  return `${base}${normalizedPath}`;
};

async function requestOnce(url, options) {
  let response;
  try {
    response = await fetch(url, options);
  } catch (error) {
    const networkError = new Error("Не удалось подключиться к API");
    networkError.network = true;
    networkError.cause = error;
    throw networkError;
  }

  const raw = await response.text();
  let data = {};
  try {
    data = raw ? JSON.parse(raw) : {};
  } catch (_) {
    data = {};
  }

  if (!response.ok) {
    const fallback = `${response.status} ${response.statusText}`;
    throw new Error(localizeError(data.error || fallback));
  }
  return data;
}

export function getAuth() {
  return {
    token: localStorage.getItem("token") || "",
    username: localStorage.getItem("username") || "",
    email: localStorage.getItem("email") || "",
    provider: localStorage.getItem("provider") || "LOCAL"
  };
}

export function saveAuth(token, username, email = "", provider = "LOCAL") {
  localStorage.setItem("token", token);
  localStorage.setItem("username", username);
  localStorage.setItem("email", email);
  localStorage.setItem("provider", provider);
}

export function clearAuth() {
  localStorage.removeItem("token");
  localStorage.removeItem("username");
  localStorage.removeItem("email");
  localStorage.removeItem("provider");
}

export function isAuthorized() {
  const { token, username } = getAuth();
  return !!(token && username);
}

export async function api(path, options = {}, needAuth = true) {
  const headers = { ...(options.headers || {}) };
  if (needAuth) {
    const { token } = getAuth();
    if (token) {
      headers.Authorization = `Bearer ${token}`;
    }
  }
  if (options.body && !(options.body instanceof FormData) && !headers["Content-Type"]) {
    headers["Content-Type"] = "application/json";
  }
  const requestOptions = { ...options, headers };

  const candidates = activeApiBase
    ? [activeApiBase, ...API_BASE_CANDIDATES.filter((candidate) => candidate !== activeApiBase)]
    : API_BASE_CANDIDATES;

  let lastError = null;
  for (const base of candidates) {
    try {
      const data = await requestOnce(resolveUrl(base, path), requestOptions);
      activeApiBase = base;
      localStorage.setItem("apiBase", activeApiBase);
      return data;
    } catch (error) {
      lastError = error;
      if (!error.network) {
        throw error;
      }
    }
  }

  throw lastError || new Error("Не удалось выполнить запрос");
}
