package bot.command;

import bot.keyboard.KeyboardFactory;
import bot.service.FileStorageService;
import bot.service.MessageSenderService;
import bot.service.UploadModeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.objects.Update;

import java.util.HashMap;
import java.util.List;
import java.util.Map;


public class BotCommands {
    private static final Logger log = LoggerFactory.getLogger(BotCommands.class);
    private final MessageSenderService messageSender;
    private final Map<String, Command> commandHandlers = new HashMap<>();
    private final UploadModeService uploadModeService;

    public BotCommands(MessageSenderService messageSender, FileStorageService fileStorage, KeyboardFactory keyboardFactory, UploadModeService uploadModeService) {
        this.messageSender = messageSender;
        this.uploadModeService = uploadModeService;
        registerCommands(fileStorage, keyboardFactory, uploadModeService);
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

    private void registerCommands(FileStorageService fileStorage, KeyboardFactory keyboardFactory, UploadModeService uploadModeService) {
        List<Class<? extends Command>> classes = List.of(
                StartCommand.class,
                HelpCommand.class
                // сюда потом добавишь другие простые команды, когда будут
        );

        commandHandlers.put("/public", new FolderCommand("/public", FolderTypeCommand.PUBLIC, fileStorage, messageSender, keyboardFactory, uploadModeService));
        commandHandlers.put("/myfolder", new FolderCommand("/switch-mine", FolderTypeCommand.MY, fileStorage, messageSender, keyboardFactory, uploadModeService));
        commandHandlers.put("delete_file", new DeleteFileCallbackCommand(fileStorage, messageSender, keyboardFactory, uploadModeService));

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
            return clazz.getConstructor(MessageSenderService.class).newInstance(messageSender);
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
