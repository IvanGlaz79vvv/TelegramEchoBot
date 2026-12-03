package bot.command;

import bot.service.MessageSender;
import org.telegram.telegrambots.meta.api.objects.Update;

/**
 * Действие при /myid команды
 */
public class UserIdCommand implements Command {

    private final MessageSender messageSender;

    private final String answerPattern = "Ваш ID: %s";

    public UserIdCommand(MessageSender messageSender) {
        this.messageSender = messageSender;
    }

    @Override
    public String commandText() {
        return "/myid";
    }

    @Override
    public void execute(Update update) {
        long senderId = update.getMessage().getChatId();
        messageSender.sendText(update, answerPattern.formatted(senderId), true);

    }
}