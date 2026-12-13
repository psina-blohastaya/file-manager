import javafx.application.Application;

/** Точка входа для запуска из JAR. */
public final class Launcher {
    /**
     * Передаёт аргументы запуска приложению JavaFX.
     * @param args аргументы командной строки
     */
    public static void main(String[] args) {
        Application.launch(FileManager.class, args);
    }
}
