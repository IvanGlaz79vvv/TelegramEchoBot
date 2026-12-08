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
                     Path PUBLIC,
                     String publicFolder,
                     boolean useFtp,
                     String myId) {

    private static final Logger log = LoggerFactory.getLogger(Config.class);

    public Config {
        require(botApiToken, "botApiToken");
        require(PHOTO_DIR, "PHOTO_DIR");
        require(PUBLIC, "PUBLIC");
        if (useFtp) {
            require(host, "host");
            require(user, "user");
            require(password, "password");
            require(remoteDir, "remoteDir");
            require(controlEncoding, "controlEncoding");
            require(publicFolder, "publicFolder");
        }

        log.info("Конфигурация загружена: PUBLIC={}, режим: {}, publicFolder={}",
                PUBLIC, useFtp ? "ftp" : "локальная папка", publicFolder);

        /*if (useFtp) {
            log.info("Конфигурация загружена: PUBLIC={}, режим: ftp, host={}", PUBLIC, host);
        } else {
            log.info("Конфигурация загружена: PUBLIC={}, режим: локальная папка", PUBLIC);
        }*/
    }

    private static void require(Object value, String name) {
        if (value == null || (value instanceof String s && s.isEmpty())) {
            throw new IllegalArgumentException("Не задан обязательный параметр: " + name);
        }
    }
}