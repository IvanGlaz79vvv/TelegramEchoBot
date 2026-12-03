package bot.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

public record Config(String botApiToken,
String host,
String user,
String password,
String remoteDir,
String controlEncoding,
Path PHOTO_DIR,
boolean useFtp,
String myId) {

    private static final Logger log = LoggerFactory.getLogger(Config.class);

    public Config {
        require(botApiToken, "botApiToken");
        require(PHOTO_DIR, "PHOTO_DIR");
        if (useFtp) {
            require(host, "host");
            require(user, "user");
            require(password, "password");
            require(remoteDir, "remoteDir");
            require(controlEncoding, "controlEncoding");
        }

        if (useFtp) {
            log.info("Конфигурация загружена: PHOTO_DIR={}, режим: ftp, host={}", PHOTO_DIR, host);
        } else {
            log.info("Конфигурация загружена: PHOTO_DIR={}, режим: локальная папка", PHOTO_DIR);
        }
    }

    private static void require(Object value, String name) {
        if (value == null || (value instanceof String s && s.isEmpty())) {
            throw new IllegalArgumentException("Не задан обязательный параметр: " + name);
        }
    }
}