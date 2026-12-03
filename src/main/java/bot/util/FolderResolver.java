package bot.util;

import bot.config.Config;
import bot.model.User;
import java.nio.file.Path;

public class FolderResolver {

    private final Path photoDir;

    public FolderResolver(Config config) {
        this.photoDir = config.PHOTO_DIR();
    }

    /** Абсолютный путь к папке: "" — общая, иначе — подпапка внутри PHOTO_DIR */
    public Path resolve(String folder) {
        return photoDir.resolve(folder == null ? "" : folder);
    }

    /** Единая формула личной папки: "chatId_firstName" */
    public String userFolder(User user) {
        return user.chatId() + "_" + user.firstName();
    }
}
