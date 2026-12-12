package bot.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Реестр файлов в JSON. Один файл реестра на всех (как было), но каждая запись —
 * объект {fileId, uploadedAt, width, height} вместо голой строки. Старый формат
 * (значение — строка) читается и мигрирует на лету: время берётся из имени файла.
 *
 * Ключ — путь "папка/имя". Со сменой сортировки «по имени» на «по времени»
 * источник истины о времени — поле uploadedAt; для старых записей — имя файла.
 *
 * width/height — размеры картинки в пикселях (для раскладки галереи).
 * Могут отсутствовать: старые записи и fallback-файлы; дозаписываются методом
 * updateDimensions при первом измерении.
 */
public class FileRegistryService {

    private static final Logger log = LoggerFactory.getLogger(FileRegistryService.class);

    /** Имена вида 2026-12-08_20-37-30.jpg — из них достаём время для старых записей */
    private static final Pattern NAME_TIME = Pattern.compile(
            "(\\d{4})-(\\d{2})-(\\d{2})_(\\d{2})-(\\d{2})-(\\d{2})");
    private static final DateTimeFormatter NAME_TIME_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    private final Path file;
    private final ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    private final Map<String, Entry> map = new ConcurrentHashMap<>();

    /** Запись реестра: fileId для мгновенной повторной отправки + время сохранения + размеры */
    public static class Entry {
        public String fileId;
        public String uploadedAt; // ISO, например 2026-12-10T09:55:51; сортируется лексикографически
        public Integer width;     // null — размеры пока не известны
        public Integer height;

        public Entry() {
            // для Jackson
        }

        public Entry(String fileId, String uploadedAt) {
            this.fileId = fileId;
            this.uploadedAt = uploadedAt;
        }

        public Entry(String fileId, String uploadedAt, Integer width, Integer height) {
            this.fileId = fileId;
            this.uploadedAt = uploadedAt;
            this.width = width;
            this.height = height;
        }
    }

    public FileRegistryService(String filePath) {
        this.file = Path.of(filePath);
        load();
    }

    // ---------- Жизненный цикл ----------

    private void load() {
        if (!Files.exists(file)) {
            log.info("Файл реестра {} не найден — начнём с пустого реестра", file);
            return;
        }
        try {
            JsonNode root = mapper.readTree(file.toFile());
            int migrated = 0;
            if (root != null && root.isObject()) {
                Iterator<Map.Entry<String, JsonNode>> it = root.fields();
                while (it.hasNext()) {
                    Map.Entry<String, JsonNode> f = it.next();
                    JsonNode v = f.getValue();
                    if (v.isTextual()) {
                        // Старый формат: значение — голый fileId. Время — из имени файла.
                        map.put(f.getKey(), new Entry(v.asText(), timeFromName(f.getKey())));
                        migrated++;
                    } else if (v.isObject()) {
                        Entry e = new Entry();
                        e.fileId = v.hasNonNull("fileId") ? v.get("fileId").asText() : null;
                        e.uploadedAt = v.hasNonNull("uploadedAt") ? v.get("uploadedAt").asText() : null;
                        e.width = v.hasNonNull("width") ? v.get("width").asInt() : null;
                        e.height = v.hasNonNull("height") ? v.get("height").asInt() : null;
                        map.put(f.getKey(), e);
                    }
                }
            }
            if (migrated > 0) {
                log.info("Реестр: мигрировано записей старого формата: {} — время взято из имён файлов", migrated);
                flush();
            }
            log.info("Загружено записей в реестре: {}", map.size());
        } catch (IOException e) {
            log.error("Не удалось прочитать {}", file, e);
        }
    }

    /** Атомарная запись: пишем в .tmp и переносим — обрыв не оставит битый реестр */
    private synchronized void flush() {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            mapper.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), map);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            log.error("Не удалось сохранить {}", file, e);
        }
    }

    // ---------- Базовый API (сигнатуры прежние — старый код не ломается) ----------

    /** Запомнить файл: ключ "папка/имя", значение — fileId. Время сохранения — «сейчас». */
    public synchronized void put(String path, String fileId) {
        map.put(path, new Entry(fileId, now()));
        flush();
    }

    /** Запомнить файл сразу с размерами (размеры приходят из PhotoSize сообщения Telegram). */
    public synchronized void put(String path, String fileId, Integer width, Integer height) {
        map.put(path, new Entry(fileId, now(), width, height));
        flush();
    }

    /** fileId по ключу; null — если не зарегистрирован */
    public String get(String path) {
        Entry e = map.get(path);
        return e == null ? null : e.fileId;
    }

    /** Зарегистрирован ли файл */
    public boolean containsKey(String path) {
        return map.containsKey(path);
    }

    /** Убрать запись после удаления файла */
    public synchronized void remove(String path) {
        if (map.remove(path) != null) {
            flush();
        }
    }

    /** Атомарное переименование/перемещение: fileId и время переживают переезд */
    public synchronized void rename(String oldPath, String newPath) {
        Entry e = map.remove(oldPath);
        if (e == null) {
            log.warn("rename: запись {} не найдена", oldPath);
            return;
        }
        Entry old = map.put(newPath, e);
        if (old != null) {
            log.warn("rename: перезаписана существующая запись {} — прежний fileId потерян", newPath);
        }
        flush();
    }

    // ---------- Выборки для нового UI ----------

    /** Все пути пользователя (личная папка), новые сверху. */
    public List<String> all(String userPrefix) {
        return byUser(userPrefix).stream()
                .sorted(byTimeDesc())
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }

    /** Последние limit пути пользователя (личная папка = префикс), новые сверху. */
    public List<String> latest(String userPrefix, int limit) {
        return byUser(userPrefix).stream()
                .sorted(byTimeDesc())
                .limit(limit)
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }

    /** Пути пользователя за календарный день, новые сверху. */
    public List<String> ofDay(String userPrefix, LocalDate day) {
        String prefix = day.toString(); // "2026-12-10" — префикс ISO-строки времени
        return byUser(userPrefix).stream()
                .filter(e -> e.getValue().uploadedAt != null
                        && e.getValue().uploadedAt.startsWith(prefix))
                .sorted(byTimeDesc())
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }

    /** Группировка по дням для кнопки «Показать папки»: день -> пути, дни — новее сверху. */
    public Map<LocalDate, List<String>> byDays(String userPrefix) {
        Map<LocalDate, List<String>> result = new TreeMap<>(Comparator.reverseOrder());
        for (Map.Entry<String, Entry> e : byUser(userPrefix)) {
            LocalDateTime t = parseTime(e.getValue().uploadedAt);
            if (t != null) {
                result.computeIfAbsent(t.toLocalDate(), d -> new ArrayList<>()).add(e.getKey());
            }
        }
        return result;
    }

    /** Обновить fileId, не трогая время сохранения (после отправки Telegram вернул новый id). */
    public synchronized void updateFileId(String path, String fileId) {
        if (fileId == null) return;
        Entry e = map.get(path);
        if (e != null && !fileId.equals(e.fileId)) {
            e.fileId = fileId;
            flush();
        }
    }

    /** Дозаписать размеры в существующую запись (измерили файл при отдаче). Размеры не трогаем, если уже есть. */
    public synchronized void updateDimensions(String path, int width, int height) {
        if (width <= 0 || height <= 0) return;
        Entry e = map.get(path);
        if (e == null) return;
        if (e.width == null || e.height == null || e.width != width || e.height != height) {
            e.width = width;
            e.height = height;
            flush();
        }
    }

    /** Размеры записи; null — если не известны (старые записи, fallback-файлы до первого измерения). */
    public int[] dimensions(String path) {
        Entry e = map.get(path);
        if (e == null || e.width == null || e.height == null) return null;
        return new int[]{e.width, e.height};
    }

    /** Время сохранения записи; null — если не известно. */
    public LocalDateTime uploadedAt(String path) {
        return parseTime(map.get(path) == null ? null : map.get(path).uploadedAt);
    }

    // ---------- Внутреннее ----------

    /**
     * Записи пользователя. Для личной папки — всё с её префиксом;
     * для общей (пустой префикс) — только ключи без "/" в начале,
     * чтобы личные фото юзеров не попадали в общую папку.
     */
    private List<Map.Entry<String, Entry>> byUser(String userPrefix) {
        String prefix = normalizePrefix(userPrefix);
        return map.entrySet().stream()
                .filter(e -> e.getKey().startsWith(prefix))
                .filter(e -> prefix.isEmpty() ? !e.getKey().contains("/") : true)
                .collect(Collectors.toList());
    }

    private static String normalizePrefix(String userPrefix) {
        String p = (userPrefix == null ? "" : userPrefix).replace('\\', '/').replaceAll("/+$", "");
        return p.isEmpty() ? "" : p + "/";
    }

    /**
     * Новые сверху. Записи без времени (старые, мигрированные) — всегда в самом конце,
     * поэтому nullsFirst: после reversed() null уходит вниз.
     */
    private static Comparator<Map.Entry<String, Entry>> byTimeDesc() {
        return Comparator.comparing(
                        (Map.Entry<String, Entry> e) -> e.getValue().uploadedAt,
                        Comparator.nullsFirst(Comparator.naturalOrder()))
                .reversed();
    }

    /** Время из старой записи — по имени вида 2026-12-08_20-37-30.jpg; иначе null */
    private static String timeFromName(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        Matcher m = NAME_TIME.matcher(name);
        if (!m.find()) {
            return null;
        }
        try {
            return LocalDateTime.parse(m.group(), NAME_TIME_FMT).toString();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static LocalDateTime parseTime(String iso) {
        if (iso == null) return null;
        try {
            return LocalDateTime.parse(iso);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String now() {
        return LocalDateTime.now().withNano(0).toString();
    }
}
