package bot.service;

import bot.command.FolderTypeCommand;
import bot.keyboard.KeyboardFactory;
import bot.model.UserModel;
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
import java.util.ArrayList;
import java.util.List;

public class PhotoHandlerService {
    Logger log = LoggerFactory.getLogger(PhotoHandlerService.class);
    private final MessageSenderService messageSender; // скачает по fileId
    private final FileStorageService storage;         // локальный или FTP — неважно
//    private final FileRegistry registry;
    private final UploadModeService uploadMode;
    KeyboardFactory keyboardFactory;

    public PhotoHandlerService(MessageSenderService messageSender, FileStorageService storage/*, FileRegistry registry*/, UploadModeService uploadMode, KeyboardFactory keyboardFactory) {
        this.messageSender = messageSender;
        this.storage = storage;
//        this.registry = registry;
        this.uploadMode = uploadMode;
        this.keyboardFactory = keyboardFactory;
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

        String fileName = sanitizeFileName(message.getCaption()) + ".jpg";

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
        UserModel botUser = new UserModel(user.getId(), user.getFirstName());

        Path tempFile;
        try {
            tempFile = messageSender.downloadPhoto(fileId);
        } catch (IOException e) {
            log.error("Не удалось скачать файл по fileId {}: {}", fileId, e.getMessage(), e);
            return;
        }

        FolderTypeCommand mode = uploadMode.get(botUser.chatId());
        String folder = (mode == FolderTypeCommand.PUBLIC) ? "" : storage.userFolder(botUser);
        log.info("Режим загрузки: {} → сохраняю в '{}'", mode, folder);
        String where = (mode == FolderTypeCommand.PUBLIC) ? "общую" : "личную";

        // один-единственный листинг за всю операцию — до загрузки
        List<String> raw = storage.list(folder);
        log.info("storage.list('{}') вернул сырой список: {}", folder, raw);

        List<String> existing = filesOnly(raw);
        String unique = uniqueName(existing, fileName);
        if (!unique.equals(fileName)) {
            log.info("Имя '{}' занято, сохраняю как '{}'", fileName, unique);
        }

        List<String> savedNames = storage.upload(tempFile.toString(), folder, unique);

        if (savedNames.isEmpty()) {
            log.warn("Не удалось сохранить файл для пользователя {}", user.getId());
            return;
        }

        // клавиатуру собираем из «что было» + «что только что сохранили»,
        // а не из повторного листинга — так в неё не попадают фантомы и дубли
        List<String> names = new ArrayList<>(existing);
        for (String saved : savedNames) {
            if (!names.contains(saved)) {
                names.add(saved);
            }
        }

        messageSender.sendText(botUser.chatId(),
                "Файл сохранён в " + where + " папку: " + savedNames.get(0),
                keyboardFactory.folderKeyboard(mode, folder, names));


        //TODO: кэш fileId для отправки без повторного скачивания с FTP. Когда вернём FileRegistry — здесь будем сохранять пару "папка/имя" -> fileId ОТПРАВЛЕННОГО файла (не исходного!), см. обсуждение: fileId пользователя и fileId из ответа Telegram — разные вещи.
        /*for (String actualName : savedNames) {
            String key = folder + "/" + actualName;
            registry.put(key, fileId);
            log.info("Файл зарегистрирован: ключ='{}', fileId='{}'", key, fileId);
        }*/

        try {
            Files.deleteIfExists(tempFile);
        } catch (IOException e) {
            log.warn("Не удалось удалить временный файл {}", tempFile, e);
        }
    }

    /** Оставляет только файлы: у файлов есть расширение (точка в имени), папки юзеров вида "81107993_Алёна..." — нет */
    private List<String> filesOnly(List<String> items) {
        if (items == null) {
            return List.of();
        }
        return items.stream()
                .filter(name -> name != null && name.contains("."))
                .collect(java.util.stream.Collectors.toList());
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
    /** Гарантирует уникальность имени: при повторе добавляет суффикс " (1)", " (2)", ... */
    private String uniqueName(List<String> existing, String fileName) {
        if (!existing.contains(fileName)) {
            return fileName;
        }
        String base = fileName;
        String ext = "";
        int dot = fileName.lastIndexOf('.');
        if (dot > 0) {
            base = fileName.substring(0, dot);
            ext = fileName.substring(dot);
        }
        int i = 1;
        while (existing.contains(base + " (" + i + ")" + ext)) {
            i++;
        }
        return base + " (" + i + ")" + ext;
    }

}
