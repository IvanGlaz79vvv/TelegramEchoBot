package bot;

import bot.command.BotCommands;
import bot.command.FolderType;
import bot.keyboard.KeyboardFactory;
import bot.model.BotUser;
import bot.service.FileStorage;
import bot.service.MessageSender;
import bot.service.PhotoHandler;
import bot.service.UploadModeService;
import bot.util.MessageInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.message.Message;

import java.nio.file.Path;
import java.util.List;

public class EchoBot implements LongPollingSingleThreadUpdateConsumer {
    private static final Logger log = LoggerFactory.getLogger(EchoBot.class);

    private final MessageSender messageSender;
    private final KeyboardFactory keyboardFactory;
    private final BotCommands botCommands;
    private final PhotoHandler photoHandler;
    private final FileStorage fileStorage;
    private final UploadModeService uploadModeService;

    public EchoBot(MessageSender messageSender, KeyboardFactory keyboardFactory,
                   PhotoHandler photoHandler, FileStorage fileStorage, UploadModeService uploadModeService) {
        this.messageSender = messageSender;
        this.keyboardFactory = keyboardFactory;
        this.photoHandler = photoHandler;
        this.fileStorage = fileStorage;
        this.uploadModeService = uploadModeService;
        this.botCommands = new BotCommands(messageSender, fileStorage, keyboardFactory);
    }



    @Override
    public void consume(Update update) {
        if (!update.hasMessage()) {
            log.warn("Получен апдейт без сообщения");
            return;
        }

        Message message = update.getMessage();
        MessageInfo messageInfo = MessageInfo.of(update);
        log.info("[" + messageInfo.chatId() + " " + messageInfo.firstName() + "]\t" + "messageInfo -\t{}", messageInfo);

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
            log.info("[" + messageInfo.chatId() + " " + messageInfo.firstName() + "]\t" + "Текст сообщения: '{}'", text);

            /***************************/
            /**------------------------*/
            if (text.startsWith("📥 Грузить в:") || text.startsWith("🌐 Грузить в:")) {
                FolderType next = uploadModeService.toggle(messageInfo.chatId());
                String msg = next == FolderType.MY
                        ? "Теперь фото сохраняются в ЛИЧНУЮ папку."
                        : "Теперь фото сохраняются в ОБЩУЮ папку.";
                messageSender.sendText(update, msg, true);
                return;
            }
            /**------------------------*/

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

            /********************/
            // клик по имени фото — раньше эха
            MessageInfo info = MessageInfo.of(update);
            BotUser user = new BotUser(info.chatId(), info.firstName(), List.of());

            Path photo = null;
            String folder = null;

            // сначала личная папка, потом общая
            folder = fileStorage.userFolder(user);
            photo = fileStorage.download(folder, text);
            if (photo == null) {
                folder = "";
                photo = fileStorage.download(folder, text);
            }

            if (photo != null) {
                List<String> files = fileStorage.list(folder);
                messageSender.sendPhoto(update, photo.toFile(),
                        keyboardFactory.folderKeyboard(files));
                return;
            }
            /********************/

            messageSender.sendText(update, "Эхо: " + text, true);

        } catch (Exception e) {
            log.error("Ошибка обработки update", e);
        }
    }
}
