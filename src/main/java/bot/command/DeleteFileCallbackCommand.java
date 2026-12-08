package bot.command;

import bot.keyboard.KeyboardFactory;
import bot.model.UserModel;
import bot.service.FileStorageService;
import bot.service.MessageSenderService;
import bot.service.UploadModeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;

import java.util.List;

public class DeleteFileCallbackCommand implements Command {
    private static final Logger log = LoggerFactory.getLogger(DeleteFileCallbackCommand.class);

    private final FileStorageService storage;
    private final MessageSenderService messageSender;
    private final KeyboardFactory keyboardFactory;
    private final UploadModeService uploadModeService;

    public DeleteFileCallbackCommand(FileStorageService storage, MessageSenderService messageSender, KeyboardFactory keyboardFactory, UploadModeService uploadModeService) {
        this.storage = storage;
        this.messageSender = messageSender;
        this.keyboardFactory = keyboardFactory;
        this.uploadModeService = uploadModeService;
    }

    @Override
    public String commandText() {
        return "delete_file";
    }

    @Override
    public void execute(Update update) {
        CallbackQuery callback = update.getCallbackQuery();

        // формат: del|M|имя  или  del|P|имя
        String data = callback.getData();
        String[] parts = data.split("\\|", 3);
        if (parts.length != 3 || !"del".equals(parts[0])) {
            log.warn("Некорректный callback: {}", data);
            return;
        }

        long chatId = callback.getMessage().getChatId();
        String fileName = parts[2];

        // папку восстанавливаем здесь: M — личная пользователя, P — общая (пустая)
        String folder = "";
        if ("M".equals(parts[1])) {
            UserModel user = new UserModel(chatId, callback.getFrom().getFirstName());
            folder = storage.userFolder(user);
        }

        log.info("Удаление файла '{}' из папки '{}', пользователь {}", fileName, folder, chatId);

        boolean deleted = storage.delete(folder, fileName);
        log.info("Результат удаления: файл='{}', папка='{}', deleted={}", fileName, folder, deleted);

        // клавиатуру обновляем в любом случае — из свежего листинга,
        // чтобы кнопка удалённого файла исчезла даже при сбое удаления
        FolderTypeCommand mode = folder.isEmpty() ? FolderTypeCommand.PUBLIC : FolderTypeCommand.MY;
        uploadModeService.set(chatId, mode);
        List<String> files = KeyboardFactory.filesOnly(storage.list(folder));
        log.info("Клавиатура после удаления: {} файлов в '{}'", files.size(), folder);

        if (deleted) {
            log.info("Файл удалён: '{}' из '{}'", fileName, folder);
            messageSender.sendText(chatId, "🗑 «" + fileName + "» удалён",
                    keyboardFactory.folderKeyboard(mode, folder, files));
        } else {
            log.warn("Не удалось удалить файл '{}' из '{}'", fileName, folder);
            messageSender.sendText(chatId, "⚠️ Не удалось удалить «" + fileName + "»",
                    keyboardFactory.folderKeyboard(mode, folder, files));
        }
    }
}
