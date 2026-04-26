# OpenPGP Status

## Реализовано в текущей итерации
- В отправке письма добавлены флаги:
  - `pgpSignRequested`
  - `pgpEncryptRequested`
- В модели и ответе письма добавлены признаки:
  - `pgpSigned`
  - `pgpEncrypted`
- В UI добавлены переключатели:
  - `Подписать (OpenPGP)`
  - `Зашифровать (OpenPGP)`

## Текущее ограничение
- Используется `OpenPgpLiteService` (MVP-обертка), а не полноценный keyring OpenPGP.

## Что нужно для production-grade OpenPGP
1. Персональные keyring-ы пользователей (public/private).
2. Политика ротации и отзыва ключей.
3. Проверка подписи при чтении и статус trust.
4. Интеграция с PKI/хранилищем ключей (Vault/KMS/HSM).
