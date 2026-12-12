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
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

public class FtpStorageService implements FileStorageService {
    private static final Logger log = LoggerFactory.getLogger(FtpStorageService.class);

    private final Config config;
    private final FolderResolverUtil folderResolver;
    private static final Path CACHE_DIR = Path.of("cache");
    private static final long CACHE_TTL_MS = 60 * 60 * 1000; // запасной режим, если FTP не поддерживает MDTM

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
    public synchronized List<String> upload(String filePath, String folder, String fileName) {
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
    public synchronized List<String> list(String folder) {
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
    public synchronized Path download(String folder, String fileName) {
        String dir = subDir(folder);
        Path cached = cachePath(dir, fileName);

        // --- 1. Есть копия в кэше — решаем, можно ли её отдать ---
        try {
            if (Files.exists(cached) && cacheUpToDate(dir, fileName, cached)) {
                log.info("FTP: отдаю из кэша '{}'", fileName);
                return cached;
            }
            Files.deleteIfExists(cached); // устарела — качаем свежую версию
        } catch (IOException e) {
            log.warn("FTP: кэш недоступен для '{}', качаю с сервера", fileName, e);
        }

        // --- 2. Качаем с FTP в temp, потом переносим в кэш ---
        Path temp = null;
        try {
            FTPClient ftp = client();
            String remotePath = config.remoteDir() + dir + fileName;
            log.info("FTP: скачиваю '{}'", remotePath);

            temp = tryRetrieve(ftp, remotePath, fileName);
            if (temp == null) {
                log.warn("FTP: '{}' не скачался, переподключаюсь и пробую ещё раз", remotePath);
                ftp.disconnect();
                ftp = client();
                temp = tryRetrieve(ftp, remotePath, fileName);
            }
            if (temp == null) {
                log.error("FTP: '{}' не скачался даже после повтора — отдаю 404", remotePath);
                return null;
            }

            Files.createDirectories(cached.getParent());
            Path ready = Files.move(temp, cached, StandardCopyOption.REPLACE_EXISTING);
            temp = null; // файл переехал в кэш — в finally чистить уже нечего

            // Штампуем копию временем самого FTP-сервера — сравнение в cacheUpToDate
            // не зависит от расхождения часов роутера и компа
            String remoteTime = ftp.getModificationTime(remotePath);
            long remoteModified = parseMdtm(remoteTime);
            if (remoteModified > 0) {
                Files.setLastModifiedTime(ready, FileTime.fromMillis(remoteModified));
            }
            return ready;
        } catch (IOException e) {
            log.error("FTP: ошибка скачивания '{}'", fileName, e);
            Path fallback = temp; // файл мог докачаться — отдаём его, а не 404
            temp = null;          // чтобы finally не удалил то, что отдаём
            return fallback;
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                }
            }
        }
    }

    /**
     * Свежа ли копия в кэше. Сначала точная проверка через MDTM FTP-сервера;
     * если сервер MDTM не поддерживает — запасной критерий TTL.
     * Вызывается из synchronized-метода, соединение общее — не disconnect-им его.
     */
    private boolean cacheUpToDate(String dir, String fileName, Path cached) throws IOException {
        long cachedModified = Files.getLastModifiedTime(cached).toMillis();
        try {
            FTPClient ftp = client();
            String remoteTime = ftp.getModificationTime(config.remoteDir() + dir + fileName);
            long remoteModified = parseMdtm(remoteTime);
            if (remoteModified > 0) {
                return remoteModified <= cachedModified;
            }
            // MDTM не поддержан или ответ не разобрался — падаем на TTL
        } catch (IOException e) {
            log.warn("FTP: не удалось проверить MDTM для '{}' — использую TTL", fileName, e);
        }
        return System.currentTimeMillis() - cachedModified < CACHE_TTL_MS;
    }

    /**
     * Разбор ответа MDTM: строка вида "20261211183045" (иногда с ".sss" на конце) → epoch millis.
     * Возвращает -1, если распознать не удалось.
     */
    private static long parseMdtm(String mdtm) {
        if (mdtm == null) return -1;
        int dot = mdtm.indexOf('.');
        if (dot > 0) mdtm = mdtm.substring(0, dot);
        if (mdtm.length() < 14) return -1;
        try {
            return LocalDateTime.parse(mdtm, DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                    .toEpochSecond(ZoneOffset.UTC) * 1000;
        } catch (DateTimeParseException e) {
            return -1;
        }
    }

    /** Путь файла в кэше: папки FTP-структуры отображаются в подпапки кэша. */
    private Path cachePath(String dir, String fileName) {
        String safe = normalize(dir).replace('/', '_');
        return CACHE_DIR.resolve(safe + fileName);
    }

    /** Одна попытка скачивания в temp-файл. Возвращает путь или null, если сервер отказал. */
    private Path tryRetrieve(FTPClient ftp, String remotePath, String fileName) {
        try {
            Path temp = Files.createTempFile("tg_", "_" + fileName);
            try (OutputStream out = Files.newOutputStream(temp)) {
                boolean done = ftp.retrieveFile(remotePath, out);
                log.info("FTP: retrieveFile={}, код={}", done, ftp.getReplyCode());
                if (done) {
                    return temp;
                }
                Files.deleteIfExists(temp);
                return null;
            }
        } catch (IOException e) {
            log.error("FTP: ошибка в tryRetrieve", e);
            return null;
        }
    }

    @Override
    public synchronized boolean delete(String folder, String fileName) {
        String dir = subDir(folder);
        try {
            FTPClient ftp = client();
            boolean done = ftp.deleteFile(config.remoteDir() + dir + fileName);
            log.info("FTP: deleteFile={}, код={}", done, ftp.getReplyCode());
            if (done) {
                try {
                    Files.deleteIfExists(cachePath(dir, fileName));   // выкидываем из кэша
                } catch (IOException e) {
                    log.warn("FTP: не удалось убрать из кэша {}", fileName);
                }
            }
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

    @Override
    public boolean isTemporary(Path file) {
        // файлы из кэша — постоянные, их удалять нельзя;
        // настоящие temp-файлы лежат где угодно, кроме CACHE_DIR
        return !file.toAbsolutePath().normalize()
                .startsWith(CACHE_DIR.toAbsolutePath().normalize());
    }
}
