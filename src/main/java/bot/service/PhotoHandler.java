package bot.service;

import bot.command.FolderType;
import bot.model.BotUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.objects.Document;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.telegram.telegrambots.meta.api.objects.photo.PhotoSize;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class PhotoHandler {
    Logger log = LoggerFactory.getLogger(PhotoHandler.class);
    private final MessageSender messageSender; // скачает по fileId
    private final FileStorage storage;         // локальный или FTP — неважно
    private final FileRegistry registry;
    private final UploadModeService uploadMode;

    public PhotoHandler(MessageSender messageSender, FileStorage storage, FileRegistry registry, UploadModeService uploadMode) {
        this.messageSender = messageSender;
        this.storage = storage;
        this.registry = registry;
        this.uploadMode = uploadMode;
    }

    /**
     * Фото: Telegram всегда отдаёт JPEG, поэтому расширение фиксируем здесь
     */
    public void savePhoto(Message message) {
        List<PhotoSize> photoSizes = message.getPhoto();
        if (photoSizes == null || photoSizes.isEmpty()) {
            log.warn("В сообщении нет фото: {}", message.getMessageId());
            return;
        }
        PhotoSize photoSize = photoSizes.get(photoSizes.size() - 1);
        String fileId = photoSize.getFileId();

        String fileName = sanitizeFileName(message.getCaption()) + ".jpg"; // ← вот недостающее расширение

        saveToStorage(message, fileId, fileName);
    }

    /**
     * Документ: имя из подписи, расширение — из оригинального имени файла
     */
    public void saveDocument(Message message) {
        Document doc = message.getDocument();
        String fileId = doc.getFileId();
        String originalName = doc.getFileName();

        String name;
        if (message.getCaption() != null && !message.getCaption().isBlank()) {
            String extension = "";
            if (originalName != null && originalName.contains(".")) {
                extension = originalName.substring(originalName.lastIndexOf('.'));
            }
            name = sanitizeFileName(message.getCaption()) + extension;
        } else {
            name = originalName; // без подписи — оставляем оригинальное имя
        }

        saveToStorage(message, fileId, name);
    }

    /**
     * Общая механика: скачать → сохранить → зарегистрировать → убрать временный
     */
    private void saveToStorage(Message message, String fileId, String fileName) {
        User user = message.getFrom();
        BotUser botUser = new BotUser(user.getId(), user.getFirstName(), List.of());

        Path tempFile;
        try {
            tempFile = messageSender.downloadPhoto(fileId);
        } catch (IOException e) {
            log.error("Не удалось скачать файл по fileId {}: {}", fileId, e.getMessage(), e);
            return;
        }

        /*String folder = storage.userFolder(botUser);*/   // ← УДАЛИТЬ эту строку
        FolderType mode = uploadMode.get(botUser.chatId());
        String folder = (mode == FolderType.PUBLIC) ? "" : storage.userFolder(botUser);
        String where = (mode == FolderType.PUBLIC) ? "общую" : "личную";

        List<String> savedNames = storage.upload(tempFile.toString(), folder, fileName);

        if (savedNames.isEmpty()) {
            log.warn("Не удалось сохранить файл для пользователя {}", user.getId());
            return;
        }

        messageSender.sendText(botUser.chatId(), "Файл сохранён в " + where + " папку: " + savedNames.get(0));


        for (String actualName : savedNames) {
            String key = folder + "/" + actualName;
            registry.put(key, fileId);
            log.info("Файл зарегистрирован: ключ='{}', fileId='{}'", key, fileId);
        }

        try {
            Files.deleteIfExists(tempFile);
        } catch (IOException e) {
            log.warn("Не удалось удалить временный файл {}", tempFile, e);
        }
    }

    /**
     * Чистое имя без расширения: подпись или дата сохранения
     */
    public String sanitizeFileName(String caption) {
        if (caption == null || caption.isBlank()) {
            return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
        }
        String cleaned = caption.replaceAll("[^\\p{L}\\p{N}]+", "_")
                .replaceAll("^_+|_+$", "");
        return cleaned.isEmpty()
                ? LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))
                : cleaned;
    }
}
