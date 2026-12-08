package bot.repository;

import bot.model.UserModel;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class JsonUserRepository{

    private static final Logger log = LoggerFactory.getLogger(JsonUserRepository.class);

    private final Path file;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, UserModel> userModelMap = new HashMap<>();

    public JsonUserRepository(String filePath) {
        this.file = Path.of(filePath);
        load();
    }

    private void load() {
        if (!Files.exists(file)) {
            log.info("Файл хранилища {} не найден — начнём с пустой базы", file);
            return;
        }
        try {
            List<UserModel> list = mapper.readValue(file.toFile(), new TypeReference<>() {});
            list.forEach(u -> userModelMap.put(String.valueOf(u.chatId()), u));
            log.info("Загружено пользователей: {}", userModelMap.size());
            log.info("Прочитано: {}", list);
        } catch (IOException e) {
            log.error("Не удалось прочитать {}", file, e);
        }
    }

    private void flush() {
        try {
            Files.createDirectories(file.getParent());
            mapper.writerWithDefaultPrettyPrinter()
                    .writeValue(file.toFile(), new ArrayList<>(userModelMap.values()));
        } catch (IOException e) {
            log.error("Не удалось сохранить {}", file, e);
        }
    }


    public Optional<UserModel> findById(String userId) {
        return Optional.ofNullable(userModelMap.get(userId));
    }


    public void save(UserModel userModel) {
        userModelMap.put(String.valueOf(userModel.chatId()), userModel);
        flush();
    }


    public List<UserModel> findAll() {
        return new ArrayList<>(userModelMap.values());
    }
}
