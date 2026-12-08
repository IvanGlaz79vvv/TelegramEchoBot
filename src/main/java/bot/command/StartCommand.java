package bot.command;

import bot.service.MessageSenderService;
import org.telegram.telegrambots.meta.api.objects.Update;

/**
 * Действие при /start команды
 */
public class StartCommand implements Command {

    private final MessageSenderService messageSender;

    private final String startText = "Бот для загрузки файлов на домашний FTP. \n\n При сохранении фото внизу есть большая кнопка выбора места сохранения: \"грузить в: общая\" или \"Грузить в: личная\". \n\nЧтобы сменить место - кликни по ней. ОБРАЩАЙ ВНИМАНИЕ куда загружаешь! Фото в \uD83C\uDF10общей папке доступны всем, в \uD83D\uDCE5личной - только тебе.";

    public StartCommand(MessageSenderService messageSender) {
        this.messageSender = messageSender;
    }

    @Override
    public String commandText() {
        return "/start";
    }

    @Override
    public void execute(Update update) {
        messageSender.sendText(update, startText, false);
    }
}