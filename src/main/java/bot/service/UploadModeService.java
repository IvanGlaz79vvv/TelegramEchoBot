package bot.service;

import bot.command.FolderTypeCommand;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class UploadModeService {
    private final Map<Long, FolderTypeCommand> mode = new ConcurrentHashMap<>();

    public FolderTypeCommand get(Long chatId) {
        return mode.getOrDefault(chatId, FolderTypeCommand.PUBLIC); // по умолчанию — общая: клавиатура при /start показывает «Грузить в: общая»
    }

    public void set(Long chatId, FolderTypeCommand type) {
        mode.put(chatId, type);
    }

    public FolderTypeCommand toggle(Long chatId) {
        FolderTypeCommand next = (get(chatId) == FolderTypeCommand.MY) ? FolderTypeCommand.PUBLIC : FolderTypeCommand.MY;
        mode.put(chatId, next);
        return next;
    }
}
