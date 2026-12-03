package bot.command;

import bot.service.MessageSender;
import org.telegram.telegrambots.meta.api.objects.Update;

public class ReflectionAPI implements Command {

    private final MessageSender messageSender;

    private final String startText = "<b>ReflectionAPI</b> — инструмент, позволяющий программе исследовать и модифицировать свою собственную структуру и поведение во время выполнения.";

    public ReflectionAPI(MessageSender messageSender) {
        this.messageSender = messageSender;
    }

    @Override
    public String commandText() {
        return "/reflectionapi";
    }

    @Override
    public void execute(Update update) {
        messageSender.sendText(update, startText, true);
    }
}
