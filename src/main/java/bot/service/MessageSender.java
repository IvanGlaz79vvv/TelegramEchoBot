package bot.service;

import bot.config.Config;
import bot.keyboard.KeyboardFactory;
import bot.model.User;
import bot.util.MessageInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.methods.GetFile;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendPhoto;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

//import bot.keyboard.KeyboardFactory;

public class MessageSender {
    private static final Logger log = LoggerFactory.getLogger(MessageSender.class);
    private final TelegramClient telegramClient;
    private final Config config;
    private final KeyboardFactory keyboardFactory;
    private final FileStorage storage;

    public MessageSender(TelegramClient telegramClient, Config config, KeyboardFactory keyboardFactory, FileStorage storage) {
        this.telegramClient = telegramClient;
        this.config = config;
        this.keyboardFactory = keyboardFactory;
        this.storage = storage;
    }

    /**
     * Обычный текст
     */
    public void sendText(Update update, String text) {
        sendText(update, text, null);
    }

    public void sendText(Update update, String text, ReplyKeyboardMarkup keyboard) {
        execute(SendMessage.builder()
                .chatId(MessageInfo.of(update).chatId())
                .text(text)
                .replyMarkup(keyboard)
                .build());
    }

    /**
     * Текст с HTML-форматированием (жирный, курсив и т.д.)
     */
    public void sendText(Update update, String text, boolean html) {
        var builder = SendMessage.builder()
                .chatId(MessageInfo.of(update).chatId())
                .text(text);
        if (html) {
            builder.parseMode("HTML");
        }
        execute(builder.build());
    }

    public void sendText(Long chatId, String text, boolean html) {
        var builder = SendMessage.builder()
                .chatId(chatId)
                .text(text);
        if (html) {
            builder.parseMode("HTML");
        }
        execute(builder.build());
    }

    /**
     * Отправка по chatId — когда Update под рукой не нужен
     */
    public void sendText(Long chatId, String text) {
        execute(SendMessage.builder()
                .chatId(chatId)
                .text(text)
                .build());
    }

    public void savePhoto(User user, String fileId, String name) {
        java.io.File downloaded = null;
        try {
            // 1. Спросить у Telegram, где лежит файл по его id
            org.telegram.telegrambots.meta.api.objects.File tgFile = telegramClient.execute(new GetFile(fileId));

            // 2. Скачать во временное место на диске
            downloaded = telegramClient.downloadFile(tgFile);
            log.info("Скачано во временное место: {}", downloaded.getAbsolutePath());

            // 3. Получить имя личной папки юзера через хранилище
            String folder = storage.userFolder(user);

            // 4. Отдать хранилищу: temp-файл → папка юзера под именем name
            List<String> saved = storage.upload(downloaded.getAbsolutePath(), folder, name);

            // 5. Отчитаться в лог по результату
            if (saved.isEmpty()) {
                log.warn("Не удалось сохранить фото '{}' от {}", name, user.chatId());
            } else {
                log.info("Сохранено: {}/{}", folder, saved.get(0));
            }

        } catch (TelegramApiException e) {
            log.error("Ошибка скачивания фото {} от {}: {}", fileId, user.chatId(), e.getMessage(), e);
        } finally {
            // 6. temp-файл больше не нужен — убираем
            if (downloaded != null && downloaded.exists()) {
                try {
                    Files.deleteIfExists(downloaded.toPath());
                } catch (IOException e) {
                    log.warn("Не удалось удалить временный файл {}", downloaded.getAbsolutePath(), e);
                }
            }
        }
    }


    /**
     * Единая точка текстовых сообщений: все исключения и логи живут здесь
     */
    private void execute(SendMessage message) {
        try {
            message.setReplyMarkup(keyboardFactory.makeKeyboard());
            telegramClient.execute(message);
        } catch (TelegramApiException e) {
            log.error("Не удалось отправить сообщение: {}", e.getMessage(), e);
        }
    }

    /**
     * Единая точка картинок (фото): все исключения и логи живут здесь
     */
    private Message execute(SendPhoto message) {
        try {
            return telegramClient.execute(message);
        } catch (TelegramApiException e) {
            log.error("Не удалось отправить картинку: {}", e.getMessage(), e);
            return null;
        }
    }
}
