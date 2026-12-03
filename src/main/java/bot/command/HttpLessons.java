package bot.command;

import bot.service.MessageSender;
import org.telegram.telegrambots.meta.api.objects.Update;

public class HttpLessons implements Command {

    private final MessageSender messageSender;

    private final String startText = "<b>HTTP (HyperText Transfer Protocol)</b> — протокол передачи гипертекста. Это сетевой протокол прикладного уровня, который используется для обмена данными между клиентом и сервером в интернете.";

    public HttpLessons(MessageSender messageSender) {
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
