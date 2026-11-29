package bot.repository;

import java.util.List;

public record User(
        Long userId,
        String firstName,
        String lastSeen,
        List<String> completedLessons
) {
}
