package bot.service;

import bot.config.Config;
import bot.model.User;
import bot.util.FolderResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

public class LocalStorage implements FileStorage {
    Logger log = LoggerFactory.getLogger(LocalStorage.class);
    Config config;
    FolderResolver folderResolver;
    ScanDirService scanDirService;

    public LocalStorage(Config config) {
        this.config = config;
        folderResolver = new FolderResolver(config);
        this.scanDirService = new ScanDirService();
    }

    @Override
    public List<String> list(String folder) {
        Path path = folderResolver.resolve(folder);
        ScanDirService.ScanResult result = scanDirService.scan(path);
        return new ArrayList<>(result.files.keySet());
    }

    @Override
    public List<String> upload(String filePath, String folder, String fileName) {
        log.info("Загрузка файла {} в папку {}", filePath, folder);
        List<String> saved = new ArrayList<>();

        // Шаг 1. Путь до папки юзера (folder может быть "" — общая)
        Path dir = folderResolver.resolve(folder);

        // Шаг 2. Создать папку, если её нет; не вышло — ранний выход
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            log.warn("Не удалось создать папку {}: {}", dir, e.getMessage(), e);
            return saved;
        }

        // Шаг 3. Свободное имя: photo.jpg → photo_1.jpg → photo_2.jpg ...
        Path target = resolveUniquePath(dir, fileName);

        // Шаг 4. Копирование temp-файл в папку юзера
        try {
            Files.copy(Path.of(filePath), target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.warn("Не удалось сохранить {} в {}: {}", fileName, dir, e.getMessage(), e);
            return saved;
        }

        // Шаг 5. Фактическое имя сохранённого файла — в результат
        saved.add(target.getFileName().toString());
        return saved;
    }



    @Override
    public Path download(String folder, String fileName) {
        Path path = null;
        return path;
    }


    private Path resolveUniquePath(Path targetDir, String baseName) {
        Path candidate = targetDir.resolve(baseName);
        if (!Files.exists(candidate)) {
            return candidate;
        }

        String name = baseName;
        int suffix = 1;

        // Ищем свободное имя: photo.jpg → photo_1.jpg → photo_2.jpg и т.д.
        while (Files.exists(candidate)) {
            // Разбиваем имя на имя и расширение
            int dotIndex = name.lastIndexOf('.');
            String core;
            String ext;
            if (dotIndex >= 0) {
                core = name.substring(0, dotIndex);
                ext = name.substring(dotIndex);
            } else {
                core = name;
                ext = "";
            }

            name = core + "_" + suffix + ext;
            candidate = targetDir.resolve(name);
            suffix++;
        }
        return candidate;
    }

    @Override
    public String userFolder(User user) {
        return folderResolver.userFolder(user);
    }
}
