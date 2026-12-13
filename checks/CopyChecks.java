import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.ClosedChannelException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TableView;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

public class CopyChecks {
    private static Path selectedDirectory;
    private static Path readOnlyFile;
    private static final AtomicBoolean failFirstWrite = new AtomicBoolean(true);
    private static final AtomicBoolean accessDenied = new AtomicBoolean();
    private static final AtomicBoolean closedChannel = new AtomicBoolean();
    private static final CountDownLatch finished = new CountDownLatch(1);
    private static final AtomicReference<Throwable> failure = new AtomicReference<>();

    static Path chooseDirectory() {
        return selectedDirectory;
    }

    static void checkDestination(Path target) throws IOException {
        if (!target.getParent().getFileName().toString().equals("denied")) return;
        try (var ignored = Files.newOutputStream(readOnlyFile, StandardOpenOption.WRITE)) {
            throw new AssertionError("Разрешена запись в файл с атрибутом «только чтение»");
        } catch (AccessDeniedException e) {
            accessDenied.set(true);
            throw e;
        }
    }

    static void write(InputStream input, OutputStream output, Path target) throws IOException {
        if (!target.getParent().getFileName().toString().equals("destination")
                || !failFirstWrite.compareAndSet(true, false)) {
            input.transferTo(output);
            return;
        }
        int first = input.read();
        if (first < 0) throw new AssertionError("Пустой тестовый источник");
        output.write(first);
        output.close();
        try {
            output.write(2);
            throw new AssertionError("Удалось записать в закрытый канал");
        } catch (ClosedChannelException e) {
            closedChannel.set(true);
            throw e;
        }
    }

    public static void main(String[] args) throws Exception {
        Path work = Path.of(args[0]);
        Path source = work.resolve("source");
        Path denied = work.resolve("denied");
        Path destination = work.resolve("destination");
        readOnlyFile = denied.resolve("read-only-check.txt");
        Files.writeString(readOnlyFile, "protected");
        Files.setAttribute(readOnlyFile, "dos:readonly", true);
        try {
            Platform.startup(() -> start(source, denied, destination));
            if (!finished.await(25, TimeUnit.SECONDS)) throw new IllegalStateException("Нет результата JavaFX");
            if (failure.get() != null) throw new AssertionError("Ошибка проверки JavaFX", failure.get());
        } finally {
            Platform.exit();
            Files.setAttribute(readOnlyFile, "dos:readonly", false);
        }
    }

    private static void start(Path source, Path denied, Path destination) {
        try {
            var stage = new Stage();
            new FileManager().start(stage);
            var ui = (VBox) stage.getScene().getRoot();
            var open = (Button) ui.lookupAll(".button").stream()
                    .filter(node -> node instanceof Button button && button.getText().equals("Открыть папку"))
                    .findFirst().orElseThrow();
            var copy = (Button) ui.getChildren().get(2);
            var table = (TableView<?>) ui.getChildren().get(1);
            selectedDirectory = source;
            open.fire();
            var monitor = new Timeline();
            var state = new int[] {0};
            monitor.getKeyFrames().add(new KeyFrame(Duration.millis(60), event -> {
                try {
                    switch (state[0]) {
                        case 0 -> {
                            if (table.getItems().isEmpty() || copy.isDisabled()) return;
                            table.getSelectionModel().selectFirst();
                            selectedDirectory = denied;
                            state[0] = 1;
                            copy.fire();
                        }
                        case 1 -> {
                            var alert = getAlert();
                            if (alert == null) return;
                            check(alert.getContentText().equals("Нет прав доступа"), alert.getContentText());
                            check(accessDenied.get() && !Files.exists(denied.resolve("check-copy.txt")),
                                "Отказ в доступе не подтверждён");
                            check(stage.isShowing() && !open.isDisabled() && !copy.isDisabled(), "Окно не готово к повтору");
                            System.out.println("DENIED: AccessDeniedException | «" + alert.getContentText()
                                + "» | окно открыто, кнопки доступны, копии нет");
                            dismiss(alert);
                            selectedDirectory = destination;
                            state[0] = 2;
                            copy.fire();
                        }
                        case 2 -> {
                            var alert = getAlert();
                            if (alert == null) return;
                            check(alert.getContentText().equals("Ошибка при копировании"), alert.getContentText());
                            check(closedChannel.get(), "Закрытие канала не подтверждено");
                            try (var files = Files.list(destination)) {
                                check(files.findAny().isEmpty(), "После сбоя остался файл");
                            }
                            check(stage.isShowing() && !open.isDisabled() && !copy.isDisabled(), "Окно не готово к повтору");
                            System.out.println("WRITE: ClosedChannelException | «" + alert.getContentText()
                                + "» | окно открыто, кнопки доступны, папка пуста");
                            dismiss(alert);
                            state[0] = 3;
                            copy.fire();
                        }
                        case 3 -> {
                            var alert = getAlert();
                            if (alert == null) return;
                            check(alert.getContentText().equals("Файл скопирован"), alert.getContentText());
                            check(Files.mismatch(source.resolve("check-copy.txt"), destination.resolve("check-copy.txt")) == -1,
                                "Содержимое копии отличается");
                            System.out.println("RETRY: «" + alert.getContentText() + "» | содержимое совпало побайтово");
                            monitor.stop();
                            dismiss(alert);
                            stage.close();
                            finished.countDown();
                        }
                    }
                } catch (Throwable problem) {
                    monitor.stop();
                    failure.set(problem);
                    finished.countDown();
                }
            }));
            monitor.setCycleCount(Timeline.INDEFINITE);
            monitor.play();
        } catch (Throwable problem) {
            failure.set(problem);
            finished.countDown();
        }
    }

    private static DialogPane getAlert() {
        for (Window window : Window.getWindows()) {
            if (window.isShowing() && window.getScene() != null && window.getScene().getRoot() instanceof DialogPane dialog) {
                return dialog;
            }
        }
        return null;
    }

    private static void dismiss(DialogPane dialog) {
        ((ButtonBase) dialog.lookupButton(dialog.getButtonTypes().get(0))).fire();
    }

    private static void check(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }
}
