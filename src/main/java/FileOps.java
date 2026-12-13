import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Операции с обычными файлами. */
public final class FileOps {
    private static final Logger LOG = LogManager.getLogger(FileOps.class);
    private static final long UNKNOWN_SIZE = -1;

    /** Закрывает создание экземпляров класса со статическими операциями. */
    private FileOps() { }

    /**
     * Имя файла и результат чтения его размера.
     * @param name имя файла без пути
     * @param size размер в байтах или {@code -1}, если размер недоступен
     */
    public record FileInfo(String name, long size) { }

    /**
     * Читает выбранную папку без обхода вложенных каталогов.
     * @param dir папка для чтения
     * @return записи о файлах, отсортированные по имени
     * @throws IOException если папку не удалось открыть или перебрать
     */
    public static List<FileInfo> list(Path dir) throws IOException {
        try (Stream<Path> paths = Files.list(dir.toRealPath())) {
            return paths.map(FileOps::readInfo).filter(info -> info != null)
                    .sorted(Comparator.comparing(FileInfo::name)).toList();
        } catch (java.io.UncheckedIOException e) {
            // Ошибка перебора приходит из Stream в обёртке. Возвращаем исходное IOException.
            throw e.getCause();
        }
    }

    /**
     * Читает атрибуты без перехода по ссылке. При сбое сохраняет имя с неизвестным размером.
     * @param path запись в выбранной папке
     * @return данные файла или {@code null}, если запись относится к другому типу
     */
    private static FileInfo readInfo(Path path) {
        String name = path.getFileName().toString();
        try {
            BasicFileAttributes attrs = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            return attrs.isRegularFile() ? new FileInfo(name, attrs.size()) : null;
        } catch (IOException e) {
            return new FileInfo(name, UNKNOWN_SIZE);
        }
    }

    /**
     * Подбирает единицу измерения размера для таблицы.
     * @param bytes размер в байтах или отрицательное значение для неизвестного размера
     * @return размер с единицей измерения или сообщение о недоступном размере
     */
    public static String size(long bytes) {
        if (bytes <= UNKNOWN_SIZE) return "размер недоступен";
        if (bytes < 1024) return bytes + " Б";
        String[] units = {"КБ", "МБ", "ГБ", "ТБ"};
        double value = bytes;
        int index = -1;
        while (value >= 1024 && index < units.length - 1) {
            value /= 1024;
            index++;
        }
        return String.format("%.1f %s", value, units[index]);
    }

    /**
     * Копирует обычный файл в другую папку без замены файла назначения.
     * @param dir исходная папка
     * @param name одно имя файла без пути
     * @param dest папка назначения
     * @throws IOException при ошибке ввода-вывода, в том числе при совпадении имён
     * @throws IllegalArgumentException если имя, тип файла или выбор папок недопустимы
     */
    public static void copy(Path dir, String name, Path dest) throws IOException {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Файл не выбран");
        Path relative = Path.of(name);
        if (relative.isAbsolute() || relative.getNameCount() != 1 || name.equals(".") || name.equals("..")) {
            throw new IllegalArgumentException("Недопустимое имя файла");
        }
        Path sourceDir = dir.toRealPath();
        Path targetDir = dest.toRealPath();
        if (Files.isSameFile(sourceDir, targetDir)) throw new IllegalArgumentException("Папка назначения совпадает с исходной");
        Path source = sourceDir.resolve(relative).normalize();
        if (!sourceDir.equals(source.getParent())) throw new IllegalArgumentException("Недопустимое имя файла");
        if (!Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)) throw new IllegalArgumentException("Можно копировать только обычные файлы");
        try (var input = Files.newInputStream(source, LinkOption.NOFOLLOW_LINKS)) {
            copyToDestination(input, targetDir.resolve(relative));
        }
    }

    /**
     * Записывает данные во временный файл и после завершения переносит его без замены файла назначения.
     * @param input открытый источник данных
     * @param target путь к готовой копии
     * @throws IOException если запись или перенос завершились ошибкой
     */
    static void copyToDestination(InputStream input, Path target) throws IOException {
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new FileAlreadyExistsException(target.toString());
        }
        Path temporary = Files.createTempFile(target.getParent(), ".file-manager-", ".part");
        try {
            try (var output = Files.newOutputStream(temporary, StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING, LinkOption.NOFOLLOW_LINKS)) {
                input.transferTo(output);
            }
            Files.move(temporary, target);
        } catch (IOException | RuntimeException error) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException | RuntimeException cleanupError) {
                error.addSuppressed(cleanupError);
                LOG.warn("Не удалось удалить временный файл: {}", cleanupError.getClass().getSimpleName());
            }
            throw error;
        }
    }
}
