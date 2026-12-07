package bot.model;

import java.util.List;

public record BotUser(
        Long chatId,
        String firstName,
        List<String> completedLessons
) {
    public String folderName() {
        return chatId + "_" + firstName; // "1226479095_ГЛАЗ Иван"
    }
}
