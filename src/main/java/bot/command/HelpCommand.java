package bot.command;

import bot.service.MessageSender;
import org.telegram.telegrambots.meta.api.objects.Update;

public class HelpCommand implements Command {

    private final MessageSender messageSender;

    private final String startText = """
            Бот служит для загрузки файлов на домашний FTP.
            
             - Если фотографируете телефоном ВВЕДИТЕ ИМЯ ФАЙЛА в подписи.
             - После загрузки фото нажите любую кнопку на клавиатуре и появится новая кнопка фото под именем которое Вы ввели.
            """;

    public HelpCommand(MessageSender messageSender) {
        this.messageSender = messageSender;
    }

    @Override
    public String commandText() {
        return "/help";
    }

    @Override
    public void execute(Update update) {
        messageSender.sendText(update, startText, true);
    }
}

