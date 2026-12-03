package bot.command;

//import bot.keyboard.KeyboardFactory;
import bot.service.MessageSender;
import org.telegram.telegrambots.meta.api.objects.Update;

/**
 * Действие при /start команды
 */
public class StartCommand implements Command {

    private final MessageSender messageSender;
//    KeyboardFactory keyboardFactory;

    private final String startText = "Бот для загрузки файлов на домашний FTP.";

    public StartCommand(MessageSender messageSender) {
        this.messageSender = messageSender;
    }

    @Override
    public String commandText() {
        return "/start";
    }


    @Override
    public void execute(Update update) {
        messageSender.sendText(update, startText);
    }
}