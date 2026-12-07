package bot.util;

import org.telegram.telegrambots.meta.api.objects.Update;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public record MessageInfo(
        String text,
        long chatId,
        String firstName,
        String localDate,
        String time
) {
    public static MessageInfo of(Update update) {
        var msg = update.getMessage();
        var chat = msg.getChat();
        return new MessageInfo(
                msg.hasText() ? msg.getText() : null,
//                String.valueOf(msg.getChatId()),
                msg.getChatId(),
                chat.getFirstName() != null ? chat.getFirstName() : "Неизвестно",
                java.time.LocalDate.now().toString(),
                LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))
        );
    }
}
