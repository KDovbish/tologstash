package dk.tools.tologstash;

import dk.util.ChangedOverTimeFlag;
import dk.util.HelpService;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * Частина двигуна: Класс, який контролює ротацію файла для обробки(перейменування або усічення)
 * <p>
 * Методы run() и verify() работают в связке.<br>
 * Движок первым запускает метод run(). Запускается отсчет, по истечении которого первый раз будет взведен внутренний булевый флаг.<br>
 * Затем движок раз за разом запускает метод verify(). В первую очердь, этот метод проверяет, взведен ли флаг. Только если флаг взведен,
 * метод выполняет свой основной функционал проверки и отработки ситуации переименования catalina.out.<br>
 * При выходе, метод сбрасывает флаг и запускает новый отсчет.
 * </p>
 */
class FileRotationControl {

    private Engine engine;
    private ChangedOverTimeFlag flag = new ChangedOverTimeFlag(false);
    private HelpService helpService = new HelpService();

    FileRotationControl(Engine engine) {
        this.engine = engine;

    }

    /**
     * Сбрасываем флаг, в фоне запускается демон, который подымыет этот флаг через заданный промежуток времени.
     */
    void run() {
        flag.changeValueAfter(engine.config.FILE_ROTATION_CONTROL_PERIOD);   //  изменить значение флага на противоположное через 30 сек
    }

    /**
     * Метод, который должен быть вызыван движоком, для проверки и обработки ситуации, в случае если catalina.out был переименован.
     * <p>
     * Если флаг поднят, то отрабатывает проверка "а не переименован ли catalina.out?" и далее, в случае, если файл все же был переименован,
     * выполняется весь набор действий для "перенаправления", "натравливания" движка на новый catalina.out. Флаг снова сбрасывается,
     * чтобы взвестись в очердной раз через заданный промежуеток времени.
     * </p>
     * @throws IOException Ошибка ввода/вывода
     * @throws NoSuchFieldException Проблемы при доступе к полю при использовании рефлексии
     * @throws IllegalAccessException Проблемы при вычитке значения из поля через рефлексию
     */
    void verify() throws IOException, NoSuchFieldException, IllegalAccessException {

        // --- Отладка ---
        if (engine.config.DEBUG) System.out.println("FileRotationControl.verify()  flag.getValue(): " + flag.getValue());

        if (flag.getValue()) {

            // --- Отладка ---
            if (engine.config.DEBUG) System.out.println("FileRotationControl.verify()  engine.config.PROCESS_FILE_NAME: " + engine.config.PROCESS_FILE_NAME);
            if (engine.config.DEBUG) System.out.println("FileRotationControl.verify()  Files.exists(Paths.get(engine.config.PROCESS_FILE_NAME)): " + Files.exists(Paths.get(engine.config.PROCESS_FILE_NAME)));

            if (Files.exists(Paths.get(engine.config.PROCESS_FILE_NAME))) {

                //  Вычитываем inode текущего catalina.out и сравниваем его с тем, что записан в tologstash.data
                //  Если они разные, значит движок сейчас работает не с актуальным catalina.out. Открываем актуальный catalina.out.

                long processFileInode = helpService.getInode(engine.config.PROCESS_FILE_NAME);

                // --- Отладка ---
                if (engine.config.DEBUG) System.out.println("FileRotationControl.verify()  helpService.getInode(engine.config.PROCESS_FILE_NAME) BEFORE: " + helpService.getInode(engine.config.PROCESS_FILE_NAME));
                if (engine.config.DEBUG) System.out.println("FileRotationControl.verify()  engine.dataFileOperations.getInode() BEFORE: " + engine.dataFileOperations.getInode());
                if (engine.config.DEBUG) System.out.println("FileRotationControl.verify()  Files.size(Paths.get(engine.config.PROCESS_FILE_NAME)) BEFORE: " + Files.size(Paths.get(engine.config.PROCESS_FILE_NAME)));
                if (engine.config.DEBUG) System.out.println("FileRotationControl.verify()  engine.dataFileOperations.getFilePointer() BEFORE: " + engine.dataFileOperations.getFilePointer());
                if (engine.config.DEBUG) System.out.println("FileRotationControl.verify()  engine.processFile.getFilePointer() BEFORE: " + engine.processFile.getFilePointer());

                // Если inode, сохраненное в data-файле, не соответствует inode реального catalina.out => имеем факт переименования
                if ( engine.dataFileOperations.getInode() != processFileInode )
                {
                    engine.internalLog.add("New file was found for processed. Old inode: " + engine.dataFileOperations.getInode() + "  New inode: " + processFileInode);

                    //  Закрываем ресурсы текущего открытого обрабатываемого файла
                    engine.processFile.close();
                    //  Открываем актуальный файл для обработки
                    engine.processFile = new RandomAccessFile(engine.config.PROCESS_FILE_NAME, "r");
                    //  Фиксируем данные по новому обрабатываемому файла в конфигурационном data-файле
                    engine.dataFileOperations.setInode(processFileInode);
                    engine.dataFileOperations.setFilePointer(0L);

                } else {

                    // inode сохраненное в data-файле идентично inode реального файла. Т.е. мы имеем дело с одним и тем же файлом, тогда и сейчас.
                    // Если размер реального обрабатываемого файла резко уменьшился(ротация подразумевает уменьшение размера файла до нуля) => имеем факт ротации
                    long processFileSize = Files.size(Paths.get(engine.config.PROCESS_FILE_NAME));
                    if ( engine.dataFileOperations.getFilePointer() > processFileSize ) {

                        engine.internalLog.add("The file size being proceeed has decreased. File pointer saved value: " + engine.dataFileOperations.getFilePointer() + "  Real file size: " + processFileSize );
                        //  Мы стопроцентно знаем, что размер файла уменьшился. Считаем, что он был усечен до нуля, именно так бывает при ротации Значит, начинаем читать файл с самого начала.
                        engine.processFile.seek(0L);
                        engine.dataFileOperations.setFilePointer(0L);
                    }

                }

                // --- Отладка ---
                if (engine.config.DEBUG) System.out.println("FileRotationControl.verify()  helpService.getInode(engine.config.PROCESS_FILE_NAME) AFTER: " + helpService.getInode(engine.config.PROCESS_FILE_NAME));
                if (engine.config.DEBUG) System.out.println("FileRotationControl.verify()  engine.dataFileOperations.getInode() AFTER: " + engine.dataFileOperations.getInode());
                if (engine.config.DEBUG) System.out.println("FileRotationControl.verify()  engine.dataFileOperations.getFilePointer() AFTER: " + engine.dataFileOperations.getFilePointer());
                if (engine.config.DEBUG) System.out.println("FileRotationControl.verify()  engine.processFile.getFilePointer() AFTER: " + engine.processFile.getFilePointer());
            }

            //  Сбрасываем флаг и снова запускаем цикл ожидания, после которого флаг будет поднят
            flag.setValue(false);
            flag.changeValueAfter(engine.config.FILE_ROTATION_CONTROL_PERIOD);
        }
    }

}
