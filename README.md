# NovaGram Android

Неофициальный форк [Telegram for Android](https://github.com/DrKLO/Telegram) на базе **`v13.4.6`** с тёплыми темами `NovaGold` / `NovaAmber`, расширенной приватностью, локальным сохранением сообщений, оффлайн-кэшем и встроенным обновлением из GitHub Releases.

Соседний клиент: [NovaGram Desktop](https://github.com/afis297/novagram-desktop).  
Релизы и тестовые сборки: [Releases](https://github.com/afis297/novagram-android/releases).

## Установка и обновления

1. Скачайте подписанный `NovaGram-Android-v*.apk` и `SHA256SUMS` со страницы [Releases](https://github.com/afis297/novagram-android/releases).
2. При необходимости проверьте контрольную сумму:

   ```bash
   sha256sum -c SHA256SUMS
   ```

3. Установите APK.

**Как работают обновления:**
- В настройках NovaGram можно выбрать канал (`стабильный` / `тестовый`), проверить наличие новой версии и установить обновление по кнопке.
- Апдейтер скачивает APK и `SHA256SUMS` только по HTTPS, проверяет SHA-256 и передаёт проверенный файл системному установщику Android.
- Тестовые debug-сборки из ручного запуска CI (`workflow_dispatch`, `channel: test`) выгружаются только в Actions Artifacts и имеют другую подпись — поверх подписанного релиза они не устанавливаются.

## Проверка подлинности

- Сверьте APK с `SHA256SUMS` из того же релиза командой `sha256sum -c SHA256SUMS`.
- Подпись можно проверить через `apksigner verify --print-certs NovaGram-Android-v*.apk`.
- Внутри приложения откройте **Настройки NovaGram → Доверие и версия**: там доступны версия, git-коммит, время сборки (UTC), SHA-256 APK и отпечаток сертификата подписи.

## Свои функции NovaGram

В [FEATURES.md](FEATURES.md) все возможности разделены на наши собственные доработки и функции, унаследованные из OwpenGram / Nagram / Forkgram.

Ключевое, что написано нами в NovaGram Android:
- **Сейф чатов (по аккаунтам)** — блокировка выбранных чатов по PIN/биометрии, скрытие из списка и уведомлений, исключение из оффлайн-кэша.
- **Расширенный оффлайн-кэш и предзагрузка** — предзагрузка по топикам (`getReplies`), сохранение `reply_to` и `edit_date`, лимиты архива и заглушки для незагруженных медиа.
- **Встроенный апдейтер из GitHub Releases** — выбор канала, проверка `NOVAGRAM_GIT_TAG`, HTTPS-загрузка APK и `SHA256SUMS`, установка через `FileProvider`.
- **«Доверие и версия»** — коммит сборки, время UTC, SHA-256 APK и отпечаток сертификата подписи.
- **Локальные лимиты до 10 000** для сохранённых GIF и избранных стикеров с предупреждением о превышении лимитов Telegram.
- **Приватность и правила:** сохранение удалённых/изменённых по чатам, профилям и топикам + быстрые исключения в меню списка чатов, режим призрака для отдельного аккаунта, фильтр Zalgo.
- **Оформление и безопасность:** темы `NovaGold` / `NovaAmber` (синхронизированы с Desktop), 9 SVG-иконок лаунчера, Keystore-шифрование и replay-кэш в LAN-синхронизации (без секретов прокси), доработки `tg-ws-proxy`.

Полный список (наши + унаследованные функции): **[FEATURES.md](FEATURES.md)**.

## Версионирование и релизы

Формат версий: `<upstream>.<N>[t]`, git-тег — `v<version>`:
- `13.4.6.3` — стабильный релиз NovaGram на базе Telegram for Android `13.4.6`.
- `13.4.6.3t` — тестовый подписанный `prerelease` (не помечается как `latest`, виден при включённом тестовом канале).
- Обычные релизы выходят раз в 2–4 недели после 3–5 дней обкатки тестовой сборки; критические фиксы и патчи безопасности — сразу.

## Сборка из исходников

```bash
git clone --recursive https://github.com/afis297/novagram-android.git
cd novagram-android
./gradlew :TMessagesProj_AppStandalone:assembleAfatStandalone
```

Готовый APK: `TMessagesProj_AppStandalone/build/outputs/apk/afat/standalone/app.apk`.  
Ключи подписи и `TELEGRAM_APP_ID` / `TELEGRAM_APP_HASH` передаются через `local.properties` (в `.gitignore`), флаги `-P` или переменные окружения (в CI — через GitHub Actions Secrets).

## Лицензия и благодарности

Распространяется под **GPL-2.0+** ([LICENSE](LICENSE)), как и [Telegram for Android](https://github.com/DrKLO/Telegram).  
Проект не аффилирован с Telegram; ответственность за соблюдение правил сервиса и использование опций «Вне правил Telegram» лежит на пользователе.

Форк [OwpenGram Android](https://github.com/owpengram/owpengram-android-client). Также использовались идеи и наработки [Nagram](https://github.com/NextAlone/Nagram), [Forkgram](https://github.com/Forkgram/TelegramAndroid) и других open-source форков Telegram.
