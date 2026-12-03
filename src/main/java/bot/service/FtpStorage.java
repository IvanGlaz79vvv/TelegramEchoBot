package bot.service;

import bot.config.Config;
import bot.model.User;
import bot.util.FolderResolver;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class FtpStorage implements FileStorage {
    Config config;
    FolderResolver folderResolver;
    ScanDirService scanDirService;

    public FtpStorage(Config config) {
        this.config = config;
        folderResolver = new FolderResolver(config);
        this.scanDirService = new ScanDirService();
    }

    @Override
    public List<String> list(String folder) { Path path = folderResolver.resolve(folder);
        ScanDirService.ScanResult result = scanDirService.scan(path);
        return new ArrayList<>(result.files.keySet());
    }

    @Override
    public List<String> upload(String filePath, String folder, String fileName) {
        return List.of();
    }

    @Override
    public Path download(String folder, String fileName) {
        Path path = null;
        return path;
    }

    @Override
    public String userFolder(User user) {
        return folderResolver.userFolder(user);
    }
}
