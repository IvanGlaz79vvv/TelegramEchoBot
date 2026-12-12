package bot.service;

import bot.keyboard.KeyboardFactory;
import bot.util.MessageInfoUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.methods.GetFile;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardRow;
import org.telegram.telegrambots.meta.api.objects.webapp.WebAppInfo;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

public class MessageSenderService {
    private static final Logger log = LoggerFactory.getLogger(MessageSenderService.class);
    private final TelegramClient telegramClient;
    private final KeyboardFactory keyboardFactory;
    private final UploadModeService uploadMode;
    private final String galleryUrl;


    public MessageSenderService(TelegramClient telegramClient, KeyboardFactory keyboardFactory, UploadModeService uploadMode, String galleryUrl) {
        this.telegramClient = telegramClient;
        this.keyboardFactory = keyboardFactory;
        this.uploadMode = uploadMode;
        this.galleryUrl = galleryUrl;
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
        execute(request);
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

    /**
     * Скачивает файл Telegram по fileId во временный файл на диске.
     * Вызывается PhotoHandlerService при сохранении присланных фото и документов.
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

    private static InlineKeyboardMarkup galleryKeyboard(String url) {
        InlineKeyboardButton button = InlineKeyboardButton.builder()
                .text("Открыть галерею")
                .webApp(new WebAppInfo(url))
                .build();

        InlineKeyboardRow row = new InlineKeyboardRow();
        row.add(button);

        return new InlineKeyboardMarkup(List.of(row));
    }

    public void showGallery(Update update, String folderKey) {
        long chatId = MessageInfoUtil.of(update).chatId();
        String key = folderKey == null || folderKey.isEmpty() ? "" : folderKey;
        String text = "📷 Галерея — " + (key.isEmpty() ? "Общая папка" : key);
        String url = key.isEmpty()
                ? galleryUrl + "?t=" + System.currentTimeMillis()
                : galleryUrl + "/?folder=" + URLEncoder.encode(key, StandardCharsets.UTF_8) + "&t=" + System.currentTimeMillis();

        try {
            Message m = telegramClient.execute(SendMessage.builder()
                    .chatId(String.valueOf(chatId))
                    .text(text)
                    .replyMarkup(galleryKeyboard(url))
                    .build());
            log.info("Карточка галереи отправлена: '{}' (messageId={})", key, m.getMessageId());
        } catch (TelegramApiException e) {
            log.error("Не удалось отправить карточку галереи: {}", e.getMessage(), e);
        }
    }
}
