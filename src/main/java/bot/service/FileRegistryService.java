package bot.service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class FileRegistryService {
    Map<String, String> map = new ConcurrentHashMap<>();

    /** Запомнить файл: ключ "папка/имя", значение — fileId Telegram */
    public void put(String path, String fileId) {
        map.put(path, fileId);
    }

    /** fileId по ключу; null — если не зарегистрирован */
    public String get(String path) {
        return map.get(path);
    }

    /** Зарегистрирован ли файл */
    public boolean containsKey(String path) {
        return map.containsKey(path);
    }

    /** Убрать запись после удаления файла */
    public void remove(String path) {
        map.remove(path);
    }
}
