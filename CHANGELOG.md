# Changelog — NovaGram Android

История изменений **NovaGram Android**.
Формат основан на [Keep a Changelog](https://keepachangelog.com/ru/1.1.0/), версионирование — `<upstream>.<N>[t]`.

## [Unreleased]

### Исправлено
- `MessagesController.getMaxMessageLength()` и `getCaptionMaxLengthLimit()` проверяют реальный серверный флаг `user.premium` вместо `getUserConfig().isPremium()`, чтобы при включённом «Локальном Premium» длинные сообщения снова нарезались по 4096 символов вместо отказа сервера (`MESSAGE_TOO_LONG`).

## [13.4.6.6] — 2026-12-29

### Изменено
- Стабильный релиз на базе Telegram for Android `v13.4.6`, объединяющий тестовые сборки `13.4.6.3t`–`13.4.6.6t`: исправлен `null.provider` (`ApplicationLoaderImpl` в `AndroidManifest_standalone.xml` и `NovagramUpdater`), добавлена большая нижняя кнопка обновления, устранён двойной AB-BA дедлок, переработан WSOLA-фильтр голоса, исправлены `TinyASR`/Groq STT, QR-разрешение камеры и перенесены фиксы OwpenGram.

## [13.4.6.6t] — 2026-12-28 (prerelease)

### Добавлено
- Большая нижняя кнопка обновления в списке чатов (`DialogsActivity`, 48 dp) с автопроверкой (через 5 с и каждые 6 ч), живым прогрессом скачивания и скрытием по долгому нажатию до следующей версии (`NovagramUpdater`).

### Изменено
- Обновлены `README.md`, `README-RU.md` и `FEATURES.md` (добавлены E2EE, Panic-коды, WSOLA-анонимайзер голоса, `TinyASR` + Groq/Whisper STT, перевод, сканер прокси, пользовательские серверы, менеджер загрузок).

### Исправлено
- Исправлен краш встроенного обновления (`Couldn't find meta-data for provider with authority null.provider`): в `AndroidManifest_standalone.xml` возвращён `android:name="org.telegram.messenger.ApplicationLoaderImpl"` (R8 девиртуализировал `ApplicationLoader.getApplicationId()` в `null` для всех `FileProvider`-вызовов); `NovagramUpdater` переведён на `appCtx.getPackageName() + ".provider"` и запуск установщика через живую `Activity` (`startActivityForResult`).
- Перенесены фиксы OwpenGram: отложенное переключение alias иконки лаунчера после ухода в фон (`LauncherIconController`, `AppIconsSelectorCell`), поиск аватаров уведомлений и звонков по server-scoped имени кэша (`FileLoader`, `ImageLoader`, `NotificationsController`, `VoIPService`), устранение бесконечного ретрай-цикла `BALANCE_TOO_LOW` и обработка `STARS_PAID_ONLY` (`StarsIntroActivity`, `StarsController`, `StarGiftSheet`, `AlertsCreator`, `PostsSearchContainer`, `LiveCommentsView`).

## [13.4.6.5t] — 2026-12-28 (prerelease)

### Добавлено
- Прямой пункт «Встроенная расшифровка (TinyASR)» в `Настройки NovaGram`.
- Новые режимы фильтра голоса `Студийный` и `Радио` (итого 9 режимов).

### Изменено
- Переработан DSP фильтров голоса (`NovagramVoiceFilter`): WSOLA питч-шифтер с корреляционным выравниванием фазы, 2-полюсный Butterworth HPF/LPF, плавный шумодав, единичный лимитер, формантный EQ и фазовая диффузия (All-Pass) для режимов `Анонимный` и `Грязный аноним`.
- Удалена дублирующая обёртка `transcribeOffline()` — из кастомного STT оставлен только внешний онлайн API (Groq / Whisper); для локальной расшифровки используется встроенный `TinyASR`.

### Исправлено
- Groq/OpenAI больше не перехватывает `TinyASR` в секретных чатах или при пустом `sttApiKey`, а выбор режима в `SpeechSettingsActivity` сбрасывает `voiceTranscribeMode` в `0`.
- Поправлен clamp `voiceFilterMode` в `NovagramConfig` (`7` → `NovagramVoiceFilter.MODE_COUNT - 1`), чтобы режимы `Студийный` и `Радио` не сбрасывались при перезагрузке/синхронизации.

## [13.4.6.4t] — 2026-12-27 (prerelease)

### Исправлено
- Устранён двойной AB-BA дедлок (`NovagramDeletedMessages` ↔ SQLite и `NovagramHistoryStore.LOCK` ↔ SQLite), вызывавший зависания на 120–584 с и ANR.
- Проверка разрешения `canRequestPackageInstalls()` перенесена **до** скачивания APK в `NovagramUpdater`, добавлено логирование ошибок через `FileLog.e`.

## [13.4.6.3t] — 2026-12-27 (prerelease)

### Исправлено
- Запрос разрешения камеры перед открытием QR-сканера.
- Правки по результатам аудита в апдейтере, сейфе чатов, Panic-очистке, QR, синхронизации и текстах интерфейса.
- Тестовая сборка с новой схемой версионирования `<upstream>.<N>[t]` для проверки встроенного апдейтера.

## [13.4.6-ng2] — 2026-12-24 (prerelease)

- Предыдущий тестовый релиз NovaGram Android на базе Telegram for Android `v13.4.6`.
