import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class FileOpsTest {
    @TempDir Path temp;
    @Test void listsFiles() throws Exception {
        Files.writeString(temp.resolve("b.txt"), "abc");
        Files.createFile(temp.resolve("a.txt"));
        Files.createDirectory(temp.resolve("folder"));
        assertEquals(List.of(new FileOps.FileInfo("a.txt", 0), new FileOps.FileInfo("b.txt", 3)), FileOps.list(temp));
    }
    @Test void copiesWithoutOverwrite() throws Exception {
        Path dest = Files.createDirectory(temp.resolve("dest"));
        Files.writeString(temp.resolve("a.txt"), "abc");
        FileOps.copy(temp, "a.txt", dest);
        assertEquals("abc", Files.readString(dest.resolve("a.txt")));
        Files.writeString(temp.resolve("a.txt"), "новое содержимое");
        assertThrows(FileAlreadyExistsException.class, () -> FileOps.copy(temp, "a.txt", dest));
        assertEquals("abc", Files.readString(dest.resolve("a.txt")));
    }
    @Test void rejectsInvalidInput() throws Exception {
        Path dest = Files.createDirectory(temp.resolve("dest"));
        Files.createFile(temp.resolve("a.txt"));
        assertThrows(IllegalArgumentException.class, () -> FileOps.copy(temp, "../a.txt", dest));
        assertThrows(IllegalArgumentException.class, () -> FileOps.copy(temp, "a.txt", temp));
        assertThrows(IllegalArgumentException.class, () -> FileOps.copy(temp, "missing.txt", dest));
        assertThrows(IllegalArgumentException.class, () -> FileOps.copy(temp, "dest", dest));
    }
    @Test void removesTemporaryCopyAfterInterruptedTransfer() throws Exception {
        Path target = temp.resolve("a.txt");
        var source = new ByteArrayInputStream(new byte[] {1}) {
            @Override
            public long transferTo(OutputStream output) throws IOException {
                super.transferTo(output);
                throw new IOException("Сбой после записи первого байта");
            }
        };
        assertThrows(IOException.class, () -> FileOps.copyToDestination(source, target));
        try (var files = Files.list(temp)) {
            assertEquals(List.of(), files.toList());
        }
        FileOps.copyToDestination(new ByteArrayInputStream(new byte[] {2}), target);
        assertArrayEquals(new byte[] {2}, Files.readAllBytes(target));
    }

    @Test void removesTemporaryCopyWhenFinalMoveFails() throws Exception {
        Path target = temp.resolve("a.txt");
        var source = new ByteArrayInputStream(new byte[] {1}) {
            @Override
            public long transferTo(OutputStream output) throws IOException {
                long transferred = super.transferTo(output);
                Files.writeString(target, "существующий файл", StandardOpenOption.CREATE_NEW);
                return transferred;
            }
        };
        assertThrows(FileAlreadyExistsException.class, () -> FileOps.copyToDestination(source, target));
        assertEquals("существующий файл", Files.readString(target));
        try (var files = Files.list(temp)) {
            assertEquals(List.of(target), files.toList());
        }
    }

    @Test void preservesOriginalErrorWhenCleanupFails() throws Exception {
        Path target = temp.resolve("a.txt");
        IOException transferError = new IOException("Сбой передачи");
        var source = new ByteArrayInputStream(new byte[] {1}) {
            @Override
            public long transferTo(OutputStream output) throws IOException {
                super.transferTo(output);
                output.close();
                Path temporary;
                try (var files = Files.list(temp)) {
                    temporary = files.filter(path -> path.getFileName().toString().endsWith(".part"))
                            .findFirst().orElseThrow();
                }
                // Непустую папку на месте временного файла удалить нельзя.
                Files.delete(temporary);
                Files.createDirectory(temporary);
                Files.createFile(temporary.resolve("child"));
                throw transferError;
            }
        };
        IOException error = assertThrows(IOException.class, () -> FileOps.copyToDestination(source, target));
        assertSame(transferError, error);
        assertEquals(1, error.getSuppressed().length);
        assertInstanceOf(DirectoryNotEmptyException.class, error.getSuppressed()[0]);
        assertFalse(Files.exists(target));
    }

    @Test void formatsSize() {
        assertEquals("0 Б", FileOps.size(0));
        assertEquals("размер недоступен", FileOps.size(-1));
        assertTrue(FileOps.size(1024).endsWith(" КБ"));
    }
}
