# Проверка реализации требований из `ЭП.docx`

Ниже актуальный статус по каждому пункту из раздела «Вводные».

Обозначения:
- `РЕАЛИЗОВАНО` — работает в текущем проекте.
- `ЧАСТИЧНО` — есть рабочая основа, но без полного production-уровня.
- `НЕ РЕАЛИЗОВАНО` — в коде отсутствует.

## 1. Автономное долговременное хранение электронной почты и документов
- Статус: `ЧАСТИЧНО`
- Есть: хранение писем в PostgreSQL, вложений в MinIO.
- Есть: retention policy на mailbox (`archiveAfterDays` / `purgeAfterDays`) с API/UI и фоновым процессом archive/purge.
- Есть: dry-run retention (`archiveCandidates` / `purgeCandidates`) и метрики последнего реального запуска (`lastRunAt`, `lastArchivedCount`, `lastPurgedCount`).
- Ограничение: отдельный cold storage tier (S3 Glacier/ленточный архив и т.п.) пока не внедрён.

## 2. Цифровой след переписки (ссылочные механизмы ответов)
- Статус: `РЕАЛИЗОВАНО`
- Есть: `replyToMessageId`, `forwardOfMessageId`, аудит отправок через `audit-service`.

## 3. Транспортировка писем через узлы с отслеживанием фактов
- Статус: `РЕАЛИЗОВАНО`
- Есть: событийный контур RabbitMQ + `audit-service`.
- Есть: персистентный transport-hop pipeline (`mail_transport_hops`) с поэтапной доставкой через маршрут `transportRoute`.
- Есть: фоновая обработка hop-узлов (`PENDING/RETRY/IN_PROGRESS/DONE/FAILED`) с retry/backoff и фиксацией ошибок по узлу.
- Есть: статус-лента по каждому переходу (`HOP i/n@node`, `HOP_RETRY ...`, `FAILED@node`, `DELIVERED`) и API трассировки `GET /api/mails/transport/{mailId}`.
- Ограничение: это внутрисистемная маршрутизация (без внешнего MX-relay уровня MTA).

## 4. Подключение роботов (спам, сортировка, автоответ и т.п.)
- Статус: `РЕАЛИЗОВАНО`
- Есть: `notification-service` как consumer событий.
- Есть: robots в `mail-service`:
  - антиспам-пометка по сигнатурам (`SPAM`/`[SPAM]`, по mailbox settings),
  - автоответчик с anti-loop и rate-limit,
  - настраиваемые правила сортировки по папкам (через keyword-rules),
  - настраиваемые правила авто-выставления приоритета по ключевым словам,
  - API и UI-настройки роботов (`/api/mails/robots/{mailbox}`, `POST /api/mails/robots`),
  - публикация robot-статусов в статус-ленту (`ROBOT_SPAM`, `ROBOT_FOLDER`, `ROBOT_PRIORITY`).
- Ограничение: не включает ML-классификацию/скриптовый движок enterprise-уровня.

## 5. Интеграция с другими службами (файловые хранилища)
- Статус: `РЕАЛИЗОВАНО`
- Есть: интеграция с MinIO для вложений.

## 6. Авторассылка
- Статус: `ЧАСТИЧНО`
- Есть: отложенная отправка и повтор по расписанию (`/api/mails/schedule`, scheduler в `mail-service`).
- Нет: шаблонов массовых кампаний, сегментации и отдельного маркетингового движка.

## 7. Размножение писем и отправка множеству адресатов
- Статус: `РЕАЛИЗОВАНО`
- Есть: multi-recipient отправка (`recipient` через запятую/`;`), отдельная запись письма на каждого адресата.

## 8. Поддержка протоколов IMAP/POP/SNMP/LMTP и др.
- Статус: `ЧАСТИЧНО`
- Есть: отдельный `protocol-gateway-service` с базовой поддержкой
  - SMTP (`localhost:1025`)
  - POP3 (`localhost:1110`)
  - IMAP (`localhost:1143`)
  - LMTP (`localhost:1124`)
- Есть implicit TLS-порты
  - SMTPS (`localhost:1465`)
  - POP3S (`localhost:1995`)
  - IMAPS (`localhost:1993`)
  - LMTPS (`localhost:2465`)
- Есть STARTTLS для SMTP/POP3/IMAP/LMTP.
- Для SMTP/LMTP добавлена более строгая валидация последовательности/синтаксиса (`EHLO/LHLO`, `MAIL FROM`, `RCPT TO`, `DATA`) и RFC-совместимые `5xx` ответы.
- Есть режим `TLS-required for AUTH` (`PROTOCOL_REQUIRE_TLS_FOR_AUTH=true`): на plain-портах AUTH/LOGIN блокируются, на TLS-портах авторизация разрешена.
- Есть базовые почтовые сценарии для клиентов:
  - IMAP папки `INBOX/Sent/Drafts` (`LIST/SELECT/STATUS`)
  - IMAP `APPEND` для `INBOX/Sent/Drafts` (включая literal-формат `{N}`)
  - IMAP `APPEND` с обработкой флагов (в т.ч. `\\Seen`) и поддержкой optional date-time аргумента
  - IMAP `UID STORE`/`STORE` с пометкой `\\Seen` для `INBOX`
  - IMAP `STORE`/`UID STORE` с поддержкой флага `\\Deleted` (session scope)
  - IMAP `COPY`/`UID COPY` между поддерживаемыми папками (`Drafts/Sent`)
  - IMAP расширенный `SEARCH` (`SUBJECT/FROM/TO/TEXT/OR/NOT/HEADER/BODY/DELETED/UNDELETED`) и `FETCH` (`RFC822.SIZE`, `BODY[HEADER]`, `BODY[TEXT]`)
  - IMAP `SEARCH CHARSET` с валидацией кодировки и ответом `BADCHARSET` для неподдерживаемых значений
  - IMAP sequence-set для `FETCH/STORE/COPY` (`1:5`, `1,3,*`) и UID-set для `UID FETCH/STORE/COPY` (включая `1:*`, диапазоны и `*`)
- Есть расширения IMAP: `NAMESPACE`, `ID`, `ENABLE`, `MOVE`, `UID MOVE`.
- Есть IMAP lifecycle-команды: `UNSELECT`, `EXPUNGE`, `UID EXPUNGE`, `CLOSE` (expunge помеченных `\\Deleted` в рамках сессии).
- `MOVE`/`UID MOVE` выполняют копирование в target и удаление из текущей выбранной папки в рамках текущей IMAP-сессии.
- Протокольный шлюз авторизует пользователей через `auth-service` и работает с письмами через API `mail-service`.
- Нет: реализации SNMP. Протокол осознанно исключён из project scope по решению проекта, так как практической ценности для текущей почтовой системы не даёт.
- Ограничение: enterprise MTA-функции (MX-relay очереди/DMARC-DKIM-SPF/anti-abuse) остаются вне текущего project scope.
- SNMP исключён из scope по согласованию.

## 9. Перенос почтовых ящиков
- Статус: `РЕАЛИЗОВАНО`
- Есть: экспорт/импорт почтового ящика (`/api/mails/export/{mailbox}`, `/api/mails/import`).
- Есть: внутренний API миграции ящика `POST /api/mails/migrate` (`sourceMailbox -> targetMailbox`) на базе export/import с переносом сообщений.
- Есть: фоновая асинхронная миграция через job-модель
  - запуск `POST /api/mails/migrate/async`
  - статус `GET /api/mails/migrate/jobs/{id}`
  - worker в `mail-service` (`mail.migration.poll-ms`) с состояниями `PENDING/RUNNING/DONE/FAILED`.
- Есть: внешний IMAP-import в локальный ящик
  - `POST /api/mails/migrate/imap/import`
  - параметры источника: host/port/TLS/folder/limit
  - импорт в целевой mailbox с проверкой прав отправки в целевой ящик.
- Есть: асинхронный IMAP-import job
  - запуск `POST /api/mails/migrate/imap/async`
  - статус через общий endpoint `GET /api/mails/migrate/jobs/{id}`
  - поля прогресса/шага: `jobType/currentStep/processedCount/totalCount`.
- Есть: асинхронный IMAP-to-IMAP job
  - запуск `POST /api/mails/migrate/imap-to-imap/async`
  - статус через `GET /api/mails/migrate/jobs/{id}`
  - по job отдаются `currentStep/processedCount/totalCount/errorMessage`.
- Есть: UI-мастер IMAP-to-IMAP (async + ручная проверка статуса job).
- Есть: retry policy для async-job миграций (`attemptCount/maxAttempts`, exponential backoff, `nextRunAt`).
- Есть: расширенная диагностика по шагам (`lastErrorStep/lastErrorDetails/diagnosticsJson`) и отображение в UI-статусе мастера.

## 10. Управление доступом и квотами
- Статус: `РЕАЛИЗОВАНО`
- Есть: JWT + gateway validation, ACL общего ящика (`canRead/canSend/canAdmin`), квоты (`quotaMessages/quotaBytes`), API выдачи/отзыва/просмотра доступа.
- Есть: API просмотра ACL по владельцу ящика `GET /api/mails/access/by-mailbox/{mailbox}`.
- Есть: UI-управление ACL и квотами в настройках веб-клиента (выдача/отзыв/просмотр).
- Есть: ужесточение администрирования ACL/квот — операции выдачи/отзыва/просмотра по mailbox доступны только владельцу ящика; добавлена валидация неотрицательных квот.
- Есть: RBAC-группы mailbox (backend)
  - создание/изменение группы с правами `canRead/canSend/canAdmin`
  - добавление/удаление участников группы
  - проверка прав чтения/отправки/администрирования учитывает и direct ACL, и групповые права.
- Есть: role hierarchy для ACL и групп (`VIEWER`, `SENDER`, `MANAGER`, `CUSTOM`) с автопрофилями прав.
- Есть: единый policy-evaluation контур (owner/direct/group) и API проверки решения:
  - `GET /api/mails/access/evaluate/{mailbox}?actor=...`
- Есть: UI-блок в настройках для RBAC-групп (создать группу, удалить, добавить/удалить участника, обновить список).
- Есть: UI-управление правом `canAdmin` и для direct ACL, и для RBAC-групп.
- Есть: нормализация actor/mailbox identity (username/email alias), чтобы владелец мог работать со своим ящиком в формате email.
- Есть: квоты mailbox с usage/remaining и API:
  - `GET /api/mails/quota/{mailbox}?actor=...`
  - `POST /api/mails/quota?actor=...`

## 11. Интеграция с любыми серверами и клиентами ЭП
- Статус: `ЧАСТИЧНО`
- Есть: открытый HTTP API через gateway.
- Есть: базовые протокольные адаптеры IMAP/POP3/SMTP/LMTP в `protocol-gateway-service`.
- Есть: автоконфигурация и autodiscover через gateway:
  - `GET /.well-known/autoconfig/mail/config-v1.1.xml`
  - `GET/POST /autodiscover/autodiscover.xml`
  - `GET /api/client-config/mail`
- Есть: централизованный клиентский профиль подключения (host/ports/TLS socket type) через env-параметры gateway.
- Ограничение: есть рабочая базовая интеграция через открытый HTTP API, SMTP/POP3/IMAP/LMTP и клиентский autoconfig, но это не гарантирует полную совместимость с любыми proprietary/enterprise-клиентами без дополнительных адаптеров и отдельных интеграций.

## 12. Поддержка вложений
- Статус: `РЕАЛИЗОВАНО`
- Есть: upload/download, метаданные, привязка вложений к письму.

## 13. Шифрование
- Статус: `ЧАСТИЧНО`
- Есть: `OpenPgpLiteService` (MVP-уровень), флаги и UI-переключатели шифрования.
- Нет: полноценного OpenPGP/S-MIME key management, trust model, KMS/HSM.

## 14. Электронное подписывание писем
- Статус: `ЧАСТИЧНО`
- Есть: MVP-подпись через `OpenPgpLiteService`, флаги и UI.
- Нет: PKI/сертификатной модели и юридически значимой ЭП.

## 15. Автобэкап
- Статус: `ЧАСТИЧНО`
- Есть: скрипты backup/restore/verify (`ops/backup/backup.ps1`, `ops/backup/restore.ps1`, `ops/backup/verify-backup.ps1`), цикл `run-backup-cycle.ps1`, регистрация/удаление расписания через Windows Task Scheduler (`register-scheduled-backup.ps1`, `unregister-scheduled-backup.ps1`), DR-документация.
- Нет: встроенного кроссплатформенного планировщика внутри самих сервисов (например, оркестраторный CronJob/systemd timer как часть деплоя).

## 16. Механизмы сжатия почты
- Статус: `РЕАЛИЗОВАНО`
- Есть: автоматическое gzip-сжатие тела письма при превышении порога (`bodyCompressed` + прозрачная распаковка при чтении).

## 17. Ответы, пересылки, сохранение копий
- Статус: `ЧАСТИЧНО`
- Есть: Reply / Reply all / Forward в UI, исходящие в outbox, черновики (`saveAsDraft`, папка Drafts).
- Нет: policy-уровня автокопий/BCC-архивирования.

## 18. Объединение ящиков
- Статус: `ЧАСТИЧНО`
- Есть: выбор активного ящика в UI, просмотр делегированных ящиков.
- Есть: объединенный режим `Все доступные ящики` в веб-клиенте (агрегация входящих/исходящих/черновиков/статусов).
- Есть: linked external IMAP accounts (backend API + UI), ручная и фоновая синхронизация во входящие локального mailbox с дедупликацией импортированных писем.
- Ограничение: текущая реализация объединения ограничена локальными mailbox/shared mailbox и linked IMAP accounts через login/password; полноценного enterprise-grade unified inbox для внешних провайдеров с OAuth и push-idle каналом нет.

## 19. Оповещения о доставке и прочтении, требование ответа
- Статус: `РЕАЛИЗОВАНО`
- Есть: `deliveryReceiptRequested`, `readReceiptRequested`, `replyRequired`, `deliveredAt`, `readAt`, endpoint `POST /api/mails/{id}/read`, поток статусов `/api/mails/status/{sender}` и UI-раздел уведомлений.
- Есть: внешний email-канал для отправителя через SMTP relay — при флагах запроса квитанций отправляются `Delivery receipt` / `Read receipt` на внешний адрес отправителя.
- Ограничение: push/webhook-интеграции в сторонние системы по-прежнему не добавлены (канал сейчас email-only).

## 20. Важность и приоритеты писем
- Статус: `РЕАЛИЗОВАНО`
- Есть: `priority` (`LOW/NORMAL/HIGH/URGENT`) в модели/API/UI.

## 21. Авторизация/аутентификация с помощью разных систем
- Статус: `РЕАЛИЗОВАНО`
- Есть: `LOCAL`, `LDAP`, `OIDC` в едином auth endpoint, единый внутренний JWT.
- Есть: режим `AUTO` для входа (`LOCAL -> LDAP -> OIDC`) чтобы пользователь мог входить без ручного подбора провайдера.
- Есть: `GET /api/auth/providers` для явной публикации поддерживаемых провайдеров и default-policy.
- Есть: `401 Unauthorized` для неверных credentials (вместо generic `400`), что корректно обрабатывается веб-клиентом.
- Есть: bootstrap LDAP/OIDC пользователей для dev-окружения (чтобы вход работал «из коробки»).
- Есть: SAML 2.0 assertion login (`POST /api/auth/login/saml`) с проверками issuer/audience/time-window и выдачей внутреннего JWT.
- Ограничение: полный enterprise SSO-поток с SP-redirect/metadata exchange на стороне UI/IdP требует отдельной интеграции с конкретным провайдером.

## 22. Совместное использование почтовых ящиков несколькими пользователями
- Статус: `ЧАСТИЧНО`
- Есть: backend ACL на общий ящик + квоты, чтение/отправка от делегированного ящика, отображение доступных shared mailboxes в UI.
- Есть: UI-администрирование ACL для текущего ящика (создание/изменение/отзыв прав).
- Есть: unified API shared mailbox `GET /api/mails/shared/{actor}` (агрегация прав из direct ACL и RBAC-групп).
- Есть: RBAC-группы mailbox с ролями `VIEWER` / `SENDER` / `MANAGER` / `CUSTOM`, участниками групп и учетом group-based прав в policy evaluation.
- Нет: централизованной enterprise-модели делегирования уровня отдельного IAM/organization directory с расширенными орг-ролями, approval-flow и междоменным администрированием.

---

## Что обновлено в этом статусе
- Перепроверены все пункты по реальному коду проекта, а не по предыдущим пометкам статуса.
- Исправлен пункт 8: статус снижен до `ЧАСТИЧНО`, отдельно зафиксировано, что SNMP сознательно исключён из scope проекта.
- Исправлен пункт 11: статус снижен до `ЧАСТИЧНО`, так как реализована базовая интеграция и autoconfig, но не универсальная совместимость с любыми клиентами без доп. адаптеров.
- Исправлен пункт 18: статус снижен до `ЧАСТИЧНО`, так как unified mailbox реализован в ограниченном варианте.
- Исправлен пункт 22: уточнено, что RBAC-группы и group-based delegation уже реализованы; частичным остается только отсутствие более широкой enterprise-модели делегирования.
- Актуализированы пункты 10/18/21/22 (после внедрения ACL shared mailbox, квот и LDAP/OIDC; для п.18 добавлены linked external IMAP accounts + unified inbox sync).
- Актуализированы пункты 13/14 (OpenPGP Lite как частичная реализация).
- Актуализирован пункт 1 (добавлены mailbox retention policy + фоновый archive/purge контур).
- Актуализирован пункт 15 (добавлены скрипты verify/run-cycle и автоматизация через Windows Task Scheduler; встроенного кроссплатформенного scheduler в сервисах пока нет).
- Актуализированы пункты 6/9/16/17/19 (scheduler, import/export, сжатие, drafts, статус-лента и внешний email-канал квитанций доставки/прочтения).
- Актуализирован пункт 3: добавлен персистентный hop transport pipeline с retry/backoff и API трассировки.
- Актуализирован пункт 4: добавлены настраиваемые robots-правила (антиспам, автоответ, сортировка по папкам, авто-приоритет) и UI/API управления.
- Зафиксировано, что SNMP в рамках проекта исключён из текущего scope.
