package bot.keyboard;

import bot.command.BotCommands;
import bot.command.FolderTypeCommand;
import bot.service.UploadModeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardRow;


import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class KeyboardFactory {
    private static final Logger log = LoggerFactory.getLogger(KeyboardFactory.class);
    private final UploadModeService uploadMode;

    public KeyboardFactory(UploadModeService uploadMode) {
        this.uploadMode = uploadMode;
    }

    /** Инлайн-клавиатура с кнопкой удаления под фото */
    public static InlineKeyboardMarkup deleteKeyboard(String folder, String fileName) {
        // P = общая папка, M = личная (полный путь восстановит DeleteFileCallback)
        String folderFlag = (folder == null || folder.isEmpty()) ? "P" : "M";
        String callbackData = "del|" + folderFlag + "|" + fileName;

        // лимит Telegram на callback_data — 64 байта
        if (callbackData.getBytes(StandardCharsets.UTF_8).length > 64) {
            log.warn("Имя '{}' слишком длинное для callback, кнопка удаления не показывается", fileName);
            return null;
        }

        InlineKeyboardButton button = InlineKeyboardButton.builder()
                .text("🗑 Удалить")
                .callbackData(callbackData)
                .build();
        InlineKeyboardRow row = new InlineKeyboardRow(List.of(button));
        return new InlineKeyboardMarkup(List.of(row));
    }


    /** Только файлы: у файлов есть расширение (точка), папки вида "ID_Имя" и "public" — нет */
    public static List<String> filesOnly(List<String> items) {
        if (items == null) {
            return List.of();
        }
        return items.stream()
                .filter(n -> n != null && n.contains("."))
                .collect(Collectors.toList());
    }

    /** Базовая клавиатура меню: без фото-кнопок, с рядом режима загрузки */
    public ReplyKeyboardMarkup makeKeyboard(FolderTypeCommand uploadMode) {
        return build(List.of(), uploadMode);
    }

    /** Экран папки: фото-кнопки + ряд режима загрузки */
    public ReplyKeyboardMarkup folderKeyboard(FolderTypeCommand uploadMode, String folder, List<String> photoNames) {
        return build(photoNames, uploadMode);
    }

    private ReplyKeyboardMarkup build(List<String> photoNames, FolderTypeCommand uploadMode) {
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
            modeRow.add(uploadMode == FolderTypeCommand.MY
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
