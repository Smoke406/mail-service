# Backup And Disaster Recovery

## Цели
- `RPO = 15 минут`: в аварии теряется не более 15 минут данных.
- `RTO = 60 минут`: восстановление сервиса занимает не более 1 часа.

## Контур хранения
- Основной бэкап-сервер: отдельный узел (вне host с приложением).
- Храним:
  - дамп PostgreSQL (`postgres.sql`),
  - архив MinIO (`minio_attachments.tar`),
  - манифест.

## Регламент
- Full backup каждые 6 часов.
- Храним минимум 14 дней.
- Еженедельная проверка восстановления на тестовом контуре.

## Команды
- Создать бэкап:
  - `pwsh ./ops/backup/backup.ps1 -BackupRoot E:\\pochta-backups`
- Восстановить:
  - `pwsh ./ops/backup/restore.ps1 -BackupPath E:\\pochta-backups\\20260409_120000`

## Замечания
- Скрипты рассчитаны на текущие контейнеры `pochta-postgres` и `pochta-minio`.
- Перед restore рекомендуется остановить сервисы записи (`mail-service`, `attachment-service`).
