package bot.repository;

import bot.service.MessageSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

public class BotCommands {
    private static final Logger log = LoggerFactory.getLogger(BotCommands.class);
    private static Map<String, String> commands = new HashMap<>();

    public BotCommands(MessageSender messageSender, Map<String, String> paths_id) {
        log.info("Запуск конструктора [BotCommands] ");
        for (String key : paths_id.keySet()) {
            String command = "/" + key.replaceAll("\\.[^.]+$", "");
            commands.put(command, paths_id.get(key));
        }

        for (String key : commands.keySet()) {
            log.info("BotCommands key: " + key + " value: " + commands.get(key));
        }

        commands.forEach((key, command) -> {
            System.out.println("\n[BotCommands  registerCommands() .getCommands]\t" + "key "+ key + " - " + "command " + command +"\n");
        });

        messageSender.sendAllPhotoById("1226479095", commands);
    }


    public static Map<String, String> getCommands() {
        return commands;
    }
}
