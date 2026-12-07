package bot.service;

import bot.command.FolderType;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class UploadModeService {
    private final Map<Long, FolderType> mode = new ConcurrentHashMap<>();

    public FolderType get(Long chatId) {
        return mode.getOrDefault(chatId, FolderType.MY); // по умолчанию — личная
    }

    public void set(Long chatId, FolderType type) {
        mode.put(chatId, type);
    }

    public FolderType toggle(Long chatId) {
        FolderType next = (get(chatId) == FolderType.MY) ? FolderType.PUBLIC : FolderType.MY;
        mode.put(chatId, next);
        return next;
    }
}
