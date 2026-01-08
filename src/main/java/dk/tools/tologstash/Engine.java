package dk.tools.tologstash;

import dk.tools.loggerport.LoggerPort;
import dk.tools.loggerport.ToFileLogger;
import dk.util.HelpService;
import dk.util.Waiting;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.concurrent.TimeUnit;

/**
 * Двигун, призначений для вичитування рядків логу та надсилання вичитаних повідомлень на логстеш
 * <p>
 *     <b>Частини двигуна</b>
 *     <ul>
 *         <li>Конфігурація двигуна: {@link Configuration}</li>
 *         <li>"Пам'ять" двигуна: {@link DataFile}</li>
 *         <li>Контроль ротації (перейменування або усічення) файлу для обробки: {@link FileRotationControl}</li>
 *         <li>Механізм вичитування рядків з файлу та відправки їх до логстеша: {@link Harvester}</li>
 *     </ul>
 */
public class Engine {

    /** Ссылка на объект, хранящий всю конфигурацию движка */
    Configuration config;
    /** Дескриптор файла для обработки */
    RandomAccessFile processFile;

    /** Ссылка на объект для вычитки строк из файла для обработки */
    Harvester harvester;
    /** Ссылка на объект, содержаций методы для удобной работы с "памятью" движка */
    DataFile dataFileOperations;
    /** Ссылка на объект, контролирующий ротацию файла для обработки(переименование или усечение) */
    FileRotationControl fileRotationControl;

    /** Указывает на объект, реализующий внутреннее логирование модуля */
    LoggerPort internalLog;

    /** Дескриптор файла "память движка"*/
    RandomAccessFile dataFile;

    /** Объект, который реализует таймауты ожидания, в случае если файл для обработки отсутствует */
    Waiting waiting = new Waiting();

    /**
     * Конструктор движка
     * @param config Объект типа {@link Configuration}, описывающий необходимую конфигурацию движка
     * @throws IOException Любые ошибки ввода/вывода
     * @throws NoSuchFieldException Проблемы с доступностью полей при использовании рефлексии
     * @throws IllegalAccessException Проблемы при использовани рефлексии
     */
    public Engine(Configuration config) throws IOException, NoSuchFieldException, IllegalAccessException {
        //  Сохраняется ссылка на конфигурацию с которой будет работать движок
        this.config = config;

        //  Инициируется внутренний лог программы
        internalLog = new ToFileLogger(config.INNER_LOG_FILE_NAME);


        //  Открывается по чтению файл для обработки(~ catalina.out)
        //  В случае если файл не существует, будут делаться таймаут ожидания и затем повторная попытка открытия.
        //  Таймауты, определенные в PROCESS_FILE_OPEN_ATTEMPT_TIMEOUT, должны быть "разумны". Думаю, что если, например,
        //  не указать в качестве последнего таймаута "бесконечный таймаут" типа "900/0", то логика ниже войдет в бесконечный цикл
        //  без пауз и, вполне возможно, может загрузить процессор.
        waiting.init(config.PROCESS_FILE_OPEN_ATTEMPT_TIMEOUT);
        for (;;) {
            try {
                processFile = new RandomAccessFile(config.PROCESS_FILE_NAME, "r");
                break;
            } catch (FileNotFoundException e) {
                internalLog.add("File not found: " + config.PROCESS_FILE_NAME);
                waiting.doWait();
            }
        }


        //  Инициализация конфигурационного data-файла(памяти программы)
        //  Создается объект для работы с конфигурационным data-файлом
        dataFileOperations = new DataFile(this);
        //  Читаем inode обрабатываемого файла
        long processFileInode = new HelpService().getInode(config.PROCESS_FILE_NAME);

        //  Либо перемещаем указатель обрабатываемого файла на позицию, которая сохранена в data-файле, если таковой файл существует
        //  Либо создаем data-файл со стартовыми значениями
        if (Files.exists(Paths.get(config.DATA_FILE_NAME))) {
            //  Если data-файл существует...
            //  Открываем data-файл
            dataFile = new RandomAccessFile(config.DATA_FILE_NAME, "rw");
            //  Сравниваем inode, сохраненный в data-файле и inode текущего обрабатываемого файла
            if (dataFileOperations.getInode() == processFileInode) {
                //  В data-файле сохранена текущая позиция текущего обрабатываемого файла. Перемещаемся на нее...
                processFile.seek(dataFileOperations.getFilePointer());
            } else {
                //  Сейчас мы работаем с новым файлом, не с тем, который зафиксирован в data-файле.
                //  Фиксируем информацию по текущему обрабатываемому файлу.
                dataFileOperations.setInode(processFileInode);
                dataFileOperations.setFilePointer(0);
            }
        } else {
            //  Если data-файл не существует...
            //  Создаем data-файл
            dataFile = new RandomAccessFile(config.DATA_FILE_NAME, "rw");
            //  Прописываем информацию по текущему обрабатываемому файлу
            dataFileOperations.setInode(processFileInode);
            dataFileOperations.setFilePointer(0);
        }

        //  Создается объект, который будет вычитавать данные из файла и отправлять их на логстеш
        harvester = new Harvester(this);
        //  Создается объект, который будет контролировать переименование файла и уведомлять о факте переименования программу
        fileRotationControl = new FileRotationControl(this);
    }

    /**
     * Запуск движка
     * @throws IOException Любые ошибки ввода вывода
     * @throws InterruptedException Генерируется в случае прерывания ожидания, реализованного внутри метода
     * @throws NoSuchFieldException Проблемы с доступностью полей при использовании рефлексии
     * @throws IllegalAccessException Проблемы при использовани рефлексии
     */
    public void run() throws IOException, InterruptedException, NoSuchFieldException, IllegalAccessException {
        //  Запускаем процесс, который будет самостоятельно, через заданные промежутки времени
        fileRotationControl.run();

        while (true) {
            harvester.read();
            fileRotationControl.verify();

            TimeUnit.SECONDS.sleep(config.BETWEEN_READ_PAUSE);
        }
    }

}
