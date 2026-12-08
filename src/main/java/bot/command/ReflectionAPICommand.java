package bot.command;

import bot.service.MessageSenderService;
import org.telegram.telegrambots.meta.api.objects.Update;

public class ReflectionAPICommand implements Command {

    private final MessageSenderService messageSender;

    private final String startText = "<b>ReflectionAPI</b> — инструмент, позволяющий программе исследовать и модифицировать свою собственную структуру и поведение во время выполнения.";

    public ReflectionAPICommand(MessageSenderService messageSender) {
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
