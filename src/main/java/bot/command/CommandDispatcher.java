package bot.command;

import bot.keyboard.KeyboardFactory;
import bot.service.MessageSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.objects.Update;

import java.lang.reflect.InvocationTargetException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CommandDispatcher {
    private static final Logger log = LoggerFactory.getLogger(CommandDispatcher.class);

    private final MessageSender messageSender;
    private final KeyboardFactory keyboardFactory;
    public final Map<String, Command> commandHandlers = new HashMap<>();

    public CommandDispatcher(MessageSender messageSender, KeyboardFactory keyboardFactory) {
        this.messageSender = messageSender;
        this.keyboardFactory = keyboardFactory;
        registerCommands();
    }

    private void registerCommands() {
        List<Class<? extends Command>> classes = List.of(
                StartCommand.class,
                HelpCommand.class
                // сюда потом добавишь другие простые команды, когда будут
        );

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
            // Сначала пробуем конструктор (MessageSender, KeyboardFactory)
            try {
                var ctor = clazz.getConstructor(MessageSender.class, bot.keyboard.KeyboardFactory.class);
                /** передаём реальную фабрику, а не null */
                return ctor.newInstance(messageSender);
            } catch (NoSuchMethodException ignored) {
                // Такого конструктора нет — пробуем (MessageSender)
                var ctor = clazz.getConstructor(MessageSender.class);
                return ctor.newInstance(messageSender);
            }
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException e) {
            log.error("Не удалось создать экземпляр команды {}", clazz.getSimpleName(), e);
            // Превращаем все проверенные исключения в RuntimeException, чтобы не тащить их наружу
            throw new RuntimeException("Ошибка создания команды " + clazz.getSimpleName(), e);
        } catch (NoSuchMethodException e) {
            log.error("У команды {} нет подходящего конструктора", clazz.getSimpleName(), e);
            throw new RuntimeException("Нет конструктора для команды " + clazz.getSimpleName(), e);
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
