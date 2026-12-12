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
import java.util.List;

public class PhotoHandlerService {
    private static final Logger log = LoggerFactory.getLogger(PhotoHandlerService.class);
    private final MessageSenderService messageSender; // скачает по fileId
    private final FileStorageService storage;         // локальный или FTP — неважно
    private final FileRegistryService fileRegistryService;
    private final UploadModeService uploadModeService;
    private final KeyboardFactory keyboardFactory;

    public PhotoHandlerService(MessageSenderService messageSender, FileStorageService storage,
                               FileRegistryService fileRegistryService, UploadModeService uploadModeService,
                               KeyboardFactory keyboardFactory) {
        this.messageSender = messageSender;
        this.storage = storage;
        this.uploadModeService = uploadModeService;
        this.keyboardFactory = keyboardFactory;
        this.fileRegistryService = fileRegistryService;
    }

    /**
     * Фото: Telegram всегда отдаёт JPEG, поэтому расширение фиксируем здесь.
     * Размеры берём из PhotoSize и сразу пишем в реестr — галерее не придётся их мерять.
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
        saveToStorage(message, fileId, fileName, photoSize.getWidth(), photoSize.getHeight());
    }

    /**
     * Документ: имя из подписи, расширение — из оригинального имени файла.
     * Размеров у документа нет — реестр получит запись без width/height,
     * при первом открытии галереи их дозапишет measure().
     */
    public void saveDocument(Message message) {
        Document doc = message.getDocument();
        if (doc == null) {
            log.warn("В сообщении нет документа: {}", message.getMessageId());
            return;
        }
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
            // без подписи — оставляем оригинальное имя;
            // если Telegram прислал документ вовсе без имени — фолбэк на дату
            if (originalName == null || originalName.isBlank()) {
                originalName = LocalDateTime.now()
                        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + ".dat";
            }
            name = originalName;
        }
        saveToStorage(message, fileId, name, null, null);
    }

    /**
     * Общая механика: скачать → сохранить → зарегистрировать → убрать временный.
     * Удаление temp-файла — сразу после upload, чтобы любые ранние выходы
     * (неудачная загрузка) не оставляли мусор на диске.
     */
    private void saveToStorage(Message message, String fileId, String fileName, Integer width, Integer height) {
        User user = message.getFrom();
        UserModel botUser = new UserModel(user.getId(), user.getFirstName());

        Path tempFile;
        try {
            tempFile = messageSender.downloadPhoto(fileId);
        } catch (IOException e) {
            log.error("Не удалось скачать файл по fileId {}: {}", fileId, e.getMessage(), e);
            return;
        }

        FolderTypeCommand mode = uploadModeService.get(botUser.chatId());
        String folder = (mode == FolderTypeCommand.PUBLIC) ? "" : storage.userFolder(botUser);
        log.info("Режим загрузки: {} → сохраняем в '{}'", mode, folder);
        String where = (mode == FolderTypeCommand.PUBLIC) ? "общую" : "личную";

        // один-единственный листинг за всю операцию — до загрузки
        List<String> existing = KeyboardFactory.filesOnly(storage.list(folder));
        String unique = uniqueName(existing, fileName);
        if (!unique.equals(fileName)) {
            log.info("Имя '{}' занято, сохраняем как '{}'", fileName, unique);
        }

        List<String> savedNames = storage.upload(tempFile.toString(), folder, unique);

        // temp больше не нужен — убираем сразу, до любых ранних выходов
        try {
            Files.deleteIfExists(tempFile);
        } catch (IOException e) {
            log.warn("Не удалось удалить временный файл {}", tempFile, e);
        }

        if (savedNames.isEmpty()) {
            log.warn("Не удалось сохранить файл для пользователя {}", user.getId());
            return;
        }

        // Регистрируем в реестре: ключ "папка/имя" -> fileId Telegram (+ размеры, если известны).
        // fileId отсюда возьмёт веб-интерфейс для превью
        for (String actualName : savedNames) {
            String key = folder.isEmpty() ? actualName : folder + "/" + actualName;
            fileRegistryService.put(key, fileId, width, height);
            log.info("Файл зарегистрирован в реестре: {}", key);
        }

        // Сообщение без фото-клавиатуры: показ переехал в веб-интерфейс
        messageSender.sendText(botUser.chatId(),
                "Файл сохранён в " + where + " папку: " + savedNames.get(0));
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

    /**
     * Гарантирует уникальность имени: при повторе добавляет суффикс " (1)", " (2)", ...
     */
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
