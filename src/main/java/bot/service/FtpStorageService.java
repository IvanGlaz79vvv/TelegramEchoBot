package bot.service;

import bot.config.Config;
import bot.model.UserModel;
import bot.util.FolderResolverUtil;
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

public class FtpStorageService implements FileStorageService {
    private static final Logger log = LoggerFactory.getLogger(FtpStorageService.class);

    private final Config config;
    private final FolderResolverUtil folderResolver;

    private FTPClient ftp;   // одно живое соединение на всех

    public FtpStorageService(Config config) {
        this.config = config;
        this.folderResolver = new FolderResolverUtil(config);
    }

    /** Возвращает живое соединение: если сессия отвалилась — переподключается.
     *  synchronized: FTPClient не потокобезопасен, а пользователи пишут одновременно. */
    private synchronized FTPClient client() throws IOException {
        if (ftp != null && ftp.isConnected()) {
            try {
                if (ftp.sendNoOp() && FTPReply.isPositiveCompletion(ftp.getReplyCode())) {
                    return ftp;   // сессия жива — используем её
                }
            } catch (IOException e) {
                log.info("FTP: сессия отвалилась, переподключаюсь");
            }
            try {
                ftp.disconnect();
            } catch (IOException ignored) {
            }
        }
        ftp = new FTPClient();
        ftp.setControlEncoding(config.controlEncoding());
        log.info("FTP: подключаюсь к {}", config.host());
        ftp.connect(config.host());
        int reply = ftp.getReplyCode();
        if (!FTPReply.isPositiveCompletion(reply)) {
            log.error("FTP: подключение отклонено, код {}", reply);
            throw new IOException("FTP: подключение отклонено, код " + reply);
        }
        if (!ftp.login(config.user(), config.password())) {
            log.error("FTP: логин не прошёл, код {}", ftp.getReplyCode());
            throw new IOException("FTP: логин не прошёл, код " + ftp.getReplyCode());
        }
        log.info("FTP: домашний каталог {}", ftp.printWorkingDirectory());
        ftp.enterLocalPassiveMode();
        ftp.setFileType(FTP.BINARY_FILE_TYPE);
        return ftp;
    }

    @Override
    public List<String> upload(String filePath, String folder, String fileName) {
        String dir = subDir(folder);
        List<String> saved = new ArrayList<>();
        try {
            FTPClient ftp = client();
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
        } catch (IOException e) {
            log.error("FTP: ошибка передачи", e);
        }
        return saved;
    }

    @Override
    public List<String> list(String folder) {
        String dir = subDir(folder);
        List<String> names = new ArrayList<>();
        try {
            FTPClient ftp = client();
            String remoteDir = config.remoteDir() + dir;
            log.info("FTP: листинг '{}'", remoteDir);

            String[] listing = ftp.listNames(remoteDir);
            if (listing != null) {
                for (String full : listing) {
                    int slash = full.lastIndexOf('/');
                    names.add(slash >= 0 ? full.substring(slash + 1) : full);
                }
            }
        } catch (IOException e) {
            log.error("FTP: ошибка листинга", e);
        }
        return names;
    }

    @Override
    public Path download(String folder, String fileName) {
        String dir = subDir(folder);
        try {
            FTPClient ftp = client();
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
            return temp;
        } catch (IOException e) {
            log.error("FTP: ошибка скачивания", e);
            return null;
        }
    }

    @Override
    public boolean delete(String folder, String fileName) {
        String dir = subDir(folder);
        try {
            FTPClient ftp = client();
            boolean done = ftp.deleteFile(config.remoteDir() + dir + fileName);
            log.info("FTP: deleteFile={}, код={}", done, ftp.getReplyCode());
            return done;
        } catch (IOException e) {
            log.error("FTP: ошибка удаления", e);
            return false;
        }
    }

    @Override
    public String userFolder(UserModel user) {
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

    /** Подпапка внутри remoteDir: пустая строка — общая папка из конфига, иначе — личная папка юзера */
    private String subDir(String folder) {
        if (folder == null || folder.isEmpty()) {
            return normalize(config.publicFolder()) + "/";
        }
        return normalize(folder) + "/";
    }

    /** Слэши в нужную сторону, без ведущего слэша — remoteDir уже заканчивается на '/' */
    private String normalize(String s) {
        return s.replace('\\', '/').replaceAll("^/+", "");
    }
}
