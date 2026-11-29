package bot.command;

import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendPhoto;
import org.telegram.telegrambots.meta.api.objects.InputFile;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.io.File;

public class Vlagaliche implements Command {

    public String commandText(){
        return "/vlagaliche";
    }

    private final String startText = "Непарный внутренний половой орган женщины.\s /vlagaliche";

    private final TelegramClient client;

    public Vlagaliche(TelegramClient client) {
        this.client = client;
    }

    @Override
    public void execute(Update update) {

        SendMessage sendMessage = SendMessage.builder()
                .chatId(update.getMessage().getChatId())
                .text("/vlagaliche")
                .build();

//            "C:\\Projects\\Skillbox\\Telegram\\TelegramEchoBot\\Photo\\pussy with eyes.png"
        SendPhoto sendPhoto = SendPhoto.builder()
                .chatId(update.getMessage().getChatId())
                .photo(new InputFile(new File("C:\\Projects\\Skillbox\\Telegram\\TelegramEchoBot\\Photo\\pussy with eyes.png")))
                /*.caption("Подпись к изображению")*/ // опционально
                .build();

        try {
//            client.execute(sendMessage);
            client.execute(sendPhoto);
        } catch (TelegramApiException e) {
            System.err.println("Не удалось отправить сообщение в ответ на команду /vlagaliche");
            e.printStackTrace();
        }
    }

}
