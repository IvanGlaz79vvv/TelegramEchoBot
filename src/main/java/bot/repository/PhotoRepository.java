package bot.command;

import bot.service.MessageSender;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.objects.photo.PhotoSize;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;


//ToDO ПЕРЕНЕСТИ СОХРАНЕНИЕ ПУТЕЙ в JSON
//ToDo сделать добавление фото через бота

public class PhotoRepository {
    private final MessageSender messageSender;
    private static Map<String, String> pathsOfPhotos = new HashMap<>();
    private static Map<String, String> paths_id = new HashMap<>();
    private static final ObjectMapper mapper = new ObjectMapper();
    private static final Path photoJsonFile = Paths.get("Data", "photos.json");

    private static final Logger log = LoggerFactory.getLogger(PhotoRepository.class);

    List<PhotoSize> sizes = new ArrayList<>();

    /**
     * Path photoDir = Paths.get("C:\\Projects\\Skillbox\\Telegram\\TelegramEchoBot\\Photo");
     */
    public static void scanDir(Path dir) {
        try (Stream<Path> paths = Files.list(dir)) {
            paths.filter(Files::isRegularFile)
                    .forEach(p -> {
                        String name = p.getFileName().toString();
                        pathsOfPhotos.put(name, p.toString());
                    });
        } catch (
                IOException e) {
            e.printStackTrace();
        }
        log.info("Собран 'Map<String, String> pathsOfPhotos'");
    }

    public static void saveToJson() {
        try {
            Map<String, Object> data = new HashMap<>();
            data.put("paths", pathsOfPhotos);
            data.put("ids", paths_id);

            Files.createDirectories(photoJsonFile.getParent());
            mapper.writerWithDefaultPrettyPrinter()
                    .writeValue(photoJsonFile.toFile(), data);
            log.info("Сохранён JSON: {}", photoJsonFile.toAbsolutePath());
        } catch (IOException e) {
            log.error("Ошибка записи JSON", e);
        }
    }



    public PhotoRepository(MessageSender messageSender) {
        this.messageSender = messageSender;
    }

    public static Map<String, String> getPaths_id() {
        return paths_id;
    }

    public static Map<String, String> getPathsOfPhotos() {
        return pathsOfPhotos;
    }

    public static void setPaths_id(Map<String, String> paths_id) {
        PhotoRepository.paths_id = paths_id;
    }
}
