package bot.command;

import bot.keyboard.KeyboardFactory;
import bot.service.FileStorage;
import bot.service.MessageSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.objects.Update;

import java.util.HashMap;
import java.util.List;
import java.util.Map;


public class BotCommands {
    private static final Logger log = LoggerFactory.getLogger(BotCommands.class);
    private final MessageSender messageSender;
    private final Map<String, Command> commandHandlers = new HashMap<>();

    public BotCommands(MessageSender messageSender, FileStorage fileStorage, KeyboardFactory keyboardFactory) {
        this.messageSender = messageSender;
        registerCommands(fileStorage, keyboardFactory);
    }

    // Список надписей для кнопок (в том порядке, как хотим видеть)
    public static final List<String> STATIC_LABELS = List.of(
            "\uD83C\uDFACДомой",
            "\uD83D\uDCC2Общая папка",
            "\uD83D\uDC64Моя папка",
            "❓Помощь"
    );

    // Карта: текст кнопки -> реальная команда
    public static final Map<String, String> LABEL_TO_COMMAND = Map.ofEntries(
            Map.entry("\uD83C\uDFACДомой", "/start"),
            Map.entry("\uD83D\uDCC2Общая папка", "/public"),
            Map.entry("\uD83D\uDC64Моя папка", "/myfolder"),
            Map.entry("❓Помощь", "/help")
    );

    private void registerCommands(FileStorage fileStorage, KeyboardFactory keyboardFactory) {
        List<Class<? extends Command>> classes = List.of(
                StartCommand.class,
                HelpCommand.class
                // сюда потом добавишь другие простые команды, когда будут
        );

        commandHandlers.put("/public", new FolderCommand("/public", FolderType.PUBLIC, fileStorage, messageSender,keyboardFactory));
        commandHandlers.put("/myfolder", new FolderCommand("/myfolder", FolderType.MY, fileStorage, messageSender,keyboardFactory));

        for (Class<? extends Command> clazz : classes) {
            Command cmd = createCommandInstance(clazz);
            if (cmd != null) {
                commandHandlers.put(cmd.commandText(), cmd);
                log.info("Зарегистрирована команда: {}", cmd.commandText());
            }
        }
    }

    // Выносим логику создания в отдельный метод, чтобы не было каши в цикле
    private Command createCommandInstance(Class<? extends Command> clazz) {
        try {
            return clazz.getConstructor(MessageSender.class).newInstance(messageSender);
        } catch (ReflectiveOperationException e) {
            log.error("Не удалось создать команду {}", clazz.getSimpleName(), e);
            throw new RuntimeException("Ошибка создания команды " + clazz.getSimpleName(), e);
        }
    }

    public void dispatch(String commandText, Update update) {
        Command command = commandHandlers.get(commandText);

        if (command != null) {
            command.execute(update);
        } else {
            log.warn("Команда не найдена: {}", commandText);
        }
    }
}
