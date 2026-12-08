package bot.util;

import bot.config.Config;
import bot.model.UserModel;
import java.nio.file.Path;

public class FolderResolverUtil {

    private final Path photoDir;
    private final Path publicDir;

    public FolderResolverUtil(Config config) {
        this.photoDir = config.PHOTO_DIR();
        this.publicDir = config.PUBLIC();
    }

    public Path resolve(String folder, Config config) {
        return (folder == null || folder.isEmpty())
                ? publicDir
                : photoDir.resolve(folder);
    }

    /** Единая формула личной папки: "chatId_имя", имя очищено до безопасных символов */
    public static String userFolder(UserModel userModel) {
        String safeName = userModel.firstName()
                .replaceAll("[^\\p{L}\\p{N} _-]+", "_")   // чужие символы → "_"
                .replaceAll("_+", "_")                     // слипшиеся подчёркивания → одно
                .replaceAll("^_+|_+$", "");                // обрезать края
        if (safeName.isEmpty()) {
            safeName = "user";
        }
        return userModel.chatId() + "_" + safeName;
    }

}
