//package bot.repository;
//
//import bot.model.User;
//import com.fasterxml.jackson.core.type.TypeReference;
//import com.fasterxml.jackson.databind.ObjectMapper;
//import org.slf4j.Logger;
//import org.slf4j.LoggerFactory;
//
//import java.io.IOException;
//import java.nio.file.Files;
//import java.nio.file.Path;
//import java.util.ArrayList;
//import java.util.HashMap;
//import java.util.List;
//import java.util.Map;
//import java.util.Optional;
//
//public class JsonUserRepository implements UserRepository {
//
//    private static final Logger log = LoggerFactory.getLogger(JsonUserRepository.class);
//
//    private final Path file;
//    private final ObjectMapper mapper = new ObjectMapper();
//    private final Map<String, User> users = new HashMap<>();
//
//    public JsonUserRepository(String filePath) {
//        this.file = Path.of(filePath);
//        load();
//    }
//
//    private void load() {
//        if (!Files.exists(file)) {
//            log.info("Файл хранилища {} не найден — начнём с пустой базы", file);
//            return;
//        }
//        try {
//            List<User> list = mapper.readValue(file.toFile(), new TypeReference<>() {});
//            list.forEach(u -> users.put(String.valueOf(u.userId()), u));
//            log.info("Загружено пользователей: {}", users.size());
//            log.info("Прочитано: {}", list);
//        } catch (IOException e) {
//            log.error("Не удалось прочитать {}", file, e);
//        }
//    }
//
//    private void flush() {
//        try {
//            Files.createDirectories(file.getParent());
//            mapper.writerWithDefaultPrettyPrinter()
//                    .writeValue(file.toFile(), new ArrayList<>(users.values()));
//        } catch (IOException e) {
//            log.error("Не удалось сохранить {}", file, e);
//        }
//    }
//
//    @Override
//    public Optional<User> findById(String userId) {
//        return Optional.ofNullable(users.get(userId));
//    }
//
//    @Override
//    public void save(User user) {
//        users.put(String.valueOf(user.userId()), user);
//        flush();
//    }
//
//    @Override
//    public List<User> findAll() {
//        return new ArrayList<>(users.values());
//    }
//}
