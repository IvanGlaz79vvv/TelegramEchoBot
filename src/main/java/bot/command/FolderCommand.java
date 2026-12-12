package bot.command;

import bot.model.UserModel;
import bot.service.MessageSenderService;
import bot.service.UploadModeService;
import bot.util.FolderResolverUtil;
import bot.util.MessageInfoUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.objects.Update;

public class FolderCommand implements Command {
    private static final Logger log = LoggerFactory.getLogger(FolderCommand.class);

    private final String commandName;
    private final FolderTypeCommand folderType;
    private final MessageSenderService messageSender;
    private final UploadModeService uploadModeService;

    public FolderCommand(String commandName, FolderTypeCommand folderType,
                         MessageSenderService messageSender, UploadModeService uploadModeService) {
        this.commandName = commandName;
        this.folderType = folderType;
        this.messageSender = messageSender;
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

        String where = (folderType == FolderTypeCommand.PUBLIC) ? "ОБЩУЮ" : "ЛИЧНУЮ";
        messageSender.sendText(update, "Открыта " + where + " папка. Фото здесь будут сохраняться в неё. Просмотр файлов — в веб-интерфейсе.", true);

        String folderKey = (folderType == FolderTypeCommand.PUBLIC)
                ? ""
                : FolderResolverUtil.userFolder(new UserModel(info.chatId(), info.firstName()));
        messageSender.showGallery(update, folderKey);
    }
}
