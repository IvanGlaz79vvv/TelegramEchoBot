package bot.repository;

import bot.command.Command;
import bot.service.MessageSender;
import org.telegram.telegrambots.meta.api.objects.Update;

public class PhotoCommand implements Command {
    private final MessageSender messageSender;
    private final String commandText;
    private final String fileId;

    public PhotoCommand(String commandText, String fileId, MessageSender messageSender) {
        this.commandText = commandText;
        this.fileId = fileId;
        this.messageSender = messageSender;
    }

    @Override
    public String commandText() {
        return commandText;
    }

    @Override
    public void execute(Update update) {
        messageSender.sendPhotoById(String.valueOf(update.getMessage().getChatId()), fileId);
    }

}
