package org.telegram.ui;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/** Settings search as a full screen, not as a popup dialog. */
public class NovaGramSearchActivity extends UniversalFragment {

    private static final Object[][] ENTRIES = {
            {"ID сообщения", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_SHOW_MESSAGE_ID},
            {"Секунды во времени сообщений", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_SHOW_SECONDS},
            {"Время сервисных сообщений", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_SERVICE_TIME},
            {"Метка изменённого", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_EDITED_MARK},
            {"Метка удалённого", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DELETED_MARK},
            {"Двойной тап по сообщению", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DOUBLE_TAP},
            {"Запятая после упоминания", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_COMMA_MENTION},
            {"Голоса в опросах до выбора", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_POLL_VOTES},
            {"Число пересылок сообщений", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_FORWARDS_COUNT},
            {"Не округлять числа", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_NUMBER_ROUNDING},
            {"Подтверждение звонков", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_CONFIRM_CALLS},
            {"Подтверждение отправки медиа", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_CONFIRM_MEDIA},
            {"Кнопка «Суммировать»", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_SUMMARIZE_BUTTON},
            {"Переводчик (провайдер / язык / ИИ)", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_TRANSLATE_PROVIDER},
            {"Язык перевода", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_TRANSLATE_LANG},
            {"Расшифровка голосовых (STT / Whisper)", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_VOICE_TRANSCRIBE_MODE},
            {"STT: URL API", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_STT_API_URL},
            {"STT: ключ API", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_STT_API_KEY},
            {"STT: модель", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_STT_MODEL},
            {"Перевод: URL API", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_TRANSLATE_URL},
            {"Перевод: ключ API", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_TRANSLATE_KEY},
            {"Перевод: модель", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_TRANSLATE_MODEL},
            {"ИИ-промпт перевода", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_TRANSLATE_PROMPT},
            {"Фильтр голоса (голосовые)", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_VOICE_FILTER},
            {"Пресет настроек чата", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_CHAT_PRESET},
            {"Фильтры сообщений", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_MESSAGE_FILTERS},
            {"Убрать хвост пузыря", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_REMOVE_TAIL},
            {"Простые цитаты", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_SIMPLE_QUOTES},
            {"Скрыть кнопку «Отправить как»", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_HIDE_SEND_AS},
            {"Скрыть кнопку «Поделиться» у сообщений", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_HIDE_SHARE_BUTTON},
            {"Скрыть реакции на сообщениях", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_HIDE_REACTIONS},
            {"Скрыть время на стикерах", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_HIDE_STICKER_TIME},
            {"Скрыть теги в «Избранном»", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_HIDE_SAVED_TAGS},
            {"Отключить «Недавние файлы»", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_RECENT_FILES},
            {"Пропускать свои голосовые при автовоспроизведении", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_SKIP_OWN_VOICE_AUTOPLAY},
            {"Отключить полноэкранный режим мини-приложений", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_WEBAPP_FULLSCREEN},
            {"Делиться без звука по умолчанию", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_SHARE_WITHOUT_SOUND},
            {"Показывать размер голосовых", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_SHOW_VOICE_FILE_SIZE},
            {"Открывать ссылки в системном браузере", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_OPEN_LINKS_EXTERNAL},
            {"Убирать параметры из ссылок ботов", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_STRIP_BOT_LINK_PARAMS},
            {"Пропускать окно «Поделиться» от ботов", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_SKIP_BOT_SHARE_POPUP},
            {"Быстрый повтор сообщений", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_QUICK_REPEAT},
            {"Отключить быструю реакцию", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_QUICK_REACTION},
            {"Мульти-пересылка (выбор нескольких чатов)", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_MULTI_FORWARD},
            {"Скрывать клавиатуру при прокрутке", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_HIDE_KEYBOARD_ON_SCROLL},
            {"Отключить вибрацию", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_VIBRATION},
            {"Отключить датчик приближения", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_PROXIMITY_SENSOR},
            {"Пауза GIF по нажатию", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_GIF_PLAYBACK_CONTROL},
            {"Открывать ссылки без подтверждения", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_OPEN_LINKS_WITHOUT_CONFIRM},
            {"Раскрывать спойлеры сразу", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_REVEAL_SPOILERS_IMMEDIATELY},
            {"Отключить свайп к следующему каналу", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_SWIPE_TO_NEXT_CHANNEL},
            {"Показывать дату пересылки", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_SHOW_FORWARD_DATE},
            {"Отправлять ссылки без предпросмотра", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_SEND_LINKS_WITHOUT_PREVIEW},
            {"Не переключать микрофон на видеокружок", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_MIC_CAMERA_SWITCH},
            {"Обезличивать имена файлов", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_ANONYMIZE_FILENAMES},
            {"Отключить анимацию реакций", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_REACTIONS_ANIMATION},
            {"Автоповорот в просмотрщике медиа", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_PHOTO_VIEWER_AUTO_ROTATE},
            {"Скрыть плавающую дату при прокрутке", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_FLOATING_DATE_ON_SCROLL},
            {"Отключить свайп назад в чате", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_SWIPE_BACK_IN_CHAT},
            {"Скрыть камеру в меню вложений", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_HIDE_CAMERA_IN_ATTACH},
            {"Скрыть стикер-приветствие", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_GREETING_STICKER},
            {"Скрыть кнопку подарка в чате", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_HIDE_SEND_GIFT_BUTTON},
            {"Не переключать на следующее голосовое", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_NEXT_VOICE_AUTOPLAY},
            {"Скрыть похожие каналы", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_HIDE_SIMILAR_CHANNELS},
            {"Пункт «К первому сообщению» в меню", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_GO_TO_FIRST_MESSAGE},
            {"Удалять EXIF/GPS из отправляемых фото", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_STRIP_EXIF_ON_SEND},
            {"Скрыть подсказку о прочтении", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_HIDE_SEEN_TOOLTIP},
            {"Скрыть отмену действий", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_UNDO},
            {"Скрыть кнопку ИИ-редактора", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_AI_EDITOR},
            {"Всегда отправлять видео в HD", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_ALWAYS_VIDEOS_HD},
            {"Маленькие GIF", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_SMALL_GIF},
            {"Отключить обои каналов", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_WALLPAPERS},
            {"Отключить автовход в веб-версию", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_AUTO_WEB_LOGIN},
            {"Отключить пузырьки уведомлений", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_NOTIFICATION_BUBBLES},

            {"Pangu: пробелы между CJK и латиницей при отправке", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_PANGU_SEND},
            {"Pangu: пробелы между CJK и латиницей во входящих", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_PANGU_RECEIVE},
            {"Отправлять сообщения без форматирования", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_SEND_WITHOUT_FORMATTING},
            {"Отключить облачные черновики", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_DISABLE_CLOUD_DRAFTS},
            {"Скрывать посты заблокированных", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_HIDE_BLOCKED_MESSAGES},
            {"Открыть как JSON", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_OPEN_AS_JSON},
            {"Показывать свой аватар в группах", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_SHOW_OWN_AVATAR_GROUPS},
            {"Автоархив не-контактов", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_AUTO_ARCHIVE_NON_CONTACTS},
            {"Скрыть счётчик онлайн в группах", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_HIDE_ONLINE_COUNTER},
            {"Блокировать мини-приложения ботов", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_BLOCK_BOT_WEBAPPS},
            {"Блокировать HTML-виджеты ботов", NovaGramSettingsActivity.SECTION_CHAT, NovaGramSettingsActivity.BUTTON_BLOCK_BOT_WIDGETS},
            {"Значок призрака у удалённых аккаунтов", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_DELETED_GHOST_ICON},
            {"Неограниченные локальные папки", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_UNLIMITED_LOCAL_FOLDERS},
            {"Liquid Glass / размытие", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_DISABLE_LIQUID_GLASS},
            {"Отключить новые анимации", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_DISABLE_ANIMATIONS},
            {"Нижняя панель вкладок", NovaGramSettingsActivity.SECTION_TABS, NovaGramSettingsActivity.BUTTON_HIDE_BOTTOM_TAB_BAR},
            {"Вкладки и папки", NovaGramSettingsActivity.SECTION_TABS, NovaGramSettingsActivity.BUTTON_CREATE_LOCAL_FOLDER},
            {"Создать локальную папку", NovaGramSettingsActivity.SECTION_TABS, NovaGramSettingsActivity.BUTTON_CREATE_LOCAL_FOLDER},
            {"Управление папками", NovaGramSettingsActivity.SECTION_TABS, NovaGramSettingsActivity.BUTTON_MANAGE_FOLDERS},
            {"Скрыть нижнюю панель вкладок", NovaGramSettingsActivity.SECTION_TABS, NovaGramSettingsActivity.BUTTON_HIDE_BOTTOM_TAB_BAR},
            {"Скрыть вкладку «Все чаты»", NovaGramSettingsActivity.SECTION_TABS, NovaGramSettingsActivity.BUTTON_HIDE_ALL_CHATS_TAB},
            {"Запоминать последний онлайн локально", NovaGramSettingsActivity.SECTION_ACCOUNT, NovaGramSettingsActivity.BUTTON_TRACK_LAST_SEEN_LOCALLY},
            {"Плоский дизайн (PrimeGram)", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_FLAT_DESIGN},
            {"Углы и скругление аватара", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_AVATAR_CORNERS},
            {"Размытие аватара в профиле", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_DISABLE_PROFILE_AVATAR_BLUR},
            {"Анимация перехода в профиль", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_DISABLE_GOOEY_AVATAR},
            {"Отключить видео-аватары", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_DISABLE_VIDEO_AVATARS},
            {"Скрыть звёздочку Premium", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_HIDE_PREMIUM_STAR},
            {"Скрыть рекламу Premium", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_HIDE_PREMIUM},
            {"Показывать ID и DC в профиле", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_SHOW_ID_AND_DC_IN_PROFILE},
            {"Скрыть вкладку «Все чаты»", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_HIDE_ALL_CHATS_TAB},
            {"Стиль вкладок папок", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_TAB_STYLE},
            {"Скрыть строку поиска чатов", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_HIDE_DIALOGS_SEARCH_FIELD},
            {"Скрыть контакты под чатами", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_HIDE_CONTACTS_IN_DIALOGS},
            {"Скрыть плавающую кнопку", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_DISABLE_FLOATING},
            {"Квадратная кнопка «Написать»", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_SQUARE_FAB},
            {"Разделители в списке чатов", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_HIDE_DIVIDERS},
            {"Системный шрифт во всём приложении", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_USE_SYSTEM_FONT_GLOBAL},
            {"Предпросмотр медиа в списке чатов", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_MEDIA_PREVIEW},
            {"Отключить миниатюры в списке чатов", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_DISABLE_DIALOG_THUMBNAILS},
            {"Цветные точки недавнего онлайна", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_RECENT_ONLINE_DOTS},
            {"Скрыть истории в архиве", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_HIDE_STORIES_IN_ARCHIVE},
            {"Открывать архив потягиванием", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_ARCHIVE_ON_PULL},
            {"Запретить свайп из архива", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_DISABLE_UNARCHIVE_SWIPE},
            {"Заблокировать архив биометрией", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_LOCK_ARCHIVE},
            {"Отключить глобальный поиск", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_DISABLE_GLOBAL_SEARCH},
            {"Заголовок списка чатов", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_CUSTOM_TITLE},
            {"Имя пользователя в заголовке", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_CUSTOM_TITLE_USER_NAME},
            {"Системный шрифт в заголовке", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_USE_SYSTEM_FONT},
            {"Заголовок по центру", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_CENTER_ACTION_BAR_TITLE},
            {"Скрыть статус в заголовке", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_HIDE_ACTION_BAR_STATUS},
            {"Тень заголовка", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_DISABLE_HEADER_SHADOW},
            {"Оформление заголовка", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_HEADER_DECORATION},
            {"Новогодний колпак", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_NEW_YEAR_HAT},
            {"Значок загрузки в заголовке", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_ALWAYS_SHOW_DOWNLOAD},
            {"Отключить анимацию запуска", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_DISABLE_LAUNCH_ANIMATION},
            {"Размер стикеров", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_STICKER_SIZE},
            {"Размер GIF", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_GIF_SIZE},
            {"Недавние стикеры без лимита 20", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_UNLIMITED_STICKERS},
            {"Избранные стикеры без лимита 200", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_UNLIMITED_FAV_STICKERS},
            {"Сохранённые GIF без лимита 200", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_UNLIMITED_SAVED_GIFS},
            {"Избранные стикеры в чат", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_FAV_STICKERS_SEND_ALL},
            {"Сохранённые GIF в чат", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_SAVED_GIFS_SEND_ALL},
            {"Отправить стикерпак", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_STICKER_PACK_SEND},
            {"Отключить анимацию премиум-стикеров", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_DISABLE_PREMIUM_STICKERS_ANIMATION},
            {"Скругление стикеров", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_STICKER_SHAPE},
            {"Скругление GIF и картинок", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_MEDIA_ROUNDING},
            {"Радиус стикеров", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_STICKER_RADIUS},
            {"Радиус GIF и картинок", NovaGramSettingsActivity.SECTION_GENERAL, NovaGramSettingsActivity.BUTTON_MEDIA_RADIUS},

            {"Скриншот-режим", NovaGramSettingsActivity.SECTION_ACCOUNT, NovaGramSettingsActivity.BUTTON_SCREENSHOT_MODE},
            {"Блокировка рекламы", NovaGramSettingsActivity.SECTION_TOS, NovaGramSettingsActivity.BUTTON_ADBLOCK},
            {"Копирование защищённых сообщений", NovaGramSettingsActivity.SECTION_TOS, NovaGramSettingsActivity.BUTTON_ALLOW_COPY_PROTECTED},
            {"Не передавать номер в контакты", NovaGramSettingsActivity.SECTION_ACCOUNT, NovaGramSettingsActivity.BUTTON_DO_NOT_SHARE_PHONE},
            {"Скрывать номер телефона", NovaGramSettingsActivity.SECTION_ACCOUNT, NovaGramSettingsActivity.BUTTON_HIDE_PHONE_NUMBER},
            {"Локальный Telegram Premium", NovaGramSettingsActivity.SECTION_TOS, NovaGramSettingsActivity.BUTTON_LOCAL_PREMIUM},
            {"Отключить истории", NovaGramSettingsActivity.SECTION_ACCOUNT, NovaGramSettingsActivity.BUTTON_DISABLE_STORIES},
            {"Скрывать счётчики папок", NovaGramSettingsActivity.SECTION_ACCOUNT, NovaGramSettingsActivity.BUTTON_HIDE_COUNTERS},
            {"Не считать приглушённые чаты в папках", NovaGramSettingsActivity.SECTION_ACCOUNT, NovaGramSettingsActivity.BUTTON_IGNORE_MUTED_IN_FOLDER_COUNTERS},
            {"Сохранять удалённые сообщения", NovaGramSettingsActivity.SECTION_TOS, NovaGramSettingsActivity.BUTTON_SAVE_DELETED},
            {"Сохранять историю редактирования", NovaGramSettingsActivity.SECTION_TOS, NovaGramSettingsActivity.BUTTON_SAVE_EDITED},
            {"Настройки по чатам (исключения)", NovaGramSettingsActivity.SECTION_TOS, NovaGramSettingsActivity.BUTTON_PER_CHAT},
            {"Режим призрака — не читать сообщения", NovaGramSettingsActivity.SECTION_TOS, NovaGramSettingsActivity.BUTTON_GHOST_READ},
            {"Режим призрака — скрывать набор текста", NovaGramSettingsActivity.SECTION_TOS, NovaGramSettingsActivity.BUTTON_GHOST_TYPING},
            {"Режим призрака — скрывать «в сети»", NovaGramSettingsActivity.SECTION_TOS, NovaGramSettingsActivity.BUTTON_GHOST_ONLINE},
            {"Режим призрака — не смотреть истории", NovaGramSettingsActivity.SECTION_TOS, NovaGramSettingsActivity.BUTTON_GHOST_STORIES},
            {"Режим призрака — читать при ответе", NovaGramSettingsActivity.SECTION_TOS, NovaGramSettingsActivity.BUTTON_GHOST_READ_ON_REPLY},
            {"Код-пароль приложения", NovaGramSettingsActivity.SECTION_ACCOUNT, NovaGramSettingsActivity.BUTTON_PASSCODE},
            {"Режим призрака — в личных чатах", NovaGramSettingsActivity.SECTION_TOS, NovaGramSettingsActivity.BUTTON_GHOST_USERS},
            {"Режим призрака — в группах", NovaGramSettingsActivity.SECTION_TOS, NovaGramSettingsActivity.BUTTON_GHOST_GROUPS},
            {"Режим призрака — в каналах", NovaGramSettingsActivity.SECTION_TOS, NovaGramSettingsActivity.BUTTON_GHOST_CHANNELS},

            {"Локальный WebSocket-прокси", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_TG_WS_PROXY},
            {"Добавить MTProto-прокси", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_TG_WS_ADD_PROXY},
            {"Порт tg-ws-proxy", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_TG_WS_PORT},
            {"DC IP-маппинг / домен", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_TG_WS_DC_MAP},
            {"Cloudflare Proxy / CF-прокси", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_CF_PROXY_ENABLED},
            {"Свой домен CF-прокси", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_CF_PROXY_CUSTOM_DOMAIN},
            {"Домен CF-прокси", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_CF_PROXY_DOMAIN},
            {"Тест CF-прокси", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_CF_PROXY_TEST},
            {"Cloudflare Worker", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_CF_WORKER_ENABLED},
            {"Домены Worker", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_CF_WORKER_DOMAINS},
            {"Тест Cloudflare Worker", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_CF_WORKER_TEST},
            {"Останавливать tg-ws-proxy в фоне", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_TG_WS_STOP_BG},
            {"Лог tg-ws-proxy", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_TG_WS_LOG},
            {"Экстренный прокси", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_EMERGENCY_PROXY},
            {"Отключать прокси при VPN", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_DISABLE_PROXY_WHEN_VPN},
            {"Пользовательский DoH", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_CUSTOM_DOH},
            {"Системный DNS", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_USE_SYSTEM_DNS},
            {"Стратегия IP", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_IP_STRATEGY},
            {"Качество видео по умолчанию", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_DEFAULT_VIDEO_QUALITY},
            {"Офлайн-кэш чатов", NovaGramSettingsActivity.SECTION_NETWORK, NovaGramSettingsActivity.BUTTON_OFFLINE_MODE},

            {"Синхронизировать сейчас с ПК (QR / Wi-Fi)", NovaGramSettingsActivity.SECTION_SYNC, NovaGramSettingsActivity.BUTTON_SYNC_ALL},
            {"Синхронизация: теги в «Избранном»", NovaGramSettingsActivity.SECTION_SYNC, NovaGramSettingsActivity.BUTTON_SYNC_TAGS},
            {"Синхронизация: удалённые, правки и призрак", NovaGramSettingsActivity.SECTION_SYNC, NovaGramSettingsActivity.BUTTON_SYNC_KEEP},
            {"Синхронизация: настройки NovaGram", NovaGramSettingsActivity.SECTION_SYNC, NovaGramSettingsActivity.BUTTON_SYNC_SETTINGS},
            {"Синхронизация: тема, радиусы и статус", NovaGramSettingsActivity.SECTION_SYNC, NovaGramSettingsActivity.BUTTON_SYNC_APPEARANCE},
            {"Частота автосинхронизации", NovaGramSettingsActivity.SECTION_SYNC, NovaGramSettingsActivity.BUTTON_SYNC_INTERVAL},

            {"Экспортировать настройки", 0, NovaGramSettingsActivity.BUTTON_EXPORT_SETTINGS},
            {"Импортировать настройки из буфера", 0, NovaGramSettingsActivity.BUTTON_IMPORT_SETTINGS},
            {"Сбросить настройки NovaGram", 0, NovaGramSettingsActivity.BUTTON_RESET_SETTINGS},
            {"Вне правил Telegram", NovaGramSettingsActivity.SECTION_TOS, -1},
    };

    private EditText searchField;
    private String query = "";

    @Override
    protected CharSequence getTitle() {
        return "Поиск по настройкам";
    }

    @Override
    public View createView(Context context) {
        final View view = super.createView(context);

        searchField = new EditText(context);
        searchField.setHint("Найти настройку");
        searchField.setSingleLine(true);
        searchField.setTextSize(17);
        searchField.setBackground(null);
        searchField.setPadding(AndroidUtilities.dp(21), 0, AndroidUtilities.dp(21), 0);
        searchField.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        searchField.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText));
        searchField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                query = s.toString();
                if (listView != null && listView.adapter != null) {
                    listView.adapter.update(true);
                }
            }
        });
        contentView.addView(searchField, LayoutHelper.createFrame(
                LayoutHelper.MATCH_PARENT, 52, Gravity.TOP));
        listView.setPadding(0, AndroidUtilities.dp(52), 0, 0);
        listView.setClipToPadding(false);

        searchField.post(() -> {
            searchField.requestFocus();
            AndroidUtilities.showKeyboard(searchField);
        });
        return view;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader("Настройки"));
        final String q = query.trim().toLowerCase();
        int shown = 0;
        for (int i = 0; i < ENTRIES.length; i++) {
            final String title = String.valueOf(ENTRIES[i][0]);
            if (!q.isEmpty() && !title.toLowerCase().contains(q)) {
                continue;
            }
            final UItem result = UItem.asButton(i, title);
            result.subtext = sectionName((Integer) ENTRIES[i][1]);
            items.add(result);
            shown++;
        }
        if (shown == 0) {
            items.add(UItem.asShadow("Ничего не найдено"));
        }
    }

    private String sectionName(int section) {
        switch (section) {
            case NovaGramSettingsActivity.SECTION_GENERAL: return "Основные";
            case NovaGramSettingsActivity.SECTION_ACCOUNT: return "Аккаунт";
            case NovaGramSettingsActivity.SECTION_CHAT: return "Чат";
            case NovaGramSettingsActivity.SECTION_NETWORK: return "Сеть";
            case NovaGramSettingsActivity.SECTION_SYNC: return "Синхронизация";
            case NovaGramSettingsActivity.SECTION_TABS: return "Вкладки";
            case NovaGramSettingsActivity.SECTION_TOS: return "Вне правил Telegram";
            case NovaGramSettingsActivity.SECTION_EXPERIMENTAL: return "Экспериментальные";
            default: return "";
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id < 0 || item.id >= ENTRIES.length) {
            return;
        }
        AndroidUtilities.hideKeyboard(searchField);
        presentFragment(NovaGramSettingsActivity.newInstance(
                (Integer) ENTRIES[item.id][1],
                (Integer) ENTRIES[item.id][2]));
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
