package bot.command;

import bot.service.MessageSenderService;
import org.telegram.telegrambots.meta.api.objects.Update;

import java.nio.file.Path;

public class PublicCommand implements Command {
    private final MessageSenderService messageSender;
    private final String commandText;
    private final Path folder;

    public PublicCommand(String commandText, Path folder, MessageSenderService messageSender) {
        this.commandText = commandText;
        this.folder = folder;
        this.messageSender = messageSender;
    }

    @Override
    public String commandText() {
        return commandText;
    }

    @Override
    public void execute(Update update) {
        // пока заглушка: покажем, что папка получена
        messageSender.sendText(update, "Папка: " + folder, true);
    }
}
