package bot.command;

import org.telegram.telegrambots.meta.api.objects.Update;

import java.util.Optional;

public interface Command {
    void execute(Update update);

    default String commandText() {
        return "";
    }
}
