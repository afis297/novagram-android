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

## Основные возможности

- Темы `NovaGold` и `NovaAmber`, 9 вариантов SVG-иконки лаунчера.
- Раздел настроек NovaGram с отдельной вкладкой «Вне правил Telegram».
- Сохранение удалённых и изменённых сообщений с правилами для отдельных чатов, профилей и топиков.
- Режим призрака (включая настройку для отдельного аккаунта) и сейф чатов с PIN/биометрией.
- Оффлайн-кэш чатов и предзагрузка (чаты из сейфа в оффлайн-кэш не попадают).
- Локальные лимиты сохранённых GIF и избранных стикеров до 10 000 с предупреждением о превышении лимитов Telegram.
- Фильтр Zalgo, пользовательские серверы Telegram, встроенный TG WS-прокси.
- Синхронизация настроек по локальной сети с NovaGram Desktop (секреты прокси исключаются).

Подробный список функций: [FEATURES.md](FEATURES.md).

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
