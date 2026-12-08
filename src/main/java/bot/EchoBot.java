package bot;

import bot.command.BotCommands;
import bot.command.FolderTypeCommand;
import bot.keyboard.KeyboardFactory;
import bot.model.UserModel;
import bot.service.FileStorageService;
import bot.service.MessageSenderService;
import bot.service.PhotoHandlerService;
import bot.service.UploadModeService;
import bot.util.MessageInfoUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboard;


import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

//todo Проверить работу на локальном диске!
//todo Дальше по плану: JSON-хранилище (кэш file_id — тот todo из EchoBot с fallback «file_id → FTP → новый file_id → перезапись»), кнопка переименования фото, плюс твоя админка «Пользователи» из todo-комментария.

//todo Фото в 🌐 общей папке останется под прежним именем, а Ваше 📥 фото получит тег _pers:
//Перед_прогулкой_pers.jpg
//Переименовать?
//Кнопки:
//✏️ Переименовать (добавить тег) | 🚫 Не менять
//
//После успеха:
//
//Готово. Ваше фото теперь: Перед_прогулкой_pers.jpg
//[📥 Личное] [🌐 Общее] [🎞 Оба]

//todo При запросе фото пользователь достаёшь file_id из JSON. Пробуешь отправить фото этим file_id. Если Telegram вернул ошибку «wrong file id» — тогда читаешь файл с FTP, отправляешь заново, получаешь новый file_id и перезаписываешь запись в JSON.
//todo Сделать кнопку-админку "Пользователи" для меня, чтобы с телефона заходить в личные папки юзеров.
//todo Эскиз фото с подписю-названием, чтобы можно было найти его на клавиатуре. И расположение эскизов должно соответствовать клавиатуре.
//todo Сделать уведомления о загрузке фото в общую папку для всех юзеров чьи ппапки есть на ftp.
//todo Aдмин-панель и управление настройками через бота.

public class EchoBot implements LongPollingSingleThreadUpdateConsumer {
    private static final Logger log = LoggerFactory.getLogger(EchoBot.class);

    private final MessageSenderService messageSender;
    private final KeyboardFactory keyboardFactory;
    private final BotCommands botCommands;
    private final PhotoHandlerService photoHandler;
    private final FileStorageService fileStorage;
    private final UploadModeService uploadModeService;

    public EchoBot(MessageSenderService messageSender, KeyboardFactory keyboardFactory,
                   PhotoHandlerService photoHandler, FileStorageService fileStorage, UploadModeService uploadModeService) {
        this.messageSender = messageSender;
        this.keyboardFactory = keyboardFactory;
        this.photoHandler = photoHandler;
        this.fileStorage = fileStorage;
        this.uploadModeService = uploadModeService;
        this.botCommands = new BotCommands(messageSender, fileStorage, keyboardFactory, uploadModeService);
    }

    @Override
    public void consume(Update update) {
        try {
            // Клик по инлайн-кнопке — обрабатываем и выходим
            if (update.hasCallbackQuery()) {
                var callback = update.getCallbackQuery();
                // callback.getMessage() может быть недоступен для старых сообщений,
                // а from — всегда на месте, поэтому данные берём из getFrom()
                MDC.put("user", callback.getFrom().getId() + " " + callback.getFrom().getFirstName());
                log.info("Callback: {}", callback.getData());
                botCommands.dispatch("delete_file", update);
                return;
            }

            if (!update.hasMessage()) {
                log.warn("Получен апдейт без сообщения");
                return;
            }

            Message message = update.getMessage();
            MessageInfoUtil messageInfo = MessageInfoUtil.of(update);
            MDC.put("user", messageInfo.chatId() + " " + messageInfo.firstName());
            log.info("messageInfo - {}", messageInfo);

            try {
                // Сначала файлы — если есть, обрабатываем и выходим
                if (message.hasPhoto()) {
                    photoHandler.savePhoto(message);
                    return;
                }
                if (message.hasDocument()) {
                    photoHandler.saveDocument(message);
                    return;
                }

                // Дальше только текст и команды
                if (!message.hasText()) {
                    log.warn("В сообщении нет текста");
                    return;
                }

                String text = message.getText();
                log.info("Текст сообщения: '{}'", text);

                // Переключение режима загрузки
                if (text.startsWith("📥 Грузить в:") || text.startsWith("🌐 Грузить в:")) {
                    FolderTypeCommand next = uploadModeService.toggle(messageInfo.chatId());
                    String msg = next == FolderTypeCommand.MY
                            ? "Теперь фото сохраняются в ЛИЧНУЮ папку."
                            : "Теперь фото сохраняются в ОБЩУЮ папку.";
                    messageSender.sendText(update, msg, true);
                    return;
                }

                if (BotCommands.LABEL_TO_COMMAND.containsKey(text)) {
                    String realCommand = BotCommands.LABEL_TO_COMMAND.get(text);
                    log.info("Найдена кнопка '{}', команда: {}", text, realCommand);
                    botCommands.dispatch(realCommand, update);
                    return;
                }

                if (text.startsWith("/")) {
                    botCommands.dispatch(text, update);
                    return;
                }

                // Клик по имени фото — сначала личная папка, потом общая
                UserModel user = new UserModel(messageInfo.chatId(), messageInfo.firstName());

                String folder = fileStorage.userFolder(user);
                Path photo = fileStorage.download(folder, text);
                if (photo == null) {
                    folder = "";
                    photo = fileStorage.download(folder, text);
                }

                if (photo != null) {
                    FolderTypeCommand mode = uploadModeService.get(messageInfo.chatId());
                    List<String> files = KeyboardFactory.filesOnly(fileStorage.list(folder));
                    log.info("Клавиатура после отдачи фото '{}': {} файлов", folder, files.size());

                    // Клавиатура: инлайн с кнопкой удаления, если имя влезло в callback,
                    // иначе — обычная клавиатура папки. Обе приводим к общему типу Keyboard.
                    InlineKeyboardMarkup deleteKb = KeyboardFactory.deleteKeyboard(folder, text);
                    ReplyKeyboard kb = (deleteKb != null)
                            ? deleteKb
                            : keyboardFactory.folderKeyboard(mode, folder, files);

                    messageSender.sendPhoto(update, photo.toFile(), kb);

                    // Временный файл скачан с FTP — после отправки убираем,
                    // иначе при каждом клике он копится на диске
                    try {
                        Files.deleteIfExists(photo);
                    } catch (IOException e) {
                        log.warn("Не удалось удалить временный файл {}", photo, e);
                    }
                    return;
                }

                messageSender.sendText(update, "Эхо: " + text, true);

            } catch (Exception e) {
                log.error("Ошибка обработки update", e);
            }
        } finally {
            MDC.clear();
        }
    }
}
