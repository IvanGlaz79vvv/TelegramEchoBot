package bot.command;

import bot.keyboard.KeyboardFactory;
import lombok.Data;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


public class BotCommands {
    private static final Logger log = LoggerFactory.getLogger(BotCommands.class);
    // Список надписей для кнопок (в том порядке, как хотим видеть)
    public static final List<String> STATIC_LABELS = List.of(
            "Старт",
            "Общая папка",
            "Моя папка",
            "Помощь"
            );

    // Карта: текст кнопки -> реальная команда
    public static final Map<String, String> LABEL_TO_COMMAND = Map.ofEntries(
            Map.entry("Старт", "/start"),
            Map.entry("Общая папка", "/public"),
            Map.entry("Моя папка", "/myfolder"),
            Map.entry("Помощь", "/help")
            );


    /*public void loadPhotoButtons() {
        for (String fileName : photoRepository.getPaths_id().keySet()) {
            addPhotoButton(fileName);
        }
    }

    public void addPhotoButton(String fileName) {
        String label = fileName.replaceAll("\\.[^.]+$", "");
        BUTTONS.addFirst(new KeyboardFactory.Button(label, "/" + label));
    }*/
}
