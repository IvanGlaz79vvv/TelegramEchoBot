package bot.service;

import bot.keyboard.KeyboardFactory;
import bot.util.MessageInfoUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.methods.GetFile;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendPhoto;
import org.telegram.telegrambots.meta.api.objects.InputFile;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboard;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;

public class MessageSenderService {
    private static final Logger log = LoggerFactory.getLogger(MessageSenderService.class);
    private final TelegramClient telegramClient;
    private final KeyboardFactory keyboardFactory;
    private final UploadModeService uploadMode;

    public MessageSenderService(TelegramClient telegramClient, KeyboardFactory keyboardFactory, UploadModeService uploadMode) {
        this.telegramClient = telegramClient;
        this.keyboardFactory = keyboardFactory;
        this.uploadMode = uploadMode;
    }

    public void sendText(Update update, String text, boolean html) {
        sendText(update, text, html, keyboardFactory.makeKeyboard(uploadMode.get(MessageInfoUtil.of(update).chatId())));
    }

    public void sendText(Update update, String text, boolean html, ReplyKeyboardMarkup keyboard) {
        var request = SendMessage.builder()
                .chatId(MessageInfoUtil.of(update).chatId())
                .text(text)
                .parseMode(html ? "HTML" : null)
                .replyMarkup(keyboard)
                .build();
        try {
            telegramClient.execute(request);
        } catch (TelegramApiException e) {
            log.error("Ошибка отправки сообщения", e);
        }
    }

    /** Отправка по chatId с произвольной клавиатурой — для обновления клавиатуры после загрузки */
    public void sendText(Long chatId, String text, ReplyKeyboardMarkup keyboard) {
        execute(SendMessage.builder()
                .chatId(chatId)
                .text(text)
                .replyMarkup(keyboard)
                .build());
    }

    /** Отправка по chatId — когда Update под рукой не нужен */
    public void sendText(Long chatId, String text) {
        execute(SendMessage.builder()
                .chatId(chatId)
                .text(text)
                .build());
    }

    /** Единственная точка отправки фото: клавиатура — обычная или инлайн, неважно */
    public void sendPhoto(Update update, File photo, ReplyKeyboard keyboard) {
        SendPhoto request = SendPhoto.builder()
                .chatId(MessageInfoUtil.of(update).chatId())
                .photo(new InputFile(photo))
                .replyMarkup(keyboard)
                .build();
        try {
            telegramClient.execute(request);
        } catch (TelegramApiException e) {
            log.error("Не удалось отправить фото", e);
        }
    }

    /**
     * Скачивает файл Telegram по fileId во временный файл на диске.
     * Удалить файл должен вызывающий код после использования.
     */
    public Path downloadPhoto(String fileId) throws IOException {
        try {
            // 1. Спросить у Telegram, где лежит файл
            org.telegram.telegrambots.meta.api.objects.File tgFile = telegramClient.execute(new GetFile(fileId));

            // 2. Скачать во временное место на диске
            java.io.File downloaded = telegramClient.downloadFile(tgFile);
            log.info("Скачано во временное место: {}", downloaded.getAbsolutePath());

            return downloaded.toPath();
        } catch (TelegramApiException e) {
            throw new IOException("Не удалось получить файл по fileId: " + fileId, e);
        }
    }

    /**
     * Единая точка текстовых сообщений: все исключения и логи живут здесь
     */
    private void execute(SendMessage message) {
        try {
            telegramClient.execute(message);
        } catch (TelegramApiException e) {
            log.error("Не удалось отправить сообщение: {}", e.getMessage(), e);
        }
    }
}
