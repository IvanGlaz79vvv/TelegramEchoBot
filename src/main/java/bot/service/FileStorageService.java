package bot.service;

import bot.model.UserModel;

import java.nio.file.Path;
import java.util.List;

public interface FileStorageService {

    /** Список имён файлов в папке ("" — общая). */
    List<String> list(String folder);

    /**
     * Сохранить один файл в папку.
     * @param filePath путь к временному файлу на диске
     * @param folder   имя папки ("" — общая, иначе — личная папка юзера)
     * @param fileName желаемое имя файла
     * @return список фактических имён сохранённых файлов (пустой — если ничего не сохранилось)
     */
    List<String> upload(String filePath, String folder, String fileName);

    /** Скачать файл из папки; null — если файла нет. */
    Path download(String folder, String fileName);

    boolean delete(String folder, String fileName);

    /** Единая формула личной папки: "chatId_firstName". */
    String userFolder(UserModel user);

    /** Возвращает ли download() временную копию, которую надо удалить после отправки. */
    default boolean isTemporary(Path file) {
        return false; // локальный режим: это оригинал, не трогаем
    }
}
