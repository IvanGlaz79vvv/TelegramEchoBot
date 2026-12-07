package bot.repository;

import bot.model.BotUser;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class UserRepository {
    private Map<Long, BotUser> users = new HashMap<>(); //chatId->firstName

    public Map<Long, BotUser> getUsers() {
        return users;
    }

    public Long getChatId(Long chatId) {
        long userChatId = users.get(chatId).chatId();
        return userChatId;
    }

    public BotUser getOrCreate(Long chatId, String firstName) {
        return users.computeIfAbsent(chatId,
                id -> new BotUser(id, firstName, List.of()));
    }
}
