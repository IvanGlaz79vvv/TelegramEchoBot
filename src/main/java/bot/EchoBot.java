package bot;

import bot.command.BotCommands;
import bot.command.CommandDispatcher;
import bot.keyboard.KeyboardFactory;
import bot.model.User;
import bot.service.MessageSender;
import bot.util.MessageInfo;
import lombok.Data;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.objects.Document;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.photo.PhotoSize;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

//TODO Сделать Всё что связано с безопасностью и логами.
//TODO Сделать один класс-реестр: «реестр файлов: fileIds + folders», «add регистрирует команду сам», «BUTTON_COMMANDS удалить»
//TODO При запуске бота юзер видит только общие файлы, а должен видеть общие + из своей папки
//TODO У каждого пользователя при старте должны появляться кнопки общих фото и кнопка личной папки.

//TODO Сейчас если имена совпадают, то файл перезаписывается поверх старого и появляется новая кнопка с таким же именем. Надо исправить, чтобы кнопки не дублировались и выскакивало предупреждение о дублировании файлов.

//TODO Сделать вложенные папки с навигацией по ним на клавиатуре.
//ToDo Запасная отправка фото — если file_id не сработал, отправляем с диска и обновляем id
//TODO Добавить возможность менять имя файла через бота
//TODO Добавить возможность загружать видео
//TODO Сохранять каждого пользователя в свою папку
//TODO Возможность выбора доступа остальным пользователям к личной папке пользователя.
//TODO Сделать кнопку создания папки на ftp

@Data
public class EchoBot implements LongPollingSingleThreadUpdateConsumer {
    Logger log = LoggerFactory.getLogger(EchoBot.class);
    private final MessageSender messageSender;
    private final KeyboardFactory keyboardFactory;
    private final CommandDispatcher commandDispatcher;


    EchoBot(MessageSender messageSender, KeyboardFactory keyboardFactory) {
        this.messageSender = messageSender;
        this.keyboardFactory = keyboardFactory;
        this.commandDispatcher = new CommandDispatcher(messageSender,keyboardFactory);
    }

    @Override
    public void consume(Update update) {
        if(update.hasMessage()) {
            MessageInfo messageInfo = MessageInfo.of(update);
            try {
                /** Шаг 1.1  Проверка: фото */
                if (update.getMessage().hasPhoto()) {
                    /** PhotoSize — список размеров одного фото; самый качественный — последний в списке*/
                    List<PhotoSize> photos = update.getMessage().getPhoto();
                    PhotoSize photo = photos.get(photos.size() - 1);
                    String fileId = photo.getFileId();

                    /** Имя: подпись, если есть, иначе дата получения*/
                    String name;
                    String caption = sanitizeFileName(update.getMessage().getCaption()); //прогоняем через санитайзер
                    if (caption != null) {
                        name = caption + ".jpg";
                    } else {
                        name = LocalDateTime.now()
                                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + ".jpg";
                    }

                    log.info("{}\t{}\t{}\t{}\tПолучено фото, fileId: {}, имя: {}",
                            messageInfo.localDate(),
                            messageInfo.time(),
                            messageInfo.chatId(),
                            messageInfo.firstName(),
                            fileId,
                            name
                    );

                    /** Сохранение: скачали из Telegram → положили в личную папку юзера */
                    User user = new User(messageInfo.chatId(), messageInfo.firstName(), List.of());
                    messageSender.savePhoto(user, fileId, name);

                    return;
                }


                /** Шаг 1.2  Проверка: документ */
                if (update.getMessage().hasDocument()) {
                    Document doc = update.getMessage().getDocument();
                    String fileId = doc.getFileId();

                    /** вытащим расширение из оригинального имени */
                    String originalName = doc.getFileName();
                    String extension = "";
                    if (originalName != null && originalName.contains(".")) {
                        extension = originalName.substring(originalName.lastIndexOf('.'));
                    }

                    // НОВОЕ: имя из подписи, если она есть, иначе оригинальное
                    String name;
                    String caption = sanitizeFileName(update.getMessage().getCaption());
                    if (caption != null) {
                        name = caption + extension;
                        log.info("Использую имя из подписи: {}", name);
                    } else {
                        name = originalName;
                        log.info("Подписи нет, оставляю имя файла: {}", name);
                    }

                    log.info("{}\t{}\t{}\t{}\t{}",
                            messageInfo.localDate(), messageInfo.time(),
                            messageInfo.chatId(), messageInfo.firstName(),
                            "Получен документ, fileId: " + fileId + ", имя: " + name);

                    /** Сохранение: та же цепочка, что для фото */
                    User user = new User(messageInfo.chatId(), messageInfo.firstName(), List.of());
                    messageSender.savePhoto(user, fileId, name);

                    return;
                }

                if (!update.getMessage().hasText()) {
                    log.warn("В сообщении пользователя нет текста!");
                    return;
                }

                var msg = update.getMessage();
                String text = msg.getText();
                log.info("Текст сообщения: '{}'", text); // 1. дошёл ли текст

                if (BotCommands.LABEL_TO_COMMAND.containsKey(text)) {
                    String realCommand = BotCommands.LABEL_TO_COMMAND.get(text);
                    log.info("Найдена кнопка '{}', команда: {}", text, realCommand); // 2. нашлась ли пара
                    commandDispatcher.dispatch(realCommand, update);
                    return;
                }

                if (text.startsWith("/")) {
                    commandDispatcher.dispatch(text, update);
                    return;
                }


                messageSender.sendText(msg.getChatId(), "Эхо: " + text, true);
            } catch (Exception e) {
                log.error("Ошибка обработки update", e); // 3. если тихо падало — теперь увидим
            }
        }else{
            log.warn("Получен апдейт без сообщения!");
            return;
        }
    }

    /**
     * Метод очистки подписи — возвращает безопасное имя или null, если подписи нет
     */
    private String sanitizeFileName(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        cleaned = cleaned.replaceAll("[\\\\/:*?\"<>|]", "_");
        if (cleaned.length() > 50) {
            cleaned = cleaned.substring(0, 50);
        }
        return cleaned;
    }
}
