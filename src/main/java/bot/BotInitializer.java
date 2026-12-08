package bot;

import bot.config.Config;
import bot.config.ConfigReaderProperties;
import bot.keyboard.KeyboardFactory;
import bot.service.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;


public class BotInitializer {
    private static final Logger log = LoggerFactory.getLogger(BotInitializer.class);
    private final Config config;
    private final TelegramClient telegramClient;
    private final MessageSenderService messageSender;
    private final KeyboardFactory keyboardFactory;
    private final FileStorageService fileStorage;
//    private final FileRegistry fileRegistry;
    private final PhotoHandlerService photoHandler;
    private final UploadModeService uploadModeService;


    public BotInitializer() {
        var configReader = new ConfigReaderProperties();
        this.config = configReader.read();
        this.telegramClient = new OkHttpTelegramClient(config.botApiToken());
        this.uploadModeService = new  UploadModeService();
        this.keyboardFactory = new KeyboardFactory(uploadModeService);
        this.fileStorage = config.useFtp()
                ? new FtpStorageService(config)
                : new LocalStorageService(config);
        this.messageSender = new MessageSenderService(telegramClient, keyboardFactory, uploadModeService);
//        this.fileRegistry = new FileRegistry();
        this.photoHandler = new PhotoHandlerService(messageSender, fileStorage, /*fileRegistry,*/ uploadModeService, keyboardFactory);
    }

    public void start() {
        log.info("Запуск");
        var botsApplication = new TelegramBotsLongPollingApplication();
        try {
            botsApplication.registerBot(config.botApiToken(), new EchoBot(messageSender, keyboardFactory, photoHandler, fileStorage, uploadModeService));
            log.info("Бот зарегистрирован в TelegramBotsLongPollingApplication");

            // Ключевой маркер: если этой строки нет — код не дошёл до сна (ошибка в registerBot)
            log.info("Входим в бесконечный сон (Thread.sleep). Бот теперь ждёт обновлений.");
            Thread.sleep(Long.MAX_VALUE);
        } catch (InterruptedException e) {
            log.error("Получен сигнал остановки (Ctrl+C / Stop). Начинаем корректное завершение...", e);
            Thread.currentThread().interrupt();
        } catch (TelegramApiException e) {
            log.error("Ошибка Telegram API при регистрации бота", e);
        } finally {
            log.info("Выполняем остановку приложения...");
            try {
                botsApplication.stop();
                log.info("TelegramBotsLongPollingApplication остановлен");
            } catch (Exception stopEx) {
                log.warn("Не удалось корректно остановить приложение", stopEx);
            }
        }
    }
}
