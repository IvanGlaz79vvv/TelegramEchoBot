package bot.service;

import bot.config.Config;
import bot.model.UserModel;
import bot.util.FolderResolverUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

public class LocalStorageService implements FileStorageService {
    Logger log = LoggerFactory.getLogger(LocalStorageService.class);
    Config config;
    FolderResolverUtil folderResolver;
    ScanDirService scanDirService;

    public LocalStorageService(Config config) {
        this.config = config;
        folderResolver = new FolderResolverUtil(config);
        this.scanDirService = new ScanDirService();
    }

    @Override
    public List<String> list(String folder) {
        Path path = folderResolver.resolve(folder, config);
        ScanDirService.ScanResult result = scanDirService.scan(path);
        return new ArrayList<>(result.files.keySet());
    }

    @Override
    public List<String> upload(String filePath, String folder, String fileName) {
        log.info("Загрузка файла {} в папку {}", filePath, folder);
        List<String> saved = new ArrayList<>();

        // Шаг 1. Путь до папки юзера (folder может быть "" — общая)
        Path dir = folderResolver.resolve(folder, config);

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
        Path path = folderResolver.resolve(folder,config).resolve(fileName);
        return Files.exists(path) ? path : null;
    }

    private Path resolveUniquePath(Path targetDir, String baseName) {
        Path candidate = targetDir.resolve(baseName);
        if (!Files.exists(candidate)) {
            return candidate;
        }

        int dotIndex = baseName.lastIndexOf('.');
        String core = dotIndex > 0 ? baseName.substring(0, dotIndex) : baseName;
        String ext = dotIndex > 0 ? baseName.substring(dotIndex) : "";
        int suffix = 1;

        // Ищем свободное имя: photo.jpg → photo_1.jpg → photo_2.jpg и т.д.
        candidate = targetDir.resolve(core + "_" + suffix + ext);
        while (Files.exists(candidate)) {
            suffix++;
            candidate = targetDir.resolve(core + "_" + suffix + ext);
        }
        return candidate;
    }

    @Override
    public boolean delete(String folder, String fileName) {
        try {
            return Files.deleteIfExists(
                    folderResolver.resolve(folder, config).resolve(fileName));
        } catch (IOException e) {
            log.warn("Не удалось удалить {} из {}: {}", fileName, folder, e.getMessage(), e);
            return false;
        }
    }

    @Override
    public String userFolder(UserModel user) {
        return folderResolver.userFolder(user);
    }
}
