<p align="center">
  <img src="TMessagesProj/src/main/res/drawable-nodpi/server_novagram.png" width="96" alt="NovaGram Android">
</p>

<h1 align="center">NovaGram Android</h1>

<p align="center">
  Неофициальный клиент Telegram для Android на базе <a href="https://github.com/DrKLO/Telegram">Telegram for Android v13.4.6</a> с темами <code>NovaGold</code> / <code>NovaAmber</code>, сейфом чатов, оффлайн-кэшем и встроенным обновлением.
</p>

<p align="center">
  <a href="https://github.com/afis297/novagram-android/releases/latest"><img src="https://img.shields.io/github/v/release/afis297/novagram-android?label=release&labelColor=231d12&color=d4a843" alt="Latest release"></a>
  <a href="https://github.com/DrKLO/Telegram"><img src="https://img.shields.io/badge/base-v13.4.6-d4a843?labelColor=231d12" alt="Base v13.4.6"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--2.0%2B-d4a843?labelColor=231d12" alt="License: GPL-2.0+"></a>
  <a href="https://github.com/afis297/novagram-desktop"><img src="https://img.shields.io/badge/companion-Desktop-d4a843?labelColor=231d12" alt="NovaGram Desktop"></a>
</p>

<p align="center">
  <a href="README.md">English</a> | <strong>Русский</strong>
</p>

## Функции

- Клиентское **E2EE-шифрование** поверх обычных чатов (Curve25519 + эфемерные ключи + AES-GCM, ключи защищены в Android Keystore; отдельно от MTProto Secret Chats)
- Темы `NovaGold` и `NovaAmber` (в т.ч. тёмные/AMOLED-варианты) и 9 SVG-иконок лаунчера
- Настройки NovaGram с разделом «Вне правил Telegram»
- Сохранение удалённых и изменённых сообщений с правилами для отдельных чатов, профилей и топиков + быстрые исключения в меню списка чатов
- Режим призрака (в т.ч. отдельно на каждый аккаунт)
- Сейф чатов с блокировкой PIN/биометрией, скрытием из списка и уведомлений и исключением из оффлайн-кэша
- Оффлайн-кэш чатов и предзагрузка (в т.ч. по топикам) с читаемыми заглушками незагруженных медиа
- Локальные лимиты сохранённых GIF и избранных стикеров до 10 000 с предупреждением о превышении лимитов Telegram
- Локальный Telegram Premium, фильтр Zalgo, анонимизатор/фильтр голоса WSOLA (9 режимов), встроенный `TinyASR` + опциональный Groq/Whisper STT и переводчик (Google / DeepL / LLM)
- Встроенный `tg-ws-proxy`, Cloudflare-прокси и менеджер MTProto-прокси
- LAN-синхронизация тегов, истории и настроек с [NovaGram Desktop](https://github.com/afis297/novagram-desktop) по QR / Wi-Fi (без секретов прокси)
- Встроенный апдейтер из GitHub Releases и экран «Доверие и версия»

И многое другое — полный список в [FEATURES.md](FEATURES.md).

## Загрузки

| Источник | Что внутри |
| --- | --- |
| [GitHub Releases (latest)](https://github.com/afis297/novagram-android/releases/latest) | Подписанный стабильный APK и `SHA256SUMS` |
| [GitHub Releases (prerelease)](https://github.com/afis297/novagram-android/releases) | Подписанные тестовые сборки с тегом `v*t` |
| [GitHub Actions](https://github.com/afis297/novagram-android/actions) | Debug APK (`workflow_dispatch`, другая подпись) |

### Установка и обновления

```bash
sha256sum -c SHA256SUMS
apksigner verify --print-certs NovaGram-Android-v*.apk
```

- В настройках NovaGram можно переключить канал (`стабильный` / `тестовый`), проверить обновление и установить его: APK и `SHA256SUMS` загружаются по HTTPS, сверяются и передаются системному установщику Android.
- Debug APK из Actions Artifacts имеют отдельную подпись и не ставятся поверх подписанного релиза.
- Проверить версию, коммит, время сборки (UTC), SHA-256 APK и отпечаток сертификата подписи можно в **Настройки NovaGram → Доверие и версия**.

## Версионирование

Формат: `<upstream>.<N>[t]`, тег `v<version>` (например, `v13.4.6.3t` — тестовый подписанный `prerelease`, `v13.4.6.3` — стабильный релиз). Стабильные релизы выходят раз в 2–4 недели после 3–5 дней обкатки тестовой сборки; критические фиксы — сразу.

## Сборка из исходников

```bash
git clone --recursive https://github.com/afis297/novagram-android.git
cd novagram-android
./gradlew :TMessagesProj_AppStandalone:assembleAfatStandalone
```

Готовый APK: `TMessagesProj_AppStandalone/build/outputs/apk/afat/standalone/app.apk`.  
Ключи подписи и `TELEGRAM_APP_ID` / `TELEGRAM_APP_HASH` задаются через `local.properties` (в `.gitignore`), флаги `-P` или переменные окружения (в CI — через GitHub Actions Secrets).

## Лицензия и благодарности

Распространяется под **GPL-2.0+** ([LICENSE](LICENSE)), как и [Telegram for Android](https://github.com/DrKLO/Telegram).  
Проект не аффилирован с Telegram; ответственность за соблюдение правил сервиса лежит на пользователе.

Основан на [Telegram for Android](https://github.com/DrKLO/Telegram) и [OwpenGram Android](https://github.com/owpengram/owpengram-android-client). В разработке также использовались наработки [Nagram](https://github.com/NextAlone/Nagram), [Forkgram](https://github.com/Forkgram/TelegramAndroid) и других open-source форков Telegram.
