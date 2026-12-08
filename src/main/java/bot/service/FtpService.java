package bot.service;

import bot.config.Config;
import bot.config.ConfigReader;
import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPReply;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.SocketException;
import java.nio.file.Files;
import java.nio.file.Path;

public class FtpService {
    private static final Logger log = LoggerFactory.getLogger(FtpService.class);

    private static final int MAX_ATTEMPTS = 3;
    private static final long RETRY_DELAY_MS = 5000;


    /*private FTPClient open() throws IOException {
        FTPClient client = new FTPClient();
        client.setConnectTimeout(10_000);          // не зависаем, если сервер молчит
        client.connect("192.168.1.1");
        if (!FTPReply.isPositiveCompletion(client.getReplyCode())) {
            client.disconnect();
            throw new IOException("FTP: сервер отклонил соединение");
        }
        if (!client.login("admin", "admin")) {
            client.disconnect();
            throw new IOException("FTP: неверный логин/пароль");
        }
        client.enterLocalPassiveMode();            // важно для работы через NAT/роутер
        client.setFileType(FTP.BINARY_FILE_TYPE);  // фото — бинарные данные
        client.setSoTimeout(30_000);               // таймаут чтения, чтобы операция не висела вечно
        return client;
    }*/


    /** Подключение с ретраями: если не удалось после N попыток — возвращает null, не бросает исключений */
    private static FTPClient connectWithRetry(Config config) {
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            FTPClient ftp = new FTPClient();
            try {
                ftp.setControlEncoding(config.controlEncoding());
                ftp.setConnectTimeout(10000);
                ftp.connect(config.host());

                if (!FTPReply.isPositiveCompletion(ftp.getReplyCode())) {
                    log.warn("FTP: сервер отклонил подключение (попытка {} из {}), код {}",
                            attempt, MAX_ATTEMPTS, ftp.getReplyCode());
                } else if (ftp.login(config.user(), config.password())) {
                    ftp.enterLocalPassiveMode();
                    ftp.setFileType(FTP.BINARY_FILE_TYPE);
                    ftp.setDataTimeout(60000);
                    return ftp; // успех — выходим
                } else {
                    log.warn("FTP: неверный логин или пароль (попытка {} из {})", attempt, MAX_ATTEMPTS);
                }

                ftp.disconnect();
            } catch (SocketException e) {
                log.warn("FTP: проблема с соединением (попытка {} из {}): {}",
                        attempt, MAX_ATTEMPTS, e.getMessage());
            } catch (IOException e) {
                log.warn("FTP: ошибка подключения (попытка {} из {}): {}",
                        attempt, MAX_ATTEMPTS, e.getMessage());
            }

            if (attempt < MAX_ATTEMPTS) {
                try {
                    Thread.sleep(RETRY_DELAY_MS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt(); // восстанавливаем флаг прерывания
                    return null;
                }
            }
        }
        log.error("FTP: не удалось подключиться после {} попыток", MAX_ATTEMPTS);
        return null;
    }

    /** Корректно закрывает соединение, не бросает исключений */
    private static void disconnectQuietly(FTPClient ftp) {
        if (ftp == null || !ftp.isConnected()) return;
        try {
            ftp.logout();
            ftp.disconnect();
        } catch (IOException ignored) {
            // ошибки при отключении не критичны
        }
    }

    public static boolean uploadToFTP(java.io.File localFile, String nameOfFile, long chatId, String firstName, Config config) {
        FTPClient ftp = connectWithRetry(config);
        if (ftp == null) return false;

        try {
            if (!ftp.changeWorkingDirectory(config.remoteDir())) {
                log.error("FTP: корневая папка не найдена: {}", config.remoteDir());
                return false;
            }

            String userDir = chatId + "_" + firstName;
            boolean created = ftp.makeDirectory(userDir);
            if (created) {
                log.info("FTP: создана папка юзера {}", userDir);
            } else {
                log.debug("FTP: папка {} уже существует или не создалась", userDir);
            }

            if (!ftp.changeWorkingDirectory(userDir)) {
                log.error("FTP: не удалось войти в папку {}", userDir);
                return false;
            }

            try (InputStream in = Files.newInputStream(localFile.toPath())) {
                boolean ok = ftp.storeFile(nameOfFile, in);
                log.info("FTP: загрузка {} — {}", nameOfFile, ok ? "ок" : "не удалась");
                return ok;
            }
        } catch (IOException e) {
            log.error("FTP: ошибка загрузки: {}", e.getMessage(), e);
            return false;
        } finally {
            disconnectQuietly(ftp);
        }
    }

    public static void downloadAll(String remoteDir, Path localDir, Config config) {
        FTPClient ftp = connectWithRetry(config);
        if (ftp == null) return; // бот жив, просто в этот раз без скачивания

        try {
            if (!ftp.changeWorkingDirectory(remoteDir)) {
                log.error("FTP: папка не найдена: {}", remoteDir);
                return;
            }

            String[] names = ftp.listNames();
            if (names == null) {
                log.warn("FTP: listNames вернул null");
                return;
            }

            Files.createDirectories(localDir);
            log.info("FTP: подключён к {}, текущая директория = {}", config.host(), ftp.printWorkingDirectory());

            for (String fileName : names) {
                Path localPath = localDir.resolve(fileName);
                try (OutputStream out = Files.newOutputStream(localPath)) {
                    if (ftp.retrieveFile(fileName, out)) {
                        log.info("FTP: скачан {} ({} байт)", fileName, Files.size(localPath));
                    } else {
                        log.warn("FTP: не удалось скачать {}", fileName);
                    }
                } catch (IOException e) {
                    log.error("FTP: ошибка при скачивании {}: {}", fileName, e.getMessage());
                }
            }
        } catch (IOException e) {
            log.error("FTP: ошибка скачивания: {}", e.getMessage(), e);
        } finally {
            disconnectQuietly(ftp);
        }
    }
}
