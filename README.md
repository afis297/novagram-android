# NovaGram Android

Форк Telegram для Android (база `v13.4.6`) с расширенной приватностью, локальным сохранением сообщений, тёплыми темами `NovaGold` / `NovaAmber` и синхронизацией настроек по локальной сети.

## Основные отличия от Telegram for Android

- Темы `NovaGold` и `NovaAmber`, 9 SVG-иконок лаунчера (`scale=0.90`).
- Раздел настроек NovaGram с отдельной вкладкой для функций вне правил Telegram.
- Сохранение удалённых и изменённых сообщений, правила для отдельных чатов, профилей и топиков, быстрые исключения в меню списка чатов.
- Режим призрака, включая настройку для отдельного аккаунта.
- Фильтр Zalgo и улучшенные заглушки для незагруженных медиа в оффлайне.
- Локальные лимиты сохранённых GIF и избранных стикеров (до 10 000).
- LAN-синхронизация настроек (чувствительные параметры прокси исключаются).
- Встроенный провенанс сборки («Доверие и версия»: версия, коммит, время UTC, SHA-256 APK и сертификата подписи).

## Сборка

```bash
./gradlew :TMessagesProj_AppStandalone:assembleAfatStandalone
```

Готовый APK: `TMessagesProj_AppStandalone/build/outputs/apk/afat/standalone/app.apk`.

## Установка по Wi-Fi ADB

```bash
adb connect 192.0.2.1
adb -s 192.0.2.1:5555 install -r TMessagesProj_AppStandalone/build/outputs/apk/afat/standalone/app.apk
```

> Приватный ключ подписи (`TMessagesProj/config/release.keystore` и `.keystore_password.txt`) добавлен в `.gitignore` — не коммитьте их.

## Благодарности и лицензия

Распространяется под GPLv2+, как и [Telegram for Android](https://github.com/DrKLO/Telegram).

Форк [OwpenGram Android](https://github.com/owpengram/owpengram-android-client). В разработке также использовался код и наработки из [Nagram](https://github.com/NextAlone/Nagram), [Forkgram](https://github.com/Forkgram/TelegramAndroid) и других open-source форков Telegram.
