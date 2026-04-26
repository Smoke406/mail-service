# LDAP + OIDC Auth

## Что реализовано
- Логин через `LOCAL`, `LDAP`, `OIDC` в одном endpoint:
  - `POST /api/auth/login`
  - тело: `{ "username": "...", "password": "...", "provider": "LOCAL|LDAP|OIDC" }`
- Для всех провайдеров выдается единый внутренний JWT проекта.

## Инфраструктура
- `openldap`:
  - URL: `ldap://localhost:389`
  - Base DN: `dc=mail,dc=local`
  - Admin DN: `cn=admin,dc=mail,dc=local`
  - Admin password: `admin`
- `keycloak`:
  - URL: `http://localhost:8087`
  - Realm: `pochta`
  - Client: `pochta-web`
  - Client secret: `pochta-secret`

## Тестовые пользователи
- LOCAL:
  - `demo1` / `Password123`
  - `demo2` / `Password123`
- LDAP:
  - `ldapdemo1` / `Password123`
  - `ldapdemo2` / `Password123`
- OIDC:
  - `oidcdemo1` / `Password123`
  - `oidcdemo2` / `Password123`

## Проверка
1. Поднять стек:
   - `docker compose up -d --build`
2. Открыть `http://localhost:3000/login.html`
3. Выбрать провайдер и выполнить вход.
