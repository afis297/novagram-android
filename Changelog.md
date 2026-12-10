# Changelog

Кратко: что и зачем изменили. Новое сверху. Одна строка на изменение, без воды.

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
