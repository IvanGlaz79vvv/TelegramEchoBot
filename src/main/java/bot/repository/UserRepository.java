package bot.repository;

import bot.model.User;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class UserRepository {
    private Map<Long, User> users = new HashMap<>(); //chatId->firstName

    public Map<Long, User> getUsers() {
        return users;
    }

    public Long getChatId(Long chatId) {
        long userChatId = users.get(chatId).chatId();
        return userChatId;
    }

    public User getOrCreate(Long chatId, String firstName) {
        return users.computeIfAbsent(chatId,
                id -> new User(id, firstName, List.of()));
    }
}
