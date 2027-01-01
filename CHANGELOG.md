# Changelog — NovaGram Android

История изменений **NovaGram Android**.
Формат основан на [Keep a Changelog](https://keepachangelog.com/ru/1.1.0/), версионирование — `<upstream>.<N>[t]`.

## [Unreleased]

## [13.4.6.7] — 2027-01-01

### Изменено
- Стабильный релиз на базе Telegram for Android `v13.4.6`, объединяющий проверенную тестовую сборку `v13.4.6.7t` (полный пакет фиксов аудита безопасности, E2EE, бэкапов/секретов, passcode/panic, сейфа чатов, офлайн-кэша, истории, LAN-синхронизации, голосового фильтра и CI).

## [13.4.6.7t] — 2026-12-31 (prerelease)

### Изменено
- Улучшен экран «Удалённые сообщения» / «История правок» (`NovagramHistoryActivity`): карточки с закруглёнными углами и бейджами «УДАЛЕНО»/«ВЕРСИЯ»/«ТЕКУЩАЯ», тональные кнопки действий, копирование долгим нажатием на карточку, скруглённое поле поиска с кнопкой очистки, понятные пустые состояния с подсказками, стилизованная кнопка «Показать ещё».
- Дополнительные фиксы аудита Android:
  - `NovagramTags`: догрузка отсутствующих сообщений для reaction-тегов батчами по 50 (раньше обрабатывались только первые 50), слияние локальных reaction-тегов под общим lock (гонка с `setReactionTags`).
  - `SendMessagesHelper`: Pangu on send не применяется к тексту с entities (не сдвигает форматирование/ссылки).
  - `NovagramUpdater`: результат устаревшей проверки канала (stable/test) больше не перезаписывает `cachedUpdate`.
  - `NovagramScanner`: встроенные источники прокси добавляются только при первом запуске, удалённые пользователем не возвращаются.
  - `NovagramDownloadManager`: `trackedFileKeys` ключуется по аккаунту (одинаковый файл в двух аккаунтах больше не зависает).
  - `NovaGramSearchActivity`: исправлены разделы/дубли и локаль поиска настроек.
  - `MainTabsActivity`, `ViewPagerActivity`: long-press News после смены темы, порог `factor >= 1f` для клика/доступности вкладок, очистка view при удалении фрагмента.
  - `NovagramStickerExport`: выбор чата закрывает `DialogsActivity`.
  - `NovagramKeepMessagesActivity`: «Сбросить» сбрасывает ghost и правила топиков.
  - `NovagramConfig`: синхронизация `showSecondsInMessages`/`hideStickerTime`; мастер `disableAnimations` больше не затирает дочерние флаги.
- Тесты и оптимизации Android:
  - Добавлены юнит-тесты `NovagramRegressionTest` (строгий E2EE-префикс, Pangu/CJK+URL, `stripZalgo`, маскирование имён, порядок вкладок, wire-PeerId, проверка и replay HMAC sync-auth, валидация прокси-секрета).
  - `NovagramPangu`: URL рядом с CJK больше не захватывает иероглифы и отделяется пробелом.
  - `NovagramServers.serverScopeKeyForAccount`: кэш scope-ключа с инвалидацией при смене привязанного/кастомного сервера (убран парсинг prefs/JSON на каждый ключ изображения/файла).
  - `NovagramOfflineCache`: экран статистики переиспользует кэш числа сообщений по штампу `length:mtime` вместо повторного парсинга всех снапшотов каждые 5 с.
  - `NovagramDownloadsActivity`: опрос раз в 700 мс останавливается, когда нет активных загрузок/выгрузок.
  - `NovagramProxyHelper`: ключ прокси учитывает secret/логин/пароль (разные секреты на одном `host:port` не склеиваются), дедупликация и сортировка сохраняются через `saveProxyList()`.

### Исправлено
- Дополнительные фиксы аудита Android (2):
  - `NovaGramSettingsActivity`: пресет «Стандартный» сбрасывает все приватные флаги «Приватного»; «Приватный» требует подтверждения ToS; экстренный прокси валидируется до сохранения; CF-тест не подменяет пустой домен; `lockArchive` требует возможность аутентификации; имена чатов в сейфе и папок маскируются в скриншот-режиме.
  - `NovagramE2EE`: нечитаемое зашифрованное хранилище сбрасывается (новые пары снова сохраняются), приём приглашения при уже существующей pending-записи отклоняется (встречные приглашения больше не ломают пару), `acceptCode` синхронизирован.
  - `NovagramTags`: экспорт настроек и `settingsTs` читаются атомарно под локом `NovagramConfig`.
  - `NovagramOfflineCache`, `MessagesController`: маркер прочтения темы форума берётся только из темы (не max с маркером диалога); trim read-tail не удаляет сообщения топиков по диалоговому маркеру.
- Аудит безопасности и стабильности (Android):
  - `NovagramE2EE`, `SendMessagesHelper`: добавлен строгий `hasEncryptedPrefix` для guard'ов отправки/редактирования (обычный base64/hex ≥80 символов больше не уходит открытым текстом).
  - `novagram_backup_rules.xml`, `novagram_data_extraction_rules.xml`, `NovaGramSettingsActivity`: исключены все `novagram_*.xml` и `novagram_history.db*` из cloud-backup/device-transfer; вырезаны API-ключи и прокси-секреты из JSON-экспорта; добавлено подтверждение импорта из буфера и применение/остановка прокси после импорта/сброса.
  - `NovagramPasscode`, `NovaGramPasscodeActivity`, `PasscodeActivity`, `PasscodeView`: fallback `PBKDF2WithHmacSHA1` (`pbkdf2sha1:`) для API < 26, запрет совпадения обычного PIN с panic/mega-panic, `clearAll()` при удалении кода, подпись «Выключено» для `autoLockIn=0`, `performLogout(1)` (отзыв сессии на сервере), сброс `NovagramKeepConfig.resetForWipe()`, очистка обоих полей ввода, вынос дискового wipe в фоновый поток с буфером 64 КБ и одним `sync()`.
  - `NovagramChatVault`, `MessagesController`, `DialogsActivity`, `ChatActivity`, `NovagramOfflinePreloader`, `NovaGramSettingsActivity`: единая проверка сейфа в `checkCanOpenChat` с одноразовым grant (закрывает обходы через уведомления/контакты/профиль), отмена уведомлений и кэша при блокировке, биометрия при снятии защиты, подтверждение «Открыть все», проверка `isLocked` в preloader.
  - `NovagramOfflineCache`, `NovagramOfflinePreloader`, `NovaGramOfflineSettingsActivity`: удаление `.tmp`/`.corrupt` в `deleteChatCache`, очистка prefs при срабатывании лимита размера, `clearCacheAsync` с отменой preload, `cancelAccountPreloads`/`cancelAll`, проверка `isClientActivated()` и `backgroundSyncAccounts` в фоновом цикле, исправлен обратный порядок `LOAD_FORWARD`.
  - `NovagramHistoryActivity`, `NovagramMessageDetails`: диалог подтверждения перед очисткой архива, вынос «Копировать всё» и очистки в фон, `markLocalDeleted` вместо `forgetKept` при удалении записи, лимит высоты снимка (`4096`), `bmp.recycle()` в `finally`, перезапись одного `novagram_shot_latest.png`.
  - `NovagramTags`: применение LAN sync payload на UI-потоке с ожиданием `CountDownLatch`, fallback-обрезка `editHistory`/`deleted` при превышении `MAX_SYNC_BYTES`.
  - `MediaController`, `NovagramConfig`, `ThemeActivity`: проверка результата `reencodePcmToOgg` и `writeFrame != 0` (отмена отправки при сбое фильтра вместо отправки оригинала), сохранение `rawPcm` до отправки (`send == 1`), чётное выравнивание PCM, расширен clamp `setVoiceFilterMode` до `MODE_COUNT - 1`, обновление `settingsUpdatedAt` при сбросе и изменении `bubbleRadius`.
  - `HttpGetTask`, `HttpGetBitmapTask`, `NovagramServers`: лимиты размера ответов (1 МБ текст / 2 МБ изображение), `inJustDecodeBounds` + `inSampleSize` (макс. 1024 px), запрет SVG по HTTP; исправлен бренд «NovaGram (тест)».
  - `.github/workflows/build.yml`: добавлены `persist-credentials: false`, проверка совпадения тега с `APP_VERSION_NAME`, все `uses:` закреплены по полным commit SHA, `publish-release` вынесен в отдельный job.
  - `NovagramHistoryStore`, `NovagramDeletedMessages`, `NovagramKeepConfig`, `NovagramOfflinePreloader`, `MainTabsActivity`, `NovagramVpn`, `NovagramConfig`: защита живых/временных файлов в `pruneMediaArchive`, дедупликация ревизий правок по всем записям и полям `mname`/`mime`, wire-PeerId конвертация в LAN-экспорте/импорте `NovagramKeepConfig`, сохранение `replyToMsgId`/`editDate` в preloader, глобальная подписка `dialogsNeedReload` в `MainTabsActivity`, сохранение состояния `NovagramVpn` и восстановление прокси при выключении опции, фикс `Integer.MIN_VALUE` в `getMaskedName`.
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
