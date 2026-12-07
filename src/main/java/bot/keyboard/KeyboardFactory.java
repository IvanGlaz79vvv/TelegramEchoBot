package bot.keyboard;

import bot.command.BotCommands;
import bot.command.FolderType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;

import java.util.ArrayList;
import java.util.List;

public class KeyboardFactory {
    private static final Logger log = LoggerFactory.getLogger(KeyboardFactory.class);

    // главный экран: только статический ряд
    public ReplyKeyboardMarkup makeKeyboard(FolderType mode) {
        return build(List.of(), mode);
    }

    // экран папки: фото-кнопки над статическим рядом
    public ReplyKeyboardMarkup folderKeyboard(List<String> photoNames) {
        return build(photoNames, null);
    }

    private ReplyKeyboardMarkup build(List<String> photoNames,FolderType uploadMode) {
        var rows = new ArrayList<KeyboardRow>();

        for (int i = 0; i < photoNames.size(); i += 3) {
            KeyboardRow row = new KeyboardRow();
            row.add(photoNames.get(i));
            if (i + 1 < photoNames.size()) row.add(photoNames.get(i + 1));
            if (i + 2 < photoNames.size()) row.add(photoNames.get(i + 2));
            rows.add(row);
        }

        if (uploadMode != null) {
            KeyboardRow modeRow = new KeyboardRow();
            modeRow.add(uploadMode == FolderType.MY
                    ? "📥 Грузить в: личная"
                    : "🌐 Грузить в: общая");
            rows.add(modeRow);
        }


        // нижний статический ряд — всегда последний, на всех экранах
        KeyboardRow bottom = new KeyboardRow();
        BotCommands.STATIC_LABELS.forEach(bottom::add);
        rows.add(bottom);

        ReplyKeyboardMarkup markup = new ReplyKeyboardMarkup(rows);
        markup.setResizeKeyboard(true);
        log.info("Клавиатура: {} рядов", rows.size());
        return markup;
    }
}
