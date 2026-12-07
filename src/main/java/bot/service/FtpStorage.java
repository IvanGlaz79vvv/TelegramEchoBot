package bot.service;

import bot.config.Config;
import bot.model.BotUser;
import bot.util.FolderResolver;
import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPReply;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class FtpStorage implements FileStorage {
    private static final Logger log = LoggerFactory.getLogger(FtpStorage.class);

    private final Config config;
    private final FolderResolver folderResolver;

    public FtpStorage(Config config) {
        this.config = config;
        this.folderResolver = new FolderResolver(config);
    }

    @Override
    public List<String> upload(String filePath, String folder, String fileName) {
        List<String> saved = new ArrayList<>();
        FTPClient ftp = new FTPClient();

        ftp.setControlEncoding(config.controlEncoding());
        try {
            log.info("FTP: подключаюсь к {}", config.host());
            ftp.connect(config.host());
            int reply = ftp.getReplyCode();
            if (!FTPReply.isPositiveCompletion(reply)) {
                log.error("FTP: подключение отклонено, код {}", reply);
                return saved;
            }
            if (!ftp.login(config.user(), config.password())) {
                log.error("FTP: логин не прошёл, код {}", ftp.getReplyCode());
                return saved;
            }

            log.info("FTP: домашний каталог {}", ftp.printWorkingDirectory());

            ftp.enterLocalPassiveMode();
            ftp.setFileType(FTP.BINARY_FILE_TYPE);

            String dir = (folder == null || folder.isEmpty()) ? "" : folder + "/";
            String remoteDir = config.remoteDir() + dir;
            String remotePath = remoteDir + fileName;
            log.info("FTP: сохраняю '{}' в '{}'", fileName, remotePath);

            ensureRemoteDir(ftp, remoteDir);

            try (InputStream in = Files.newInputStream(Path.of(filePath))) {
                boolean done = ftp.storeFile(remotePath, in);
                log.info("FTP: storeFile={}, код={}, ответ: {}",
                        done, ftp.getReplyCode(), ftp.getReplyString());
                if (done) {
                    saved.add(fileName);
                }
            }

            ftp.logout();
        } catch (IOException e) {
            log.error("FTP: ошибка передачи", e);
        } finally {
            try {
                ftp.disconnect();
            } catch (IOException ignored) {
            }
        }
        return saved;
    }

    @Override
    public List<String> list(String folder) {
        List<String> names = new ArrayList<>();
        FTPClient ftp = new FTPClient();

        ftp.setControlEncoding(config.controlEncoding());
        try {
            ftp.connect(config.host());
            if (!FTPReply.isPositiveCompletion(ftp.getReplyCode()) || !ftp.login(config.user(), config.password())) {
                log.error("FTP: не удалось подключиться для листинга, код {}", ftp.getReplyCode());
                return names;
            }
            ftp.enterLocalPassiveMode();

            String dir = (folder == null || folder.isEmpty()) ? "" : folder + "/";
            String remoteDir = config.remoteDir() + dir;
            log.info("FTP: листинг '{}'", remoteDir);

            String[] listing = ftp.listNames(remoteDir);
            if (listing != null) {
                for (String full : listing) {
                    int slash = full.lastIndexOf('/');
                    names.add(slash >= 0 ? full.substring(slash + 1) : full);
                }
            }
            ftp.logout();
        } catch (IOException e) {
            log.error("FTP: ошибка листинга", e);
        } finally {
            try {
                ftp.disconnect();
            } catch (IOException ignored) {
            }
        }
        return names;
    }

    @Override
    public Path download(String folder, String fileName) {
        FTPClient ftp = new FTPClient();
        ftp.setControlEncoding(config.controlEncoding());
        try {
            ftp.connect(config.host());
            if (!FTPReply.isPositiveCompletion(ftp.getReplyCode()) || !ftp.login(config.user(), config.password())) {
                log.error("FTP: не удалось подключиться для скачивания, код {}", ftp.getReplyCode());
                return null;
            }
            ftp.enterLocalPassiveMode();
            ftp.setFileType(FTP.BINARY_FILE_TYPE);

            String dir = (folder == null || folder.isEmpty()) ? "" : folder + "/";
            String remotePath = config.remoteDir() + dir + fileName;
            log.info("FTP: скачиваю '{}'", remotePath);

            Path temp = Files.createTempFile("tg_", "_" + fileName);
            try (OutputStream out = Files.newOutputStream(temp)) {
                boolean done = ftp.retrieveFile(remotePath, out);
                log.info("FTP: retrieveFile={}, код={}", done, ftp.getReplyCode());
                if (!done) {
                    Files.deleteIfExists(temp);
                    return null;
                }
            }
            ftp.logout();
            return temp;
        } catch (IOException e) {
            log.error("FTP: ошибка скачивания", e);
            return null;
        } finally {
            try {
                ftp.disconnect();
            } catch (IOException ignored) {
            }
        }
    }

    @Override
    public boolean delete(String folder, String fileName) {
        FTPClient ftp = new FTPClient();
        ftp.setControlEncoding(config.controlEncoding());
        try {
            ftp.connect(config.host());
            if (!FTPReply.isPositiveCompletion(ftp.getReplyCode()) || !ftp.login(config.user(), config.password())) {
                return false;
            }
            String dir = (folder == null || folder.isEmpty()) ? "" : folder + "/";
            boolean done = ftp.deleteFile(config.remoteDir() + dir + fileName);
            log.info("FTP: deleteFile={}, код={}", done, ftp.getReplyCode());
            ftp.logout();
            return done;
        } catch (IOException e) {
            log.error("FTP: ошибка удаления", e);
            return false;
        } finally {
            try {
                ftp.disconnect();
            } catch (IOException ignored) {
            }
        }
    }

    @Override
    public String userFolder(BotUser user) {
        return folderResolver.userFolder(user);
    }

    /** Создаёт каталог на сервере по уровням: /usb1_1_1/TelegramLena/1226479095_Имя */
    private void ensureRemoteDir(FTPClient ftp, String path) throws IOException {
        StringBuilder current = new StringBuilder();
        for (String part : path.split("/")) {
            if (part.isEmpty()) {
                continue;
            }
            current.append('/').append(part);
            if (!ftp.changeWorkingDirectory(current.toString())) {
                if (ftp.makeDirectory(current.toString())) {
                    log.info("FTP: создан каталог {}", current);
                } else {
                    log.warn("FTP: не смог создать {}: код={}, ответ: {}",
                            current, ftp.getReplyCode(), ftp.getReplyString());
                }
                ftp.changeWorkingDirectory(current.toString());
            }
        }
    }
}
