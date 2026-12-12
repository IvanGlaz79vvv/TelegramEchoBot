package bot.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Properties;

public class ConfigReaderProperties implements ConfigReader {
    Logger log = LoggerFactory.getLogger(ConfigReaderProperties.class);

    @Override
    public Config read() {
        log.info("Запуск Config read()");

        String token = System.getenv("BOT_TOKEN");
        log.info("Токен из окружения: {}", token != null ? "получен" : "НЕ НАЙДЕН");

        Properties props = new Properties();
        try (InputStream is = ConfigReaderProperties.class.getResourceAsStream("/ftp.properties")) {
            if (is == null) {
                throw new IllegalStateException(
                        "Не найден ftp.properties в src/main/resources. " +
                                "Создайте файл по образцу ftp.properties.example.");
            }
            props.load(is);
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось прочитать ftp.properties: " + e.getMessage(), e);
        }

        String host = props.getProperty("ftp.host");
        String user = props.getProperty("ftp.user");
        String password = props.getProperty("ftp.password");
        String remoteDir = props.getProperty("ftp.remoteDir");
        String controlEncoding = props.getProperty("ftp.controlEncoding");
        String galleryUrl = props.getProperty("web.galleryUrl");

        // Порт веб-интерфейса; если не задан — 9090
        int webPort = Integer.parseInt(props.getProperty("web.port", "9090"));

        log.info("Отработал Config read()");

        // читаем ДО проверок, которые его используют
        boolean useFtp = Boolean.parseBoolean(props.getProperty("ftp.useFtp", "true"));

        String PHOTO_DIR = props.getProperty("ftp.PHOTO_DIR");
        if (PHOTO_DIR == null || PHOTO_DIR.isBlank()) {
            throw new IllegalStateException("Не задан ключ ftp.PHOTO_DIR в ftp.properties!");
        }
        String PUBLIC = props.getProperty("ftp.PUBLIC");
        if (PUBLIC == null || PUBLIC.isBlank()) {
            throw new IllegalStateException("Не задан ключ ftp.PUBLIC в ftp.properties!");
        }

        String publicFolder = props.getProperty("ftp.PUBLIC_FOLDER");
        if (useFtp && (publicFolder == null || publicFolder.isBlank())) {
            throw new IllegalStateException("Не задан ключ ftp.PUBLIC_FOLDER в ftp.properties!");
        }

        String myId = props.getProperty("ftp.myId");

        log.info("Отработал Config read()");

        return new Config(token, host, user, password, remoteDir, controlEncoding,
                Path.of(PHOTO_DIR), Path.of(PUBLIC), publicFolder, useFtp, myId, webPort, galleryUrl);
    }
}
