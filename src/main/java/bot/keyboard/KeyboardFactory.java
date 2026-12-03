package bot.keyboard;

import bot.command.BotCommands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;

import java.util.ArrayList;

public class KeyboardFactory {
    private static final Logger log = LoggerFactory.getLogger(KeyboardFactory.class);

    public ReplyKeyboardMarkup makeKeyboard() {
        var rows = new ArrayList<KeyboardRow>();

        var labels = BotCommands.STATIC_LABELS;

        for (int i = 0; i < labels.size(); i += 4) {
            KeyboardRow row = new KeyboardRow();
            for (int j = 0; j < 4 && (i + j) < labels.size(); j++) {
                row.add(labels.get(i + j));
            }
            if (!row.isEmpty()) {
                rows.add(row);
            }
        }

        ReplyKeyboardMarkup markup = new ReplyKeyboardMarkup(rows);
        markup.setResizeKeyboard(true);
        log.info("Клавиатура: {} рядов", rows.size());
        return markup;
    }
}
