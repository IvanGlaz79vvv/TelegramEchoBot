package bot;

import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;

public class EchoBot implements LongPollingSingleThreadUpdateConsumer {

    private static final PrintWriter out = new PrintWriter(new OutputStreamWriter(System.out, StandardCharsets.UTF_8));

    private final TelegramClient telegramClient;

    public EchoBot(TelegramClient telegramClient) {
        this.telegramClient = telegramClient;
    }

    @Override
    public void consume(Update update) {
        if (!update.hasMessage() || !update.getMessage().hasText()) {
            /*System.out.println("В сообщении пользователя нет текста!");
            return;*/
            out.println("В сообщении пользователя нет текста!");
            out.flush(); // Важно: сбрасываем буфер, чтобы текст появился сразу
        }

        Long chatId = update.getMessage().getChatId();
        String text = update.getMessage().getText();

        SendMessage sendMessage = SendMessage.builder()
                .chatId(chatId)
                .text(text)
                .build();

        try {
            // Execute it
            telegramClient.execute(sendMessage);
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }


        /*System.out.println(update.getMessage().getText());*/
//        out.println(text);
//        out.flush(); // Обязательно: без этого текст может не появиться в консоли
    }
}
