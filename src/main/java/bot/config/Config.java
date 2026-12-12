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
                     String myId,
                     int webport,
                     String galleryUrl) {

    private static final Logger log = LoggerFactory.getLogger(Config.class);

    public Config {
        require(botApiToken, "botApiToken");
        require(PHOTO_DIR, "PHOTO_DIR");
        require(PUBLIC, "PUBLIC");
        require(galleryUrl,  "galleryUrl");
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

    }

    private static void require(Object value, String name) {
        if (value == null || (value instanceof String s && s.isEmpty())) {
            throw new IllegalArgumentException("Не задан обязательный параметр: " + name);
        }
    }
}