import javafx.application.Application;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import java.io.File;
import java.nio.file.*;
import java.util.List;

/** Графический интерфейс файлового менеджера. */
public class FileManager extends Application {
    private static final Logger LOG = LogManager.getLogger(FileManager.class);
    private final TableView<FileOps.FileInfo> table = new TableView<>();
    private final Label pathLabel = new Label("Папка не выбрана");
    private final Button openButton = new Button("Открыть папку");
    private final Button copyButton = new Button("Копировать в...");
    private Stage stage;
    private Path dir;

    /**
     * Создаёт главное окно и связывает кнопки с обработчиками.
     * @param primaryStage главное окно, предоставленное JavaFX
     */
    @Override
    public void start(Stage primaryStage) {
        stage = primaryStage;
        configureTable();
        openButton.setOnAction(event -> openDir());
        copyButton.setOnAction(event -> copyFile());
        HBox top = new HBox(10, openButton, pathLabel);
        VBox root = new VBox(10, top, table, copyButton);
        root.setPadding(new Insets(10));
        VBox.setVgrow(table, Priority.ALWAYS);
        stage.setTitle("Файловый менеджер");
        stage.setScene(new Scene(root, 650, 420));
        stage.show();
        LOG.info("Приложение запущено");
    }

    /** Добавляет столбцы имени и размера и распределяет между ними ширину таблицы. */
    private void configureTable() {
        TableColumn<FileOps.FileInfo, String> name = new TableColumn<>("Имя");
        name.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().name()));
        TableColumn<FileOps.FileInfo, String> size = new TableColumn<>("Размер");
        size.setCellValueFactory(cell -> new ReadOnlyStringWrapper(FileOps.size(cell.getValue().size())));
        table.getColumns().add(name);
        table.getColumns().add(size);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
    }

    /**
     * Открывает диалог выбора папки поверх главного окна.
     * @param title заголовок диалога
     * @return путь выбранной папки или {@code null}, если выбор отменён
     */
    private Path askDir(String title) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(title);
        File selected = chooser.showDialog(stage);
        return selected == null ? null : selected.toPath();
    }

    /** Предлагает выбрать папку и сохраняет прежний список, если прочитать новую папку не удалось. */
    private void openDir() {
        Path selected = askDir("Выберите папку");
        if (selected == null) return;
        // Задача читает папку в фоне. Таблица обновляется только после успешного чтения.
        Task<List<FileOps.FileInfo>> task = new ListFilesTask(selected);
        task.setOnSucceeded(event -> {
            dir = selected;
            pathLabel.setText(dir.toString());
            table.getItems().setAll(task.getValue());
            setBusy(false);
            LOG.info("Каталог прочитан");
        });
        task.setOnFailed(event -> finishError(task.getException(), "Не удалось прочитать папку"));
        runTask(task);
    }

    /** Предлагает папку назначения для выбранного файла и сообщает результат копирования. */
    private void copyFile() {
        FileOps.FileInfo selected = table.getSelectionModel().getSelectedItem();
        if (dir == null || selected == null) {
            showMessage("Сначала выберите файл", false);
            return;
        }
        Path destination = askDir("Куда копировать");
        if (destination == null) return;
        Task<Void> task = new CopyFileTask(dir, selected.name(), destination);
        task.setOnSucceeded(event -> {
            setBusy(false);
            LOG.info("Файл скопирован");
            showMessage("Файл скопирован", false);
        });
        task.setOnFailed(event -> finishError(task.getException(), "Ошибка при копировании"));
        runTask(task);
    }

    /**
     * Блокирует элементы управления и запускает файловую задачу в отдельном потоке.
     * @param task настроенная задача JavaFX
     */
    private void runTask(Task<?> task) {
        setBusy(true);
        Thread worker = new Thread(task, "file-operation");
        worker.start();
    }

    /**
     * Меняет доступность обеих кнопок и таблицы вместе.
     * @param busy {@code true} во время файловой операции
     */
    private void setBusy(boolean busy) {
        openButton.setDisable(busy);
        copyButton.setDisable(busy);
        table.setDisable(busy);
    }

    /**
     * Восстанавливает управление, записывает класс исключения и показывает сообщение об ошибке.
     * @param error причина сбоя фоновой задачи
     * @param fallback сообщение для ошибки без отдельной формулировки
     */
    private void finishError(Throwable error, String fallback) {
        setBusy(false);
        LOG.warn("Операция завершилась ошибкой: {}", error.getClass().getSimpleName());
        String message = fallback;
        if (error instanceof FileAlreadyExistsException) message = "В папке назначения уже есть файл с таким именем";
        else if (error instanceof AccessDeniedException || error instanceof SecurityException) message = "Нет прав доступа";
        else if (error instanceof IllegalArgumentException && !(error instanceof InvalidPathException)) message = error.getMessage();
        showMessage(message, true);
    }

    /**
     * Показывает диалог поверх главного окна и ждёт его закрытия.
     * @param message текст диалога
     * @param error {@code true} для диалога ошибки, иначе информационный диалог
     */
    private void showMessage(String message, boolean error) {
        Alert alert = new Alert(error ? Alert.AlertType.ERROR : Alert.AlertType.INFORMATION);
        alert.initOwner(stage);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    /** Фоновое чтение выбранной папки. */
    private static final class ListFilesTask extends Task<List<FileOps.FileInfo>> {
        private final Path directory;

        /**
         * Запоминает папку, выбранную перед запуском задачи.
         * @param directory папка для чтения
         */
        private ListFilesTask(Path directory) {
            this.directory = directory;
        }

        /**
         * Читает список файлов для последующего обновления таблицы.
         * @return отсортированный список файлов с размерами
         * @throws java.io.IOException если не удалось прочитать папку
         */
        @Override
        protected List<FileOps.FileInfo> call() throws java.io.IOException {
            return FileOps.list(directory);
        }
    }

    /** Фоновое копирование выбранного файла. */
    private static final class CopyFileTask extends Task<Void> {
        private final Path source;
        private final String name;
        private final Path destination;

        /**
         * Запоминает параметры копирования на момент запуска задачи.
         * @param source исходная папка
         * @param name имя выбранного файла
         * @param destination папка назначения
         */
        private CopyFileTask(Path source, String name, Path destination) {
            this.source = source;
            this.name = name;
            this.destination = destination;
        }

        /**
         * Копирует файл без замены существующего файла назначения.
         * @return {@code null}, поскольку результатом служит созданная копия
         * @throws java.io.IOException если копирование завершилось ошибкой ввода-вывода
         * @throws IllegalArgumentException если параметры копирования недопустимы
         */
        @Override
        protected Void call() throws java.io.IOException {
            FileOps.copy(source, name, destination);
            return null;
        }
    }
}
