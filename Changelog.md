# Changelog

Кратко: что и зачем изменили. Новое сверху. Одна строка на изменение, без воды.

## 2026-12-27 — запрос разрешения камеры при сканировании QR

- `CameraScanActivity.showAsSheet`: перед показом сканера проверяется `CAMERA`; при отсутствии разрешения запрашивается (с диалогом Settings при постоянном отказе). Раньше вызовы NovaGram (синхронизация по Wi-Fi, E2EE, настройки) открывали сканер без запроса — на чистой установке камера не работала.

## 2026-12-26 — экономия памяти: не поднимать 50 аккаунтов на старте

- `NotificationPermissionDialog`: циклы по `MAX_ACCOUNT_COUNT` (observer и подсчёт непрочитанных) теперь пропускают неактивированные слоты; раньше при первом запуске создавались `MessagesStorage`/`MessagesController`/`ConnectionsManager` для всех 50 аккаунтов (50 `storageQueue_N`, 50 SQLite-баз и ~138 МБ `files/account1..49`).

## 2026-12-26 — иконка тестового сервера OwpenGram

- `ServerSelectFragment`, `ServerInfoFragment`, `res/drawable-nodpi/server_owpengram.png`: унаследованный сервер `152.89.254.50:2398` показывается с логотипом OwpenGram (синий «>») вместо жёлтой иконки NovaGram; иконка NovaGram осталась у приложения (intro/splash).

## 2026-12-18 — сохранение удалённых/изменённых: меню кеша и правила для топиков

- В «Офлайн-режим → Закешированные чаты» у чата появились отдельные настройки «Удалённые сообщения» и «Изменённые сообщения» (По умолчанию / Всегда сохранять / Не сохранять) и «Правила для топиков…» со списком тем и своими правилами.
- `NovagramKeepConfig`: отдельные always/off-наборы для чата и топиков (`dialogId:topicId`), приоритет топик → чат → глобальный переключатель; синхронизация с ПК обменивается `deleted_always/edited_always` и topic-наборами, старые данные мигрируются.
- `MessagesStorage`, `MessagesController`, `ChatActivity`, `NovagramDeletedMessages`, `NovagramHistoryStore`, `NovagramEditHistory`: удаление и правки сохраняются/не сохраняются по правилу топика сообщения (`MessageObject.getTopicIdForMessage`), медиа не сохраняется для запрещённых топиков, topic id пишется в архив; `NovagramKeepMessagesActivity` показывает раздельные режимы.

## 2026-12-18 — офлайн-режим: имена, загрузка чатов, счётчик непрочитанных и пересылка

- Офлайн-авторы: `NovagramOfflineCache`/`MessagesStorage` резолвят реальные имена, фото и чаты из локального SQLite (read-only соединение), не сохраняют локализованные «Deleted Account»/`HiddenName`, перезаписывают старые sentinel-имена, сохраняют `post_author`/`post` и не подменяют реальных пользователей placeholder-ами; для настоящих удалённых аккаунтов остаётся DELETED.
- Офлайн-загрузка чатов: исправлены окно `LOAD_FROM_UNREAD`, порядок `LOAD_FORWARD`, fallback на SQLite при пустом JSON, пустой `messagesDidLoad` вместо вечного спиннера, дедлок `storageQueue` (обработка через `stageQueue`), восстановление `.tmp`/legacy и перенос битых файлов в `.corrupt`; `trimChatFile` не пишет `[]`, убрана ложная чистка по тексту `🔒 `; прелоадер сбрасывает pending-снапшот до `synced_top`.
- Непрочитанные: корректный `readMax`/pending read/`processPendingRead`, kept-deleted сообщения помечаются прочитанными в БД и не искажают счётчики, side-button в чате пересчитывает/сбрасывает счётчик по факту загруженного, `messagesRead` больше не прерывается на первом прочитанном; удаление/очистка чата и logout чистят кэш/pending read.
- Пересылка/выделение: `ChatMessageCell` игнорирует непрозрачные `chat_*BubbleSelectedOverlay` из тем (NovaGold/NovaAmber и др.), текст выделенного/пересылаемого сообщения больше не закрывается сплошным цветом.
- Вкладки: восстановлен прежний порядок по умолчанию (`Новости, Чаты, ...`, ключ `bottom_tab_order_v2`).

## 2026-12-18 — менеджер загрузок, локальные папки, вкладки, скрытие Stories/AI и эффектов

- `NovagramDownloadManager` + `NovagramDownloadsActivity`: отслеживание загрузок/отправок (статус, прогресс, скорость, размер, чат), пауза/продолжение/отмена/повтор, «пауза всем»/«продолжить все», очистка выполненных/истории, сохранение последних 100 записей; вход из офлайн-настроек. Хуки в `FileLoader`/`DownloadController`, строки в отдельных `novagram_download_strings.xml` (EN/RU).
- `NovagramLocalFolders` + `NovagramConfig`/`FilterCreateActivity`/`FiltersSetupActivity`/`MessagesController`/`MessagesStorage`: локальные папки с отрицательными локальными ID (не отправляются на сервер, помечаются «локальная», сохраняются в SharedPreferences по аккаунтам), отображение во вкладках/селекторе и удаление локально.
- `NovaGramSettingsActivity`/`DialogsActivity`/`MainTabsActivity`: раздел «Вкладки» — скрытие нижней панели, порядок и видимость вкладок (Чаты/Новости/Контакты/Настройки/Звонки/Профиль), скрытие вкладок папок и «Все чаты», управление папками.
- Скрытие Stories: `StoriesController`/`StoriesUtilities`/`DialogStoriesCell`/`ProfileStoriesView`/`DialogsActivity` — при `disableStories` не показываются лента/кольца/профили/переходы в историю.
- Скрытие AI: `disableAiEditor` применяется к кнопкам AI в поле ввода/подписях/редакторе/профиле/поиске/суммаризации (`ChatActivityEnterView`, `CaptionPhotoViewer`, `RichEditor`, `UserInfoActivity`, `ChatMessageCell`, `TranslateController` и др.).
- Отключение эффектов: `disableLiquidGlass` (GlassEngine/BlurredBackgroundDrawable → сплошной фон) и master `disableAnimations` (Gooey, launch, Premium-стикеры, реакции, эмодзи-анимации) с настройками в «Основные» и поиске.

## 2026-12-17 — аудит качества (ponytail)

- Офлайн-ядро: исправлены гонки pending-снапшотов и отмены офлайн-чата, слоты параллельной загрузки, кэш `FilePathDatabase` до commit, лимиты/trim/видео, массовая регистрация путей в одной транзакции, дубли задач и лишние отмены медиа.
- Архив удалённых: остановка/освобождение плееров и bitmap при перезагрузках, корректный sample-size, очистка архивных медиа при удалении с откатом транзакций, безопасный экспорт во временный файл, точный SQL-поиск без служебных JSON-полей.
- Прокси: безопасный restart/accept-loop, закрытие WS без задержки, таймауты TLS/handshake и watchdog liveness, cooldown-пробы и очистка, OOM-лимит `MsgSplitter`, согласованные метрики, SNI на API 23, откат занятого порта и точечное обновление UI статуса.

## 2026-12-17 — индикатор «недавно онлайн» контрастнее во всех темах

- `DialogCell.recentOnlineColor`: цвет точки «недавно онлайн» (до 3 часов) теперь проверяется на контраст с фоном списка чатов и отличие от основного цвета онлайн-точки; при недостаточном контрасте (например, в NovaGold/NovaAmber) берётся контрастный голубой/тёмно-синий оттенок, поэтому индикатор не сливается с темой.

## 2026-12-17 — удалённые сообщения: фильтры, просмотр медиа и экспорт

- `NovagramHistoryActivity`: добавлены чипы фильтра по типу медиа (все/фото/голосовые/кружочки/видео/документы) и поиск по тексту, имени чата/диалога и названию типа медиа; фильтры работают в SQL-запросе вместе с пагинацией.
- `NovagramHistoryStore`: новый `queryDeleted` с фильтром по `mk`/`mt`/`mime` и поиском по метаданным; для видеодокументов в снапшот пишется `mk=video`, восстановление `messageFromSnapshot` и `mediaLabel` его понимают.
- `NovagramHistoryActivity`: полноэкранный просмотр видео и кружочков (VideoView + MediaController, ошибки/битые файлы показывают сообщение), остановка голоса/видео при открытии другого плеера и при закрытии экрана; у голосовых появилась кнопка стоп.
- `NovagramHistoryActivity`: экспорт сохранённых удалённых сообщений в ZIP (`deleted_messages.txt` + `deleted_messages.json` + существующие медиафайлы) в фоне с тостом пути; на Android 10+ через MediaStore Downloads/Novagram_deleted, на старых/при ошибке — в `Android/data/.../Download/Novagram_deleted`.
- `NovagramHistoryActivity`: для старых записей с метаданными медиа, но отсутствующим файлом, показывается бейдж «Файл не был сохранён до удаления» вместо пустого превью; добавлены строки `NovagramDeleted*` в `values/strings.xml` и `values-ru/strings.xml`.

## 2026-12-17 — tg-ws-proxy: метрики и fail-fast

- `NovagramTgWsProxy`: добавлены потокобезопасные метрики (`AtomicInteger`/`AtomicLong`) — активные и пиковые соединения, принято/успешно/ошибок, байты вверх/вниз, последний DC/хост/маршрут (direct/CF/Worker/custom/TCP), latency подключения, последняя ошибка, uptime; снимок через `getMetricsSnapshot()`.
- `NovagramTgWsProxy`: per-host cooldown 20 с для direct/worker/custom хостов (CF — прежние 30 с) и пропуск хостов на cooldown при выборе кандидатов; таймауты подключения 7 с direct / 5 с CF / 8 с TCP-relay, WS ping каждые 20 с, очистка cooldown при старте; счётчики active/bytes и закрытие сокетов в `finally`.
- `NovaGramSettingsActivity`: в разделе «Сеть» под настройками tg-ws-proxy показывается живой статус (порт/uptime, соединения, трафик, последний маршрут и ping, последняя ошибка) с обновлением раз в 2 с только пока экран виден; добавлены строки `NovagramTgWsStatus*`/`NovagramTgWsPath*` в `values` и `values-ru`.

## 2026-12-17 — офлайн-кеш: скорость, видео, аватары и параллельная загрузка

- `FilePathDatabase.putPathsKeep`: массовый upsert путей медиа в одной транзакции (`PathRecord`), одним runnable в очередь БД; `NovagramOfflineCache.ensureMediaPathsRegistered`/`registerCachedMediaPaths` и регистрация документов больше не шлют тысячи отдельных `putPathKeep` и не блокируют очередь на seconds.
- `NovagramOfflineCache.saveMessages`: быстрые батчи сообщений одного чата объединяются и пишутся в JSON одним сбросом через 1.2 с (явный `flushPendingWrites`, сброс при чтении и в конце каждой задачи прелоадера / `onPause` экрана настроек), меньше полных перезаписей больших чатов; тяжёлая сборка `getCachedMessagesAsTL`/`hasNewerMessages` больше не держит монитор кеша.
- `NovagramOfflinePreloader`, `NovaGramOfflineSettingsActivity`: ручная загрузка чатов идёт параллельно с настраиваемым числом потоков (`manual_parallel_chats`, по умолчанию 3, 1–8) вместо одного исполнителя.
- Офлайн-кеш видео: видео-документы (`isVideo`) сохраняются и восстанавливаются с `TL_documentAttributeVideo` (длительность/размеры); скачивание видео ограничено настраиваемым лимитом размера (`video_max_size_mb`, по умолчанию 25 МБ, 1–512) для фона и ручной загрузки.
- `NovagramOfflinePreloader`: фоновый лимит фото на чат поднят с 80 до 400; аватары чатов/отправителей (малый размер) ставятся в очередь `FileLoader` в кеш-папку, чтобы аватарки находились офлайн; лимит очереди аватаров на прогон — 250.
- Удалены неиспользуемые battery/charging-заглушки из `NovagramOfflinePreloader` (`isCharging`, `onBatteryIntent`, `cachedCharging*`, `isScreenOffAndDischarging`); добавлено опциональное диагностическое логирование (`diagnostic_logs`, по умолчанию `BuildVars.DEBUG_VERSION`) с префиксом `NovagramOfflineDiag`.

## 2026-12-16 — диалоги, STT, tg-ws-proxy и поля ввода

- `NovagramStickerExport`, `ContentPreviewViewer`, `StickersAlert`, `NovaGramSettingsActivity`: перед отправкой стикера, GIF или пачки добавлен диалог подтверждения с живым превью самого документа (одиночный стикер/GIF 150dp, для пачки — до 4 превью), отправка и буллетен выполняются только после «Отправить».
- `TranscribeButton`: онлайн-расшифровка больше не записывает ошибку как текст расшифровки и не блокирует повтор; ошибки HTTP/Groq разбираются (401/неверный ключ, блокировка по стране/региону `unsupported_country`/403 Groq, 429, общий API/сеть/HTML), показываются буллетеном или тостом, а `voiceTranscriptionOpen` сбрасывается.
- `NovagramTgWsProxy`: `connectWebSocket()` теперь задаёт SNI (`setServerName`) и для `mappedIp` использует `MappedSSLSocketFactory`/`MappedSSLSocket`, переписывая адрес TCP-подключения на `149.154.167.220` (и DC-маппинг) — раньше `setSocketFactory` игнорировался для `wss://`, прокси ходил на заблокированный `149.154.167.99`, а Worker/CF-домены падали без SNI.
- `assets/*.attheme`, генератор тем: добавлены недостающие `chat_messagePanelCursor`, `dialogInputFieldActivated`, `actionBarDefaultArchivedSearchPlaceholder`; подчёркивания полей ввода стали видимыми; в `NovagramConfig` `bubbleRadius = -1` из синхронизации с ПК больше не превращается в 0 (квадратные пузыри).

## 2026-12-17 — скорость открытия офлайн-чатов

- `NovagramOfflineCache.getCachedMessages()` больше не вызывает `registerCachedMediaPaths()` на каждом чтении: для большого чата это тысячи `putPathKeep` и `flushWrites` под монитором кеша, из-за чего открытие офлайн-чата зависало на минуты (storage-поток ждал монитор в `getCachedMessagesAsTL`).
- Регистрация медиапутей в `FilePathDatabase` теперь выполняется один раз при офлайн-открытии чата (`ensureMediaPathsRegistered`) и сбрасывается при перезаписи снапшота; из `applyPhotoPaths` тяжёлая регистрация убрана.
- Потоки `NovagramOfflineCache` / `NovagramOfflineStats` получили имена для диагностики.

## 2026-12-17 — сохранение удалённых сообщений с медиа и офлайн-медиа

- Удалённые сообщения: фото, голосовые, кружочки (видеосообщения) и картинки-документы теперь проактивно скачиваются для чатов с включённым сохранением удалённых; при удалении файл копируется в `files/owp_deleted_media`, чтобы очистка кеша Telegram его не удалила.
- Экран «Удалённые сообщения» показывает превью фото (по нажатию — на весь экран), проигрывает голосовые и кружочки прямо в карточке.
- Офлайн-кеш: сохраняются голосовые, кружочки и картинки-документы (с атрибутами для распознавания и путями в audio/video/document-кеше), а не только фото/стикеры/GIF.
- Офлайн-кеш: удалённые сообщения помечаются `deleted` и не вытесняются обрезкой прочитанного хвоста и лимитом сообщений на чат; при повторном сохранении сохраняются их медиапути.

## 2026-12-17 — стабильность tg-ws-proxy

- `NovagramTgWsProxy`: убран fallback на legacy-хосты `pluto/venus/aurora/vesta/flora.web.telegram.org` (после разового таймаута `.220` они кэшировались как «рабочие», но данные через них не проходили); добавлены cooldown для упавших CF-доменов, уменьшенный таймаут CF (5с) и `flush` сплиттера при закрытии.
- `LaunchActivity`: диалог ошибки прокси больше не выключает локальный `tg-ws-proxy` при закрытии и не показывается для него — вместо этого мост перезапускается; раньше закрытие диалога выставляло `proxy_enabled=false`, оставляя переключатель NovaGram включённым, и Telegram уходил на заблокированные прямые IP.
- `ApplicationLoader`: при возврате в приложение локальный прокси восстанавливается, если нативный прокси оказался выключен.

## 2026-12-17 — офлайн-загрузка, частота и прокси в фоне

- `NovagramOfflinePreloader`, `NovagramOfflineCache`, `ConnectionsManager`: убрано ограничение офлайн-загрузки «только на зарядке» и остановка задач при разряде/выключенном экране; фото/стикеры в live-кеше снова сохраняются без зарядки.
- `NovagramOfflineCache`, `NovaGramOfflineSettingsActivity`: добавлена настройка «Частота фоновой загрузки» (5/15/30 мин, 1/3/6 ч, «Только вручную»; по умолчанию 15 мин), фоновая загрузка дросселируется по выбранному интервалу с увеличенными паузами между запросами.
- `NovagramTgWsProxy`: все WebSocket-хосты Telegram (`kws*.web.telegram.org`) направляются на рабочий IP `149.154.167.220` — устранены 7-секундные таймауты на заблокированных IP `.99`/`.100`/`.209`.
- `NovagramTgWsProxy`: для DC1/DC3/DC5 (и как fallback для DC2/DC4) добавлен автоматический обход через публичный пул Cloudflare-прокси доменов `kws{dc}.<domain>` (как в Flowseal tg-ws-proxy) — край `.220` отдаёт для них чужой сертификат `*.telegram.org`, из-за чего подключение к DC3 бесконечно переподключалось.
- `NovagramTgWsProxy`: исправлена передача MTProto-трафика в Telegram `/apiws` — добавлен `MsgSplitter` (разбивает TCP-поток на отдельные MTProto-пакеты, по одному WebSocket-фрейму на пакет, abridged/intermediate/padded) и генерация свежего `relay_init` по схеме Flowseal вместо переиспользования клиентского proxy-init; без этого сервер не отвечал на запросы истории, и чаты оставались на скелетонах.
- `NovagramConfig`: «Выключать прокси в фоне» включено по умолчанию (миграция через новый ключ `tg_ws_stop_in_bg_v2`); при уходе приложения в фон прокси и фоновые офлайн-загрузки останавливаются, при возврате — поднимаются заново.

## 2026-12-16 — поиск настроек, длинные строки и поля ввода

- `NovaGramSearchActivity`, `UniversalAdapter`, `TextCell`: результаты поиска настроек стали двухстрочными — название и раздел отдельной подписью, больше не обрезаются; в поиск добавлены недостающие пункты (радиусы стикеров/GIF, режим призрака по типам чатов).
- `TextCheckCell`, `UItem`, `NovaGramSettingsActivity`: длинные подписи переключателей переносятся на две строки вместо обрезки; сокращены длинные строки сети/стикеров, «NovaGram settings & mods» и `Passcode` переведены, «Local Telegram Premium» и подписи STT/перевода приведены к русскому виду.
- `NovaGramSettingsActivity`, `NovagramTagsUI`: текстовые диалоги (STT, перевод, фильтры, домены, теги) используют `EditTextBoldCursor` с цветами текущей темы, курсором и видимой линией поля — текст больше не чёрный на тёмном фоне.
- `Theme.getAssetFile`: копирование `.attheme` из assets повторяется, если файл старше установленного APK, поэтому обновлённые темы применяются сразу после установки, даже при совпадающем размере файла.

## 2026-12-16 — возвращены тёплые пузыри NovaGold/NovaAmber

- `assets/novagold*.attheme`, `assets/novaamber*.attheme`, `Theme.java`, `novagram_theme.cpp`, `novagram_settings_box.cpp`: `NovaGold`/`NovaAmber` возвращены к прежней тёплой палитре с золотыми/янтарными пузырями и фоном (`NovaGold` — `#0D0C08`/`#26200E`/`#594507`, `NovaAmber` — `#0E0E10`/`#211F19`/`#3A3015`), синие пузыри Telegram убраны; превью в галерее и маркер `novagram-theme-v7` обновлены.

## 2026-12-16 — темы Android как на десктопе

- `assets/*.attheme`, `Theme.java`: встроенные темы мобилки пересобраны из тех же `ThemeSpec`/палитр, что и на десктопе (`amoled.attheme`, `novagram_night.attheme`, `novaneon.attheme`, `novagold*.attheme`, `novaamber*.attheme`, `black_green.attheme`, `catppuccin_mocha.attheme`, `dracula.attheme`); `NovaGram Dark` теперь фиолетовая (`#7C5CFF`, пузыри `#1A2030`/`#2A1F4D`), `AMOLED Dark` — чёрная с белым акцентом `#F4F4F5` вместо синего, `BlackGreen` — палитра `black-green.tdesktop-theme` (`#111311`/`#161916`/`#323933`); обновлены превью тем и палитры акцентов.
- `black.attheme`, `Theme.java`, `NovagramConfig.java`: добавлена отсутствовавшая тема `Black` (`#09090A`/`#1E1E22`/`#2A2A30`, акцент `#E4E4E7`); убран старый fallback, из-за которого `AMOLED Dark` и `Black` при синхронизации с ПК открывались как `Night`; синхронизация `activeTheme` теперь находит все темы по имени.
- `novagram_settings_box.cpp`, `novagram_theme.cpp` (desktop): превью `BlackGreen` использует реальный акцент темы `#00FF11`, а импорт `activeTheme` дополнительно принимает старое имя `AMOLED`.

## 2026-12-16 — производительность на слабом устройстве (Redmi, LineageOS 15)

- `ApplicationLoader`, `ConnectionsManager`, `FileLoader`: при старте инициализируются только слот `0` и реально активированные аккаунты, а не все 50 (`MAX_ACCOUNT_COUNT` поднят форком); сетевой receiver и статические циклы `setLangCode`/`setRegId`/`setSystemLangCode`/`setProxySettings` проверяют `isInitialized`. Ушли 49 лишних `storageQueue_N`, нативных движков, БД и `stats2.dat`-шторма.
- `LocationController.getLocationsCount()`, `FragmentContextView`, `SharingLocationsAlert`, `LocationSharingService`, `StopLiveLocationReceiver`: циклы по всем 50 слотам пропускают неактивированные аккаунты. Раньше `getLocationsCount()` вызывал `LocationController.getInstance(a)` для каждого слота, а его конструктор создавал `MessagesStorage`/`ConnectionsManager` — это был второй источник 50 очередей и 50 нативных потоков при входе на экран чатов.
- `DialogCell`: кастомные эмодзи в списке чатов используют `CACHE_TYPE_NOANIMATE_FOLDER` на устройствах AVERAGE/LOW и при отключённой анимации эмодзи в LiteMode; список в простое перестал постоянно перерисовываться (222 кадра/5с → 0).
- `Choreographer60FpsContent`: `Choreographer`-колбэк ставится только при наличии работы и снимается, когда подписчиков/инвалидаций не осталось (раньше после первого использования крутился каждый vsync вечно).
- `EllipsizeSpanAnimator`: вместо шести платформенных `ValueAnimator` с `AnimatorSet` — один лёгкий тикер 20 fps; анимация «...» в заголовке `Подключение прокси...` больше не жжёт ~5% CPU на слабом телефоне.
- `DialogCell`: точка недавнего онлайна больше не рисуется жёстко-жёлтым (`0xFFF5A623`), который в темах с жёлтым `chats_onlineCircle` сливался с точкой обычного онлайна. Теперь цвет берётся контрастным сдвигом от цвета онлайн-точки темы (сдвиг оттенка +150°, для жёлтого — сине-голубой, для зелёного — сине-фиолетовый).
- `NovagramConfig`, `MediaDataController`: «Избранные стикеры без лимита 200» и «Сохранённые GIF без лимита 200» (включены по умолчанию): избранные стикеры и GIF хранятся в локальной `web_recent_v3` до 10000 записей, серверные списки при загрузке объединяются с локальными (лишние не затираются), UI показывает весь список; массовое добавление стикерпака в избранное (`addAllToFavorites`).
- `NovagramStickerExport`, `NovaGramSettingsActivity`, `ContentPreviewViewer`, `StickersAlert`: отправка/бэкап в выбранный чат — все избранные стикеры, все сохранённые GIF, выбранный стикерпак (с кнопкой «Добавить все в избранное» в меню пака) и одиночный стикер/GIF из контекстного меню превью; отправка идёт очередью по 100 мс, чтобы не потерять накопленное при уходе с форка.
- `NovagramTgWsProxy`, `NovagramConfig`, `NovaGramSettingsActivity`, `NovaGramSearchActivity`: в мобильный `tg-ws-proxy` добавлены Cloudflare Proxy (свой домен, `/apiws?dc=N`) и Cloudflare Worker (список доменов через запятую, `/apiws?dst=<DC IP>&dc=N`, перебор с автопереключением, SNI/Host по домену) по аналогии с десктопом; добавлены переключатели, поля ввода, тесты домена, экспорт/импорт настроек и поиск по настройкам.
- `NovagramProxyHelper.checkAndSwitchProxyOnNetworkChange`, `ProxyRotationController`: авто-переключение прокси считало рабочий прокси «мёртвым» на Wi‑Fi/мобильной сети, потому что `pingWifi/availableWifi` не сохраняются в `proxy_list` и после старта равны нулю. В результате NovaGram подменял выбранный прокси (например, `ocean.brenktech.com:8443`) на случайный низкопинговый из старого скана (`pub.ultra-fast.cc:443`) и залипал в «Подключение прокси…». Теперь текущий прокси считается живым при наличии общего `available/ping`, закреплённый прокси не трогается, выбор при переключении сохраняется в prefs, а проверка/ротация не запускается при выключенной ротации. Проверено на устройстве: после установки все соединения идут через `ocean.brenktech.com:8443` (оба IP домена), заголовок «Подключение прокси…» исчез, чаты обновляются, в простое CPU 0%, сокетов к `127.0.0.1:1080`/`pub.ultra-fast.cc` нет.
- `NovagramOfflineCache.writeChatMessages`: убран `fsync` на каждый снимок офлайн-кеша (пишется во временный файл и атомарно переименовывается); фоновый прелоадер при зарядке больше не вызывает многомиллисекундные f2fs-задержки.

## 2026-12-15 — перенос функций с ПК, призрак и настройки

- `NovaGramSettingsActivity`: исправлены совпадавшие ID секций и кнопок (101–106), из-за которых строки открывали не тот экран; превью сообщений сразу перерисовывается при переключении секунд, голосов опросов и числа пересылок; порядок раздела «Чат» — сначала влияющие на превью, остальные по алфавиту; добавлены переключатели новых функций и поиск по ним.
- `MessageDrawable`, `ChatActivity`: кеш формы пузыря пересоздаётся при смене хвоста/радиуса/скругления, а видимые ячейки перестраиваются при изменении текста.
- `MessagesController`, `SendMessagesHelper`, `ChatActivity`: прочтение при ответе и «Отметить прочитанным» обходят призрак через `bypassGhost`; в меню чата — выбор режима призрака (по умолчанию / всегда / никогда) на чат.
- `ChatActivity`: пункт «Копировать/переслать без автора» в панели действий для нескольких сообщений показывается, когда все выбранные можно переслать (и чат не защищён от пересылки), и открывает выбор чата с `drop_author` для всех сразу.
- `NovagramPangu`, `SendMessagesHelper`, `MessageObject`: Pangu (пробелы между CJK и латиницей) при отправке и получении, отправка без форматирования.
- `NovagramConfig`, `MessagesController`, `MediaDataController`, `BotWebViewSheet`, `BotWebViewAttachedSheet`, `ChatAvatarContainer`, `DialogCell`, `LocaleController`, `ChatActivity`: портированы с ПК отключение облачных черновиков, неограниченные локальные папки и закрепления, блокировка мини-приложений и HTML-виджетов ботов, скрытие счётчика онлайн, локальный последний онлайн, значок призрака у удалённых аккаунтов, свой аватар в группах, автоархив не-контактов, «Открыть как JSON», скрытие сообщений заблокированных.
- `NovagramTgWsProxy`, `ApplicationLoader`: прокси перестаёт жечь батарею в фоне — при остановке закрываются все клиентские сокеты и WebSocket-сессии (раньше потоки висели до таймаута), убраны 2-минутные таймауты простоя, ограничен пул потоков (до 32 с именованными daemon-потоками), а при «Останавливать в фоне» Telegram-прокси отключается вместо бесконечных переподключений к закрытому порту 127.0.0.1 и включается обратно при возврате в приложение; в фоновом процессе прокси не стартует до появления активности.
- `NovagramHistoryStore`: `PRAGMA synchronous=NORMAL` перенесён в `onConfigure` вместо каждого обращения к БД — убран спам `SQLiteLog: Safety level may not be changed inside a transaction` (тысячи строк на старте) и лишние вызовы SQLite на каждый запрос.
- `NovagramHistoryStore`, `NovagramHistoryActivity`: схема БД v2 со структурированными полями (текст, отправитель, дата, медиа, реакции), миграция и бэкфилл из старых снимков, поиск по полям, кнопка «Копировать всё», реакции и просмотры в карточках.

## 2026-12-15 — жёлтые темы и превью настроек

- `NovagramHistoryStore`, `NovagramDeletedMessages`, `NovagramEditHistory`: удалённые и изменённые сообщения перенесены в SQLite с полными TL-снимками и JSON-снимками (текст с entities, медиа, пересылка, ответ, даты, просмотры) без лимитов; старые SharedPreferences мигрируют, локальное удаление чистит запись и вложение, синхронизация обменивается расширенными `deleted` и `editHistory`.
- `NovagramHistoryActivity`, `ChatActivity`: добавлены просмотрщики удалённых сообщений и истории правок с поиском, копированием, удалением и очисткой; в меню чата — «Удалённые сообщения» и «Очистить удалённые», в меню сообщения — «История правок».
- `MessagesStorage`, `ChatActivity`, `NovagramConfig`: убрана дописка `✏️ [Было: ...]` в текст при правке; старая версия сохраняется до применения правки.
- `assets/novaamber_*.attheme`, `assets/novagold*.attheme`: исправлены контрасты (иконка действий профиля, счётчики, иконки контактов, switch-thumb, выбранные подписи/галочки), убраны синие остатки IV-кнопок и архива, добавлены цвета recorded voice.
- `ThemePreviewMessagesCell`, `NovaGramSettingsActivity`: превью показывает шапку пересылки с датой, просмотры/репосты и реакции, а переключатели в настройках сразу перерисовывают его.
- `NovaGramSettingsActivity`: поиск по настройкам теперь доводит прокрутку до найденной строки и подсвечивает её после создания списка (позиция запоминается до появления `listView`).
- `BlurredBackgroundDrawable`, `GlassFadeBlurredDrawable`, `BlurredBackgroundDrawableViewFactory`, `BlurredBackgroundProviderImpl`, `SimpleActionBar`, `ActionBar`, `DialogsActivity`, `MainTabsActivity`, `ChatActivity`, `ChatActivityEnterView`, `ChatInputViewsContainer`, `FragmentSearchField`, `GlassTabView`: в «Плоском дизайне (PrimeGram)» стеклянные поверхности, размытие, тени, скругления и «островки» заменяются сплошными плоскими панелями без лишних отступов.
- `NovagramTgWsProxy`: исправлены offsets AES-CTR встроенного `tg-ws-proxy` (64-байтный init пропускают только `cliDec` и `wsEnc`, потоки от сервера идут с нуля).

## 2026-12-12 — лёгкие фичи из форков: список чатов и заголовок

- `NovagramConfig`: новые переключатели `hideAllChatsTab`, `hideDialogsSearchField`, `hideContactsInDialogs`, `hideSendAsButton`, `hideShareButton`, `hideReactions`, `centerActionBarTitle`, `hideActionBarStatus`; сохраняются в prefs и участвуют в обмене настройками.
- `DialogsActivity`: вкладка «Все чаты» скрывается при наличии папок и выбирается первая доступная; строка поиска физически освобождает высоту (все `SEARCH_FIELD_HEIGHT` переведены на `searchFieldHeight()`), а не просто прячется.
- `Adapters/DialogsAdapter`: блок контактов под списком чатов отключается.
- `DialogsActivity` + `ChatAvatarContainer`: заголовок списка и чата центрируется; статус («N участников», «был в сети», «печатает») скрывается.
- `ChatActivityEnterView`: аватар «Отправить как» не показывается.
- `ChatMessageCell`: у сообщений скрывается боковая кнопка «Поделиться» и блок реакций.
- `NovaGramSettingsActivity`: тумблеры в «Основные → Список чатов», «Заголовок и панель действий» и «Чат → Дополнительно».

## 2026-12-11 — быстрые фичи из Nagram/AyuGram и разделы настроек

- `NovaGramSettingsActivity`: настройки разложены по разделам «Сообщения», «Стикеры и GIF», «Оформление», «Приватность», «Офлайн», «Призрак» и «В планах»; в конце виден список того, что переносим дальше (история, Message Shot, LLM-переводчик, сетевой лог, подсветка кода).
- `NovagramConfig`: добавлены `showMessageId`, `editedMark`/`deletedMark`, `showServiceTime`, `unlimitedRecentStickers`, `hideFolderCounters`, `removeMessageTail`, `simpleQuotes`, `stickerShape`, `addCommaAfterMention`, `doubleTapAction`, `disableStories`; всё сохраняется и участвует в обмене настройками.
- `ChatMessageCell`: ID сообщения в строке времени; свои текстовые метки изменённого/удалённого вместо иконок; форма стикеров (скруглённые/как пузырь); простые цитаты без цветной подложки; двойной тап можно переключить с реакции на ответ или выключить.
- `ChatActionCell`: время у сервисных сообщений.
- `NovagramMessageDetails` (новый): пункт «Детали сообщения» в меню — ID, чат, даты, отправитель, источник пересылки, медиа и состояние отправки.
- `MediaDataController`: при включённом «без лимита 20» недавние стикеры хранятся до 100 вместо 20.
- `DialogsActivity`, `MainTabsActivity`: скрытие счётчиков папок; отключение историй убирает верхнюю ленту.
- `MessageDrawable`: убрать хвост пузыря; `ChatActivity`: запятая после упоминания.
- `MessagesStorage`: сохранённые изменённые сообщения используют настраиваемую метку.

## 2026-12-11 — синхронизация удалённых сообщений в фоне

- `NovagramDeletedMessages` (новый): сохранённые удалённые сообщения и надгробия «пользователь удалил сохранённое» хранятся по паре `dialogId:mid`, а не по одному `mid`; вместе с текстом, датой, отправителем и флагами.
- `MessagesStorage`, `MessageObject`, `ChatActivity`, `MessagesController`: глобальный набор `deleted_messages(mid)` заменён на `NovagramDeletedMessages`; удаление в одном канале больше не помечает сообщения с тем же id в других чатах. Таблица удаляется миграцией БД 187.
- `NovagramTags`, `NovagramSyncJob` (новый), `ApplicationLoader`, `AndroidManifest.xml`: часовая синхронизация переведена с `Handler` на persisted `JobScheduler`, поэтому выполняется и после убийства процесса; в обмен добавлены сохранённые сообщения и надгробия.
- `NovagramKeepConfig`: синхронизация `/api/keep` теперь передаёт и состояние удалённых сообщений.
- `MessagesStorage`: при серверном удалении текст сообщения сохраняется для десктопа; пакетные удаления пишут настройки один раз (`beginBatch`/`endBatch`).
- `ProxyListActivity`: после мержа 13.4.6 экран прокси обращался к `actionBar`, хотя включён `useSimpleActionBar()`, — падал при открытии. Меню переведено на `simpleActionBar`, а бюллетени закрепления и очистки сканера получают `R.raw.ic_pin`/`R.raw.ic_unpin`/`R.raw.ic_delete` вместо `R.drawable`.
- `NovagramOfflineCache`: сохранённый GIF/видео регистрировался в `file_to_path` только как `MEDIA_DIR_VIDEO`, а `FileLoader.getPathToAttach()` для анимированных GIF спрашивает `MEDIA_DIR_DOCUMENT`. Путь не находился, и уже скачанный файл показывался размытым с кнопкой загрузки, а просмотрщик открывался чёрным. Теперь один и тот же путь пишется под типами видео, документа и кеша (`registerCachedDocumentPath`); заодно это чинит стикеры/вложения из офлайн-снимков.

## 2026-12-03 — офлайн: отправители, фото, прочитанное
- `NovagramOfflineCache`: в снимок теперь пишется имя отправителя (`resolveSenderName`) и id/размер фотографии (`fillPhotoMeta`); на холодном старте без сети `UserObject.getUserName` для отсутствующего в памяти пользователя отдавал `DELETED`, поэтому в чате все сообщения подписывались «DELETED», хотя в списке чатов имена были.
- `NovagramOfflineCache.getCachedMessagesAsTL`: недостающие отправители восстанавливаются заглушкой `TL_user` (`min = true`) из сохранённого имени и отдаются через `putUsers(..., true)`, в SQLite не попадают. Для личных чатов заглушка строится из имени собеседника.
- `NovagramOfflineCache.buildOfflinePhoto`: раньше возвращал `null`, если файла нет на диске, и фото-сообщение превращалось в пустой пузырь. Теперь location собирается из сохранённых `photoVolume/photoLocal/photoDc`, и FileLoader докачивает картинку.
- `NovagramOfflinePreloader`: в снимок записываются `photoName/photoVolume/photoLocal/photoDc/photoReference` — по ним путь к фото восстанавливается после очистки кеша.
- `NovagramOfflineCache.keepReadMessages` (новый, настройка «Хранить прочитанных сообщений», по умолчанию 0 = всё): `trimReadTail` вызывался с жёсткой константой 100 и при каждом старте/синке срезал прочитанную историю до 100 сообщений — отсюда «прочитанные не сохраняются». Глубина больше не срезается, 100 осталась как значение для ручного выбора.
- `NovagramOfflinePreloader`: цель предзагрузки (`unread + keepRead`) при `keepRead == 0` теперь берётся как `unread + limitMessagesPerChat`, иначе докачивалось бы ровно ноль прочитанных.

## 2026-12-01 — оформление под иконку, прокси на входе, удалённые по чатам, чистка строк
- `DialogsActivity`: пункт «Прокси» в боковом меню показывался только если прокси уже включён, поэтому добавить его из меню было нельзя. Условие `proxyVisible` убрано, пункт виден всегда.
- `Theme`: добавлены встроенные темы `NovaGram` и `NovaGram Dark` с акцентным `#F9C80E` — цветом иконки. Ассеты `novagram.attheme` / `novagram_night.attheme` сгенерированы из стоковых day/night с подменой 32 акцентных ключей.
- `Theme.uiRound()` + `SharedConfig.uiRadius`: стоковые радиусы скруглений захардкожены сотнями `dp(...)`, поэтому масштабируются в центральных фабриках (`createRoundRectDrawable`). Не трогает пузыри сообщений — у них своя настройка `bubbleRadius`.
- `NovaGramSettingsActivity`: добавлен раздел «Оформление» со скруглением интерфейса (0/8/14/18/24 dp).
- `mipmap-*/ic_launcher.webp`: legacy-иконка (Android < 8) была квадратной. Скруглена по суперэллипсу 22.5 % стороны, углы прозрачные.
- `NovagramKeepConfig` (новый): per-chat переключатели сохранения удалённых и изменённых сообщений. Три набора — «всегда сохранять», «не сохранять удалённые», «не сохранять изменённые»; чат без записи наследует глобальный тумблер.
- `MessagesStorage` (14924, 14677, 14720, 16365) и `ChatActivity` (26428, 26768): глобальные проверки `NovagramConfig.saveDeletedMessages` / `saveEditedMessages` заменены на per-chat `NovagramKeepConfig.keepDeleted(dialogId)` / `keepEdited(dialogId)`.
- `NovagramKeepMessagesActivity` (новый): экран исключений, чаты со своим правилом идут первыми, плюс обмен настройками с десктопом по локальной сети (POST `/api/keep`, порт 24545, как у синка тегов).
- `NovaGramSettingsActivity`: 30+ захардкоженных строк вида `isRu ? ... : ...` переведены в `strings.xml` (en + ru). Экраны настроек больше не держат текст в коде.
- `PrivacySettingsActivity`: офлайн-блок (7 строк: only-Wi-Fi, загрузка фото, «скачать все», лимиты, очистка кеша, заголовок и описание) удалён из стандартных настроек приватности — он дублировал `NovaGramOfflineSettingsActivity`, куда ведёт пункт в NovaGram. Убраны поля, обработчики кликов, отрисовка и классификация типов строк.
- `NovaGramOfflineSettingsActivity`: 30 конструкций `isRu ? ... : ...` заменены на `LocaleController.getString` / `formatString`, метод `isRussian()` удалён как неиспользуемый. Добавлено 44 ресурса (en + ru).
- `strings.xml`: удалены 7 осиротевших после переноса офлайн-блока ключей (`NovagramOfflineOnlyWifi`, `NovagramOfflineLoadPhotos`, `NovagramOfflinePreloadAll`, `NovagramOfflineLimits`, `NovagramOfflineClearCache`, `NovagramOfflineCache`, `NovagramOfflineCacheDesc`).

## 2026-12-01 — расход батареи: батчинг записи снапшотов, учёт экрана и зарядки
- `NovagramOfflineCache.updatePhotoPathAsync`: каждый `fileLoaded` перечитывал и перезаписывал весь JSON чата с `fsync` — на 400 фото это 400 полных перезаписей файла. Теперь пути копятся в `pendingPhotoPaths` и сбрасываются одним проходом на чат раз в секунду, на отдельном демон-планировщике минимального приоритета, чтобы не блокировать `cacheExecutor`.
- `NovagramOfflineCache.getCachedMessageCount`: фоновый проход спрашивал счётчик для 40 диалогов и каждый раз парсил весь JSON. Теперь результат кешируется по отпечатку `length:lastModified` файла.
- `NovagramOfflineCache.writeChatMessages`: `mainUserInfoChanged` уходил на каждую запись снапшота, а `MainTabsActivity` на него перезагружает аватар профиля. Уведомление склеено до одного раза в 30 с.
- `NovagramOfflineCache.trimReadTailsThrottled`: новый вариант `trimReadTailsAsync` с ограничением раз в 5 минут и пропуском чатов, у которых read-маркер не сдвинулся — раньше каждый проход синхронизации перечитывал все снапшоты.
- `NovagramOfflinePreloader.scheduleBackgroundSync` / `runBackgroundSync` / `runPreload`: добавлен учёт питания. При погашенном экране и работе от батареи проход не стартует и прерывается на середине; на батарее cooldown поднят с 1 до 10 минут; состояние зарядки кешируется на минуту.
- `NovagramOfflinePreloader.PreloadTask`: поле `manual` — загрузка, запрошенная пользователем, не прерывается проверкой батареи.
- `NovagramOfflinePreloader.notifyProgress`: `mainUserInfoChanged` на каждый батч склеен до одного раза в 30 с.

## 2026-11-29 — оффлайн-режим: листание истории, лимит прочитанного, отправка прочтений на сервер
- `OwpengramOfflineCache.getCachedMessagesAsTL`: у `LOAD_FORWARD` не было своей ветки (окно резалось как `LOAD_BACKWARD`), из-за чего листание вниз упиралось в конец. Теперь `LOAD_FORWARD` берёт строго новее `maxId` и отдаёт oldest-first, как `MessagesStorage.getMessages`.
- Там же: `LOAD_FROM_UNREAD` центрировал окно на первом непрочитанном и обрезал новые непрочитанные. Теперь окно начинается ОТ первого непрочитанного и идёт вниз — это и был баг «1400 непрочитанных, пролистал 100 и всё кончилось».
- Там же: `LOAD_AROUND_MESSAGE` вынесен в отдельную ветку центрирования на якоре.
- `OwpengramOfflineCache.trimReadTail()` / `trimReadTailsAsync()`: из снапшота удаляются прочитанные сверх `READ_TAIL_MESSAGES = 100`. Раньше кеш рос до лимита на чат независимо от read-маркера, отсюда «600 непрочитанных, а загружено 10000».
- `OwpengramOfflineCache`: персистентная очередь прочтений (`rememberPendingRead`, `getPendingReads`, `clearPendingRead`) в SharedPreferences.
- `MessagesController.markDialogAsRead`: без сети прочтение ставится в очередь; новый `flushPendingOfflineReads()` отправляет её на сервер.
- `ConnectionsManager.onConnectionStateChanged`: при подключении вызываются `flushPendingOfflineReads()` и `trimReadTailsAsync()`.
- `MessagesStorage.processPendingRead`: добавлен параметр `countDiff` — `SELECT changes()` недосчитывал сообщения, уже помеченные прочитанными в памяти или пришедшие из оффлайн-JSON, из-за чего счётчик непрочитанных не уменьшался.
- `ChatActivity`: отметка прочтения больше не требует активного соединения, иначе оффлайн-сессия ничего не помечала прочитанным.

## 2026-11-28 — оффлайн-режим: фикс падения подписки на фото (`addObserver allowed only from MAIN thread`)
- Найдено по logcat на устройстве: `ensurePhotoListener` вызывал `NotificationCenter.addObserver()` из фонового потока прелоадера, что бросало `RuntimeException: addObserver allowed only from MAIN thread` — загрузка чата с фото обрывалась на первом фото, а слушатель так и не регистрировался.
- `OwpengramOfflinePreloader.java`: регистрация `addObserver` перенесена на UI-поток через `AndroidUtilities.runOnUIThread(...)`, а запись пути после `fileLoaded` отдаётся в фон через `updatePhotoPathAsync()`.
- `OwpengramOfflineCache.java`: добавлен `updatePhotoPathAsync()`, а также убран последний `synchronized (OwpengramOfflineCache.this)` в `collectStatsAsync` (`excludedSnapshot.size()`).

## 2026-11-28 — оффлайн-режим: только непрочитанное + 100 прочитанных, маскировка имён
- `OwpengramOfflinePreloader.java`: исправлена моя же ошибка — старт с `read_inbox_max_id` грузил **прочитанное**, потому что `messages.getHistory` возвращает сообщения старше `offset_id`. Теперь обход всегда с `offset_id=0` (сверху вниз по истории), а объём = все непрочитанные + `READ_TAIL_MESSAGES = 100` прочитанных.
- Там же: фоновая синхронизация тоже использует `unread_count + 100` вместо прежних `max(..., 200)`.
- Там же: убран ставший ненужным `startOffsetId` из `PreloadTask`.
- `NovaGramOfflineSettingsActivity.java`: имена чатов маскируются при включённом режиме защиты от утечек. Экран вызывал `MessagesController.getPeerName()` напрямую и обходил маскировку `UserObject`, то есть показывал настоящие имена при «Channel #1» в остальном приложении. Теперь используется `OwpengramConfig.getMaskedName()`.
- `OwpengramOfflineCache.java`: `snapshotExcludedChats()` больше не `synchronized` (набор и так `ConcurrentHashMap.newKeySet`), из-за лока статистика ждала запись снапшота по 200 мс.

## 2026-11-28 — оффлайн-режим: загрузка больше не встаёт из-за экрана статистики
- Найдено по logcat на устройстве: `Long monitor contention ... 370ms` в `getCachedMessages`/`getCachedMessageCount`. Экран оффлайн-режима каждые 2 секунды парсил все JSON-снапшоты под глобальным локом `OwpengramOfflineCache`, из-за чего `saveMessages` и `isChatOptedIn` ждали, и загрузка выглядела как «не грузится».
- `OwpengramOfflineCache.java`: `excludedChats` переведён на `ConcurrentHashMap.newKeySet()`, `isChatOptedIn()` больше не `synchronized`; `getCachedMessageCount()` тоже без лока.
- Там же: статистика считает сообщения новым `countMessagesInFile()` и берёт исключения из `snapshotExcludedChats()`, не входя в монитор кеша.
- `NovaGramOfflineSettingsActivity.java`: интервал обновления поднят с 2 до 5 секунд — каждый тик читает все снапшоты.

## 2026-11-28 — оффлайн-режим: старт с непрочитанных и реальное сохранение фото
- `OwpengramOfflinePreloader.java`: загрузка начинается с первого непрочитанного (`read_inbox_max_id`) и идёт назад по истории, а не всегда с самых новых сообщений. Раньше `target` считался как `max(unread, 200)`, поэтому для чата без непрочитанных качались просто новые 250 сообщений.
- Там же: в `PreloadTask` добавлен `startOffsetId` — точка старта обхода истории.
- Там же: фото теперь сохраняются по факту докачки. `FileLoader.loadFile` асинхронный, а `photoPath` записывался сразу, поэтому в снапшот попадал пустой путь: на устройстве из 10 000 сообщений фото было только у 15. Добавлена подписка на `NotificationCenter.fileLoaded` и очередь `pendingPhotos`.
- `OwpengramOfflineCache.java`: новый `updatePhotoPath()` — патчит путь фото в уже записанный снапшот.
- Подписка на `fileLoaded` сделана по аккаунту (`NotificationCenter.getInstance(account)`), а не на global-шине: `ImageLoader` шлёт событие именно туда, на global оно не приходило вообще.
- Добавлен лимит `MAX_PHOTOS_PER_CHAT = 400` (~40 МБ при среднем фото 100 КБ): без него на 10 000 сообщений в очередь вставало несколько тысяч загрузок с `PRIORITY_LOW`.
- Замерено на устройстве: 10 000 текстовых сообщений = 2,1 МБ (212 байт на сообщение). Мало выглядело именно из-за отсутствия фото, а не из-за формата.

## 2026-11-27 — оффлайн-режим: экран «Чаты, кеш и лимиты»
- `TMessagesProj/.../ui/NovaGramOfflineSettingsActivity.java` (новый): экран в настройках показывает лимиты (сообщений на чат, кеш на чат, общий лимит кеша), переключатели «только по Wi-Fi» и «загружать фото», кнопку массовой загрузки, суммарный занятый объём и список чатов с размером на диске и числом сообщений. Прогресс активных загрузок обновляется каждые 2 с; по тапу на чат доступны «остановить/скачать заново», «включить/отключить оффлайн-доступ» и «удалить кеш чата».
- `TMessagesProj/.../ui/NovaGramSettingsActivity.java`: новый раздел «Оффлайн-режим» с переходом на экран лимитов и статистики.
- `TMessagesProj/.../ui/PrivacySettingsActivity.java`: в блоке оффлайн-кеша добавлен пункт «Лимиты и загруженные чаты» (переход на тот же экран), чтобы настройка была там, где её ищут.

## 2026-11-27 — оффлайн-режим: настраиваемые лимиты вместо жёстких констант
- `TMessagesProj/.../owpengram/OwpengramOfflineCache.java`: `MAX_MESSAGES_PER_CHAT = 500` и `MAX_CACHE_BYTES = 2 GB` заменены на три настраиваемых лимита в SharedPreferences — сообщений на чат (50…20000, дефолт 500), кеш на чат (4…512 MB, дефолт 24 MB) и общий лимит кеша (64…16384 MB, дефолт 2048 MB). Значения читаются при старте и нормализуются через `clampInt`.
- Там же: понижение лимита сообщений сразу обрезает уже закешированные снимки (`trimAllChatsToMessageLimit`), а не только новые; переполнение кеша на чат сжимается удалением самых старых сообщений (`enforceChatCacheLimits`); общий лимит применяется в `checkCacheSizeLimit`, который теперь берёт `getTotalCacheLimitBytes()`.
- Там же: обрезка и проверка размера перенесены с UI-потока в `cacheExecutor` — раньше обход дерева кеша на главном потоке подвешивал настройки. Для сканирования статистики заведён отдельный `statsExecutor`, чтобы опрос открытого экрана не вставал в очередь перед записью живого кеша.
- `TMessagesProj/.../owpengram/OwpengramOfflinePreloader.java`: `startPreload` и фоновая синхронизация ограничивают целевой объём через `getLimitMessagesPerChat()`, иначе качалась история, которую кеш тут же отбрасывал. Добавлены `getActiveTasksSnapshot()`/`getActiveTaskCount()` для живого прогресса, `loadedCount` стал `volatile`.
- `TMessagesProj/.../owpengram/OwpengramOfflineCache.java`: новый API для UI — `ChatCacheInfo`, `CacheStats`, `collectStatsAsync()` (сбор статистики вне главного потока) и `clearChatCacheAsync()`.

## 2026-11-30 — краш при закреплении прокси
- `TMessagesProj/.../ui/ProxyListActivity.java`: компаратор в `updateRows` вызывал `SharedConfig.proxyList.indexOf()` прямо во время `Collections.sort()` по `proxyList`. Списки не совпадают (после дедупликации и вставки `currentProxy`), `indexOf` возвращал `-1`, сравнение становилось нетранзитивным — TimSort падал с `IllegalArgumentException: Comparison method violates its general contract!` при закреплении/откреплении. Индексы теперь считаются заранее в `IdentityHashMap` (`indexOfProxy`), а равные ключи разрешаются по этому индексу, чтобы порядок не зависел от входа.
- Там же: `getItemId` возвращал `proxyInfo.hashCode()` (не переопределён → идентичность объекта) при включённом `setHasStableIds(true)`. Закрепление меняет порядок строк, и RecyclerView мог получить два одинаковых id у разных холдеров. Добавлен `stableIdFor()` — id из `address:port:username` в положительном диапазоне, не пересекающемся с отрицательными id статических строк.
- `TMessagesProj/.../messenger/SharedConfig.java`: ключ закрепления писался как `info.address + ":" + info.port` без null-проверки, а читался тем же выражением без нормализации — при `address == null` в настройки попадало `"null:443"`, закрепление терялось и список переупорядочивался иначе после перезапуска. Введён общий `pinnedKey()` для записи и чтения, добавлены null-guard'ы.
