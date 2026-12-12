package bot;

import bot.command.BotCommands;
import bot.command.FolderTypeCommand;
import bot.keyboard.KeyboardFactory;
import bot.service.*;
import bot.util.MessageInfoUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.message.Message;

//todo Сделать в админке кнопку оновления (сканирования) всех файлов на ftp. Если файла нет в реестре - получить его id через загрузку на сервер телеграм и запсисать в реестр.

public class EchoBot implements LongPollingSingleThreadUpdateConsumer {
    private static final Logger log = LoggerFactory.getLogger(EchoBot.class);

    private final MessageSenderService messageSender;
    private final BotCommands botCommands;
    private final PhotoHandlerService photoHandler;
    private final UploadModeService uploadModeService;

    public EchoBot(MessageSenderService messageSender, PhotoHandlerService photoHandler,
                   UploadModeService uploadModeService) {
        this.messageSender = messageSender;
        this.photoHandler = photoHandler;
        this.uploadModeService = uploadModeService;

        this.botCommands = new BotCommands(messageSender, new KeyboardFactory(uploadModeService), uploadModeService);
    }

    @Override
    public void consume(Update update) {
        try {
            if (!update.hasMessage()) {
                log.warn("Получен апдейт без сообщения");
                return;
            }

            Message message = update.getMessage();
            MessageInfoUtil messageInfo = MessageInfoUtil.of(update);
            MDC.put("user", messageInfo.chatId() + " " + messageInfo.firstName());
            log.info("messageInfo - {}", messageInfo);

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
                botCommands.dispatch(BotCommands.LABEL_TO_COMMAND.get(text), update);
                return;
            }

            if (text.startsWith("/")) {
                botCommands.dispatch(text, update);
                return;
            }

            // Показ фото переехал в веб-интерфейс — в чате имена файлов больше не кликаются
            messageSender.sendText(update, "Просмотр файлов — в веб-интерфейсе. Здесь бот только сохраняет.", true);

        } finally {
            MDC.clear();
        }
    }
}
