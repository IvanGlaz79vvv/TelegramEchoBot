package bot.command;

import bot.keyboard.KeyboardFactory;
import bot.model.BotUser;
import bot.service.FileStorage;
import bot.service.MessageSender;
import bot.util.MessageInfo;
import org.telegram.telegrambots.meta.api.objects.Update;

import java.util.List;

public class FolderCommand implements Command {
    private final String commandName;
    private final FolderType folderType;
    private final FileStorage storage;
    private final MessageSender messageSender;
    private final KeyboardFactory keyboardFactory;

    public FolderCommand(String commandName, FolderType folderType,
                         FileStorage storage, MessageSender messageSender, KeyboardFactory keyboardFactory) {
        this.commandName = commandName;
        this.folderType = folderType;
        this.storage = storage;
        this.messageSender = messageSender;
        this.keyboardFactory = keyboardFactory;
    }

    @Override
    public String commandText() {
        return commandName;
    }

    @Override
    public void execute(Update update) {
        MessageInfo info = MessageInfo.of(update);
        BotUser user = new BotUser(info.chatId(), info.firstName(), List.of());

        String folder = (folderType == FolderType.PUBLIC)
                ? ""                              // "" — общая папка
                : storage.userFolder(user);       // личная: chatId_firstName

        List<String> files = storage.list(folder);

        if (files.isEmpty()) {
            messageSender.sendText(update, "В папке пока нет файлов.", true);
            return;
        }

        messageSender.sendText(update, "Фото в папке (нажми на имя):", true,
                keyboardFactory.folderKeyboard(files));

        /*StringBuilder sb = new StringBuilder("Файлы в папке:\n");
        for (String file : files) {
            sb.append("📄 ").append(file).append("\n");
        }
        messageSender.sendText(update, sb.toString(), true);*/
    }
}
