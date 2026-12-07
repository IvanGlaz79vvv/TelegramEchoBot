package bot.service;

import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class FileRegistry {
    Map<String, String> map = new ConcurrentHashMap<>();

    public void put(String path, String fileId) {}

    public void get(Path path) {}

    public void containsKey(Path path) {}
}
