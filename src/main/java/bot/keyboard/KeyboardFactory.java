package bot.keyboard;

import bot.command.BotCommands;
import bot.command.FolderTypeCommand;
import bot.service.UploadModeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class KeyboardFactory {
    private static final Logger log = LoggerFactory.getLogger(KeyboardFactory.class);
    private final UploadModeService uploadMode;

    public KeyboardFactory(UploadModeService uploadMode) {
        this.uploadMode = uploadMode;
    }

    /** Только файлы: у файлов есть расширение (точка), папки вида "ID_Имя" и "public" — нет.
     *  Используется PhotoHandlerService для уникальности имён, пригодится веб-слою. */
    public static List<String> filesOnly(List<String> items) {
        if (items == null) {
            return List.of();
        }
        return items.stream()
                .filter(n -> n != null && n.contains("."))
                .collect(Collectors.toList());
    }

    /** Клавиатура меню: ряд режима загрузки + нижний статический ряд */
    public ReplyKeyboardMarkup makeKeyboard(FolderTypeCommand uploadMode) {
        var rows = new ArrayList<KeyboardRow>();

        if (uploadMode != null) {
            KeyboardRow modeRow = new KeyboardRow();
            modeRow.add(uploadMode == FolderTypeCommand.MY
                    ? "📥 Грузить в: личная"
                    : "🌐 Грузить в: общая");
            rows.add(modeRow);
        }

        KeyboardRow bottom = new KeyboardRow();
        BotCommands.STATIC_LABELS.forEach(bottom::add);
        rows.add(bottom);

        ReplyKeyboardMarkup markup = new ReplyKeyboardMarkup(rows);
        markup.setResizeKeyboard(true);
        log.info("Клавиатура: {} рядов", rows.size());
        return markup;
    }
}
