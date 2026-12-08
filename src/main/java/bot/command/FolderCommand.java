package bot.command;

import bot.keyboard.KeyboardFactory;
import bot.model.UserModel;
import bot.service.FileStorageService;
import bot.service.MessageSenderService;
import bot.service.UploadModeService;
import bot.util.MessageInfoUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.objects.Update;

import java.util.List;

public class FolderCommand implements Command {
    private static final Logger log = LoggerFactory.getLogger(FolderCommand.class);

    private final String commandName;
    private final FolderTypeCommand folderType;
    private final FileStorageService storage;
    private final MessageSenderService messageSender;
    private final KeyboardFactory keyboardFactory;
    private final UploadModeService uploadModeService;

    public FolderCommand(String commandName, FolderTypeCommand folderType,
                         FileStorageService storage, MessageSenderService messageSender, KeyboardFactory keyboardFactory, UploadModeService uploadModeService) {
        this.commandName = commandName;
        this.folderType = folderType;
        this.storage = storage;
        this.messageSender = messageSender;
        this.keyboardFactory = keyboardFactory;
        this.uploadModeService = uploadModeService;
    }

    @Override
    public String commandText() {
        return commandName;
    }

    @Override
    public void execute(Update update) {
        MessageInfoUtil info = MessageInfoUtil.of(update);
        // Режим загрузки = открытая папка. Открыл «Общая» — грузим в общую, и наоборот
        uploadModeService.set(info.chatId(), folderType);

        UserModel user = new UserModel(info.chatId(), info.firstName());

        String folder = (folderType == FolderTypeCommand.PUBLIC)
                ? ""                              // "" — общая папка
                : storage.userFolder(user);       // личная: chatId_firstName

        // только файлы: папки юзеров и public в кнопки не попадают
        List<String> files = KeyboardFactory.filesOnly(storage.list(folder));
        log.info("{}: в '{}' файлов: {}", commandName, folder, files.size());

        if (files.isEmpty()) {
            messageSender.sendText(update, "В папке пока нет файлов.", true);
            return;
        }

        messageSender.sendText(update, "Фото в папке (нажми на имя):", true,
                keyboardFactory.folderKeyboard(folderType, folder, files));
    }
}
