# file-manager

Курсовая работа «Разработка файлового менеджера».
Зорина А. В., группа ИБТС-2512, СПбГУТ, 2026.

Программа на Java 16 (Swing) копирует выбранный файл в другую папку
и показывает размер каждого файла в папке.

## Требования
- Java 16 (проверено на Temurin 16.0.2, Windows 11);
- тесты также выполнялись в Ubuntu 24.04 на OpenJDK 17;
- сторонние библиотеки не используются.

## Защитные меры
- проверка пути: файл берётся только из выбранной папки (CWE-22);
- символические ссылки не показываются и не копируются (CWE-59);
- существующий файл не перезаписывается;
- сообщения об ошибках без системных путей (CWE-209);
- имена файлов показываются как текст, без HTML-разметки.

## Структура
- `src/FileManager.java` — окно программы;
- `src/FileOps.java` — операции с файлами и проверки;
- `test/FileOpsTest.java` — тестовая программа без интерфейса;
- `test/Тест_Windows.bat` — сборка и запуск теста в Windows;
- `Запуск.bat` — запуск программы в Windows.

Готового jar в репозитории нет: программа собирается из исходников.

## Сборка и запуск

Windows:
```
javac -encoding UTF-8 -d build src\*.java
jar cfe FileManager.jar FileManager -C build .
java -jar FileManager.jar
```

Linux:
```
javac -encoding UTF-8 -d build src/*.java
jar cfe FileManager.jar FileManager -C build .
java -jar FileManager.jar
```

## Тест

Windows: запустить `test/Тест_Windows.bat`. Вывод сохраняется в `test/test_out_windows.txt`.

Вручную (Linux, из корня репозитория):
```
javac -encoding UTF-8 -d out src/FileOps.java test/FileOpsTest.java
java -cp out FileOpsTest
```
