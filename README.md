# PochtaDiplom

Микросервисная система электронной почты для дипломного проекта.

## Состав сервисов

- `gateway-service` — единая точка входа, маршрутизация и проверка JWT.
- `auth-service` — регистрация, вход, валидация токенов, поддержка `LOCAL`/`LDAP`/`OIDC`/`SAML`.
- `user-service` — профиль пользователя.
- `mail-service` — отправка/хранение писем, черновики, статусы доставки/прочтения, ACL shared mailbox, миграция ящиков.
- `attachment-service` — загрузка/получение вложений (MinIO).
- `notification-service` — обработка событий отправки и статусов.
- `audit-service` — аудит действий.
- `protocol-gateway-service` — SMTP/POP3/IMAP/LMTP шлюз (включая TLS-режимы).
- `web-ui` — веб-клиент почты.

## Инфраструктура

- PostgreSQL 16
- RabbitMQ 3 (management)
- Redis 7
- MinIO
- Keycloak (OIDC)
- OpenLDAP
- Docker Compose

## Быстрый старт

1. Скопируйте `.env.example` в `.env` (при необходимости).
2. Поднимите систему:

```bash
docker compose up --build
```

Если нужен внешний SMTP relay или linked external IMAP accounts, заранее задайте собственные секреты в `.env`:

```env
JWT_SECRET=change-me-jwt-secret
APP_LINKED_ACCOUNT_SECRET=change-me-linked-account-secret
```

3. Основные URL:
- Gateway: `http://localhost:8080`
- Web UI: `http://localhost:3000`
- RabbitMQ UI: `http://localhost:15672`
- MinIO Console: `http://localhost:9001`
- Keycloak: `http://localhost:8087`

4. Локальная проверка тестов без отдельной установки Maven:

```bash
./mvnw -pl auth-service,mail-service,attachment-service,gateway-service test
```

## Что стоит проверить перед демонстрацией

1. Все сервисы живы:

```bash
curl http://localhost:8080/actuator/health
curl http://localhost:8081/actuator/health
curl http://localhost:8083/actuator/health
curl http://localhost:8084/actuator/health
curl http://localhost:8088/actuator/health
```

2. Gateway теперь отдает агрегированное состояние downstream-сервисов в `/actuator/health`.

3. Минимальный демонстрационный сценарий:
- вход через `LOCAL` или `LDAP`/`OIDC`;
- отправка письма локальному получателю;
- загрузка вложения;
- просмотр статусов доставки/прочтения;
- shared mailbox / ACL или RBAC-группа;
- IMAP/Thunderbird подключение либо IMAP-import wizard.

## Отправка на реальную почту (SMTP relay)

SMTP relay = отправка внешних писем через чужой SMTP-сервер (например Gmail).
Это позволяет из вашего UI отправлять письма на реальные адреса (`@gmail.com`, `@mail.ru`, `@outlook.com`) без собственного домена.

### Как включить (пример Gmail)

1. Подготовьте Gmail-аккаунт отправителя:
- включите 2FA в Google Account;
- создайте `App Password` (это отдельный пароль для SMTP).

2. Заполните `.env`:

```env
MAIL_OUTBOUND_ENABLED=true
MAIL_OUTBOUND_LOCAL_DOMAINS=mail.local,localhost
MAIL_OUTBOUND_SMTP_HOST=smtp.gmail.com
MAIL_OUTBOUND_SMTP_PORT=587
MAIL_OUTBOUND_SMTP_AUTH=true
MAIL_OUTBOUND_SMTP_USERNAME=your.account@gmail.com
MAIL_OUTBOUND_SMTP_PASSWORD=xxxxxxxxxxxxxxxx
MAIL_OUTBOUND_SMTP_STARTTLS=true
MAIL_OUTBOUND_SMTP_STARTTLS_REQUIRED=false
MAIL_OUTBOUND_SMTP_SSL=false
MAIL_OUTBOUND_FROM_OVERRIDE=your.account@gmail.com
MAIL_OUTBOUND_SMTP_CONNECTION_TIMEOUT_MS=30000
MAIL_OUTBOUND_SMTP_READ_TIMEOUT_MS=120000
MAIL_OUTBOUND_SMTP_WRITE_TIMEOUT_MS=120000
MAIL_OUTBOUND_SMTP_DEBUG=false
```

3. Перезапустите только `mail-service`:

```bash
docker compose build mail-service
docker compose up -d mail-service
```

4. Войдите в Web UI (`http://localhost:3000`) и отправьте письмо:
- От кого: ваш локальный ящик (например `demo1@mail.local`);
- Кому: реальный внешний адрес (например `someone@gmail.com`);
- Тема/текст: любые.

5. Проверьте статус в ленте отправителя:
- `OUTBOUND_RELAYING` — начата отправка во внешний SMTP;
- `OUTBOUND_RELAY_SENT` — внешний SMTP принял письмо;
- `DELIVERED` — локальная доставка/маршрутизация завершена.

### Как это работает в проекте

1. Письмо всегда создается и сохраняется в вашей локальной БД (`mail-service`).
2. Если получатель внешний (домен не из `MAIL_OUTBOUND_LOCAL_DOMAINS`), сервис дополнительно отправляет письмо через внешний SMTP relay.
3. Если relay недоступен, получите `FAILED@...` и retry по текущей transport-hop логике.

### Частые ошибки

1. `Authentication failed`:
- неверный `MAIL_OUTBOUND_SMTP_USERNAME`/`MAIL_OUTBOUND_SMTP_PASSWORD`;
- для Gmail нужен именно `App Password`, не обычный пароль.

2. `Could not convert socket to TLS`:
- проверьте пару `PORT/TLS`:
  - для Gmail обычно `587 + STARTTLS=true + SSL=false`.
  - для `465` используйте `STARTTLS=false + SSL=true`.

3. Письмо ушло, но нет во входящих:
- проверьте папку Spam/Junk у получателя;
- некоторые провайдеры фильтруют тестовые письма.

4. Проверка логов:

```bash
docker compose logs --tail=200 mail-service
```

### Готовые шаблоны для других SMTP-провайдеров

Используйте один из вариантов ниже (в `.env`), затем перезапустите `mail-service`.

1. Mail.ru SMTP

```env
MAIL_OUTBOUND_ENABLED=true
MAIL_OUTBOUND_LOCAL_DOMAINS=mail.local,localhost
MAIL_OUTBOUND_SMTP_HOST=smtp.mail.ru
MAIL_OUTBOUND_SMTP_PORT=587
MAIL_OUTBOUND_SMTP_AUTH=true
MAIL_OUTBOUND_SMTP_USERNAME=your_account@mail.ru
MAIL_OUTBOUND_SMTP_PASSWORD=your_mailru_password_or_app_password
MAIL_OUTBOUND_SMTP_STARTTLS=true
MAIL_OUTBOUND_SMTP_STARTTLS_REQUIRED=false
MAIL_OUTBOUND_SMTP_SSL=false
MAIL_OUTBOUND_FROM_OVERRIDE=your_account@mail.ru
```

2. Yandex SMTP

```env
MAIL_OUTBOUND_ENABLED=true
MAIL_OUTBOUND_LOCAL_DOMAINS=mail.local,localhost
MAIL_OUTBOUND_SMTP_HOST=smtp.yandex.ru
MAIL_OUTBOUND_SMTP_PORT=587
MAIL_OUTBOUND_SMTP_AUTH=true
MAIL_OUTBOUND_SMTP_USERNAME=your_account@yandex.ru
MAIL_OUTBOUND_SMTP_PASSWORD=your_yandex_password_or_app_password
MAIL_OUTBOUND_SMTP_STARTTLS=true
MAIL_OUTBOUND_SMTP_STARTTLS_REQUIRED=false
MAIL_OUTBOUND_SMTP_SSL=false
MAIL_OUTBOUND_FROM_OVERRIDE=your_account@yandex.ru
```

3. Перезапуск после смены провайдера

```bash
docker compose build mail-service
docker compose up -d mail-service
```

### Лимит вложений (исправление 413)

- В `web-ui nginx` включен `client_max_body_size 100m`.
- В `attachment-service` лимиты multipart: `100MB` (configurable через env).
- Дополнительно в `attachment-service` включена прикладная валидация опасных расширений (`exe`, `bat`, `cmd`, `ps1`, `js` и т.д.) и проверка имени файла.
- При необходимости можно увеличить:
  - `SPRING_SERVLET_MULTIPART_MAX_FILE_SIZE`
  - `SPRING_SERVLET_MULTIPART_MAX_REQUEST_SIZE`
  - `APP_ATTACHMENTS_MAX_FILENAME_LENGTH`
  - `APP_ATTACHMENTS_BLOCKED_EXTENSIONS`

### Безопасность linked external accounts

- Пароли linked IMAP accounts теперь шифруются на стороне `mail-service` перед сохранением в БД.
- Ключ задается через `APP_LINKED_ACCOUNT_SECRET`.
- Для dev-режима есть дефолтное значение, но для демонстрации/боевого стенда лучше явно задать свой секрет в `.env`.

## Протокольный шлюз

`protocol-gateway-service` поднимает:

- SMTP: `1025`
- SMTPS: `1465`
- POP3: `1110`
- POP3S: `1995`
- IMAP: `1143`
- IMAPS: `1993`
- LMTP: `1124`
- LMTPS: `2465`

Поддерживается:

- STARTTLS для SMTP/POP3/IMAP/LMTP.
- IMAP базовые папки (`INBOX`/`Sent`/`Drafts`), `SEARCH`, `FETCH`, `STORE`, `COPY`, `MOVE`, `APPEND`.
- IMAP sequence-set/UID-set (`1:5`, `1,3,*`, `1:*`) для `FETCH/STORE/COPY/MOVE`.
- IMAP расширения: `NAMESPACE`, `ID`, `ENABLE`, `UID MOVE`.
- Политика `TLS required for AUTH` (`PROTOCOL_REQUIRE_TLS_FOR_AUTH=true`):
  - на plain-портах AUTH блокируется,
  - на TLS-портах AUTH разрешен.

## Основные endpoint-ы через gateway

### Auth

- `POST /api/auth/register`
- `POST /api/auth/login`
- `POST /api/auth/login/saml`
- `GET /api/auth/providers`

Пример `provider`:
- `AUTO` — автовыбор (`LOCAL -> LDAP -> OIDC`).
- `LOCAL` — локальная БД (`demo1 / Password123`).
- `LDAP` — OpenLDAP (`ldapdemo1 / Password123`).
- `OIDC` — Keycloak (`oidcdemo1 / Password123`).
- `SAML` — assertion endpoint `POST /api/auth/login/saml` (`samlResponse` в Base64).

Переменные для SAML:
- `APP_SAML_ENABLED=true`
- `APP_SAML_TRUSTED_ISSUER=<issuer>`
- `APP_SAML_TRUSTED_AUDIENCE=<audience>`
- `APP_SAML_CLOCK_SKEW_SECONDS=120`

Пример SAML login payload:

```json
{
  "samlResponse": "PHNhbWxwOlJlc3BvbnNlIC4uLjwvc2FtbHA6UmVzcG9uc2U+"
}
```

### Users

- `GET /api/users/{username}`

### Mail

- `POST /api/mails` — отправка/черновик.
- `GET /api/mails/inbox/{mailbox}`
- `GET /api/mails/outbox/{mailbox}`
- `GET /api/mails/drafts/{mailbox}`
- `POST /api/mails/{id}/read?recipient=...`

### Shared mailbox / ACL

- `POST /api/mails/access?actor=...`
- `GET /api/mails/access/{grantee}`
- `GET /api/mails/shared/{actor}` — объединенный список shared mailbox (direct ACL + RBAC groups).
- `GET /api/mails/access/by-mailbox/{mailbox}?actor=...`
- `POST /api/mails/access/revoke?mailbox=...&grantee=...&actor=...`

### RBAC Groups (Mailbox)

- `POST /api/mails/access/groups?actor=...` — создать/обновить группу прав ящика.
- `GET /api/mails/access/groups/{mailbox}?actor=...` — список групп ящика.
- `POST /api/mails/access/groups/delete?mailbox=...&groupName=...&actor=...`
- `POST /api/mails/access/groups/member?actor=...` — добавить участника в группу.
- `POST /api/mails/access/groups/member/revoke?mailbox=...&groupName=...&member=...&actor=...`

Важно: администрирование ACL/квот mailbox доступно владельцу mailbox или делегату с `canAdmin`.

### Policy и квоты mailbox

- `GET /api/mails/access/evaluate/{mailbox}?actor=...` — итоговое решение policy (owner/direct ACL/group ACL).
- `GET /api/mails/quota/{mailbox}?actor=...` — лимиты и текущее использование (`used/remaining`).
- `POST /api/mails/quota?actor=...` — обновление лимитов mailbox.

### Миграция ящиков

- Синхронно: `POST /api/mails/migrate`
- Асинхронно:
  - `POST /api/mails/migrate/async`
  - `GET /api/mails/migrate/jobs/{id}?actor=...`
- IMAP import (внешний источник -> локальный mailbox):
  - `POST /api/mails/migrate/imap/import`
  - поддерживаются параметры `sourceHost/sourcePort/useTls/allowInsecureTls/folder/limit`.
  - async-режим:
    - `POST /api/mails/migrate/imap/async`
    - `GET /api/mails/migrate/jobs/{id}?actor=...` (статус/шаг/прогресс).
- IMAP-to-IMAP async:
  - `POST /api/mails/migrate/imap-to-imap/async`
  - `GET /api/mails/migrate/jobs/{id}?actor=...`
  - перенос в целевые папки `INBOX` и `Drafts` поддержан.

### Robots / Transport Trace

- `GET /api/mails/robots/{mailbox}?actor=...`
- `POST /api/mails/robots?actor=...`
- В `POST /api/mails` можно передать `transportRoute` (массив узлов), hops попадут в `/api/mails/status/{sender}` как `HOP i/n@node`.

### Attachments / Audit

- `POST /api/attachments/upload?owner={mailbox}`
- `GET /api/attachments/{id}`
- `GET /api/audit`

## Web UI

- URL: `http://localhost:3000`
- Есть регистрация/вход, входящие/исходящие/черновики, ответ/пересылка, вложения, приоритет, статусы, shared mailbox, настройки.
- В основной почте доступны папки: входящие, отправленные, черновики, спам, архив, избранное, корзина, а также локальные папки и ручные действия (звезда, прочитано/непрочитано, перенос в архив/корзину, удаление навсегда).
- В настройках есть управление ACL/RBAC (включая `canAdmin`) и мастера IMAP-миграций:
  - внешний IMAP -> локальный mailbox (async),
  - IMAP-to-IMAP (async + проверка статуса job).
- Автоконфиг клиентов: `/.well-known/autoconfig/mail/config-v1.1.xml`

## Временная админ-панель

- URL: `http://localhost:3000/admin.html`
- Назначение: вынесены технические разделы, которые не должны мешать обычному почтовому UX:
  - события доставки (`/api/mails/status/...`);
  - аудит (`/api/audit`).
- В основной почтовой странице вход через кнопку `Админ-панель`.
- Раздел временный и может быть удален после демонстрации диплома.

## Интеграция с внешними почтовыми клиентами

Gateway теперь отдает клиентские профили автоконфигурации:

- Thunderbird: `GET /.well-known/autoconfig/mail/config-v1.1.xml?emailaddress=user@mail.local`
- Outlook-style autodiscover:
  - `GET /autodiscover/autodiscover.xml?email=user@mail.local`
  - `POST /autodiscover/autodiscover.xml` (с `EMailAddress` в XML body)
- JSON профиль: `GET /api/client-config/mail?email=user@mail.local`

В docker-compose по умолчанию в автоконфиге отдаются implicit TLS порты:

- IMAPS `1993`
- POP3S `1995`
- SMTPS `1465`

## Примечания

- Для защищенных endpoint-ов нужен заголовок:
  - `Authorization: Bearer <accessToken>`
- В ответе `POST /api/auth/login` токен лежит в поле `accessToken`.
- SNMP сознательно не реализуется: протокол исключен из scope проекта как не дающий практической ценности для текущей почтовой системы.

## Автобэкап (Windows Task Scheduler)

- Зарегистрировать ежедневный backup:
  - `pwsh ./ops/backup/register-scheduled-backup.ps1 -TaskName PochtaDiplomBackup -BackupRoot E:\pochta-backups -Schedule DAILY -DailyAt 02:30 -RetentionDays 14 -VerifyAfterBackup`
- Зарегистрировать backup каждые 6 часов:
  - `pwsh ./ops/backup/register-scheduled-backup.ps1 -TaskName PochtaDiplomBackup -BackupRoot E:\pochta-backups -Schedule HOURLY -EveryHours 6 -RetentionDays 14 -VerifyAfterBackup`
- Раз в неделю сделать deep-check восстановления PostgreSQL дампа:
  - `pwsh ./ops/backup/run-backup-cycle.ps1 -BackupRoot E:\pochta-backups -RetentionDays 14 -VerifyAfterBackup -DeepPostgresRestoreCheck`
- Проверка конкретного backup вручную:
  - `pwsh ./ops/backup/verify-backup.ps1 -BackupPath E:\pochta-backups\20260424_023000 -CheckPostgresRestore -CheckMinioArchive`
- Удалить задачу:
  - `pwsh ./ops/backup/unregister-scheduled-backup.ps1 -TaskName PochtaDiplomBackup`
