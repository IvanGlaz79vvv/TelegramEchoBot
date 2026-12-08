package bot.command;

import bot.service.MessageSenderService;
import org.telegram.telegrambots.meta.api.objects.Update;

public class HttpLessonsCommand implements Command {

    private final MessageSenderService messageSender;

    private final String startText = "<b>HTTP (HyperText Transfer Protocol)</b> — протокол передачи гипертекста. Это сетевой протокол прикладного уровня, который используется для обмена данными между клиентом и сервером в интернете.";

    public HttpLessonsCommand(MessageSenderService messageSender) {
        this.messageSender = messageSender;
    }

    @Override
    public String commandText() {
        return "/http";
    }

    @Override
    public void execute(Update update) {
        messageSender.sendText(update, startText, true);
    }
}
