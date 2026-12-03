package bot.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

public class ScanDirService {
    private static final Logger log = LoggerFactory.getLogger(ScanDirService.class);

    public static class ScanResult {
        public final Map<String, Path> dirs = new HashMap<>();
        public final Map<String, String> files = new HashMap<>(); // имя -> путь строкой
    }

    public ScanResult scan(Path dir) {
        ScanResult result = new ScanResult();
        if (!Files.isDirectory(dir)) {
            log.warn("Папка не найдена: {}", dir);
            return result;
        }

        try (Stream<Path> stream = Files.list(dir)) {
            stream.forEach(p -> {
                String name = p.getFileName().toString().toLowerCase();
                if (Files.isDirectory(p)) {
                    result.dirs.put(p.getFileName().toString(), p);
                } else if (name.endsWith(".jpg") || name.endsWith(".png")
                        || name.endsWith(".jpeg") || name.endsWith(".gif")
                        || name.endsWith(".bmp")) {
                    result.files.put(p.getFileName().toString(), p.toString());
                }
            });
        } catch (IOException e) {
            log.warn("Не удалось прочитать папку: {}", dir, e);
        }
        return result;
    }
}
