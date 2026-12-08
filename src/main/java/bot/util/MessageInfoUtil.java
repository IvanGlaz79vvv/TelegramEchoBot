package bot.util;

import org.telegram.telegrambots.meta.api.objects.Update;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public record MessageInfoUtil(
        String text,
        long chatId,
        String firstName,
        String localDate,
        String time
) {
    public static MessageInfoUtil of(Update update) {
        var msg = update.getMessage();
        var chat = msg.getChat();
        return new MessageInfoUtil(
                msg.hasText() ? msg.getText() : null,
                msg.getChatId(),
                chat.getFirstName() != null ? chat.getFirstName() : "Неизвестно",
                java.time.LocalDate.now().toString(),
                LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))
        );
    }
}
