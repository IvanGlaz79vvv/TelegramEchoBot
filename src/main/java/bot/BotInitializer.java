package bot;

import bot.config.Config;
import bot.config.ConfigReaderProperties;
import bot.keyboard.KeyboardFactory;
import bot.service.*;
import bot.web.WebServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.io.IOException;

public class BotInitializer {
    private static final Logger log = LoggerFactory.getLogger(BotInitializer.class);
    private final Config config;
    private final TelegramClient telegramClient;
    private final MessageSenderService messageSender;
    private final KeyboardFactory keyboardFactory;
    private final FileStorageService fileStorageService;
    private final FileRegistryService fileRegistryService;
    private final PhotoHandlerService photoHandler;
    private final UploadModeService uploadModeService;
    private final WebServer webServer;
    private final FtpStorageService ftpStorageService;

    public BotInitializer() {
        var configReader = new ConfigReaderProperties();
        this.config = configReader.read();
        this.telegramClient = new OkHttpTelegramClient(config.botApiToken());
        this.uploadModeService = new UploadModeService();
        this.keyboardFactory = new KeyboardFactory(uploadModeService);
        this.fileStorageService = config.useFtp()
                ? new FtpStorageService(config)
                : new LocalStorageService(config);
//        this.galleryUrl = config.galleryUrl();
        this.messageSender = new MessageSenderService(telegramClient, keyboardFactory, uploadModeService, config.galleryUrl());
        this.fileRegistryService = new FileRegistryService("Data/file_registry.json");
        this.photoHandler = new PhotoHandlerService(messageSender, fileStorageService, fileRegistryService, uploadModeService, keyboardFactory);
        this.webServer = new WebServer(fileStorageService, fileRegistryService, telegramClient, config.botApiToken(), config.webport());
        this.ftpStorageService = new FtpStorageService(config);
    }

    public void start() {
        log.info("Запуск");

        try {
            webServer.start();
            log.info("Веб-интерфейс поднят на порту {}", config.webport());
        } catch (IOException e) {
            log.error("Не удалось запустить веб-интерфейс", e);
        }

        var botsApplication = new TelegramBotsLongPollingApplication();

        try {
            botsApplication.registerBot(config.botApiToken(),
                    new EchoBot(messageSender, photoHandler, uploadModeService));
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
