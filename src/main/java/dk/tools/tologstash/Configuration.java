package dk.tools.tologstash;

import dk.util.BufferedReaderFileWithComments;
import lombok.Getter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Частина двигуна: Об'єкт цього класу буде зберігати абсолютно усі конфігураційні налаштування двигуна.
 * <br><br>
 * Основный принцип в том, чтобы каждый параметр конфигурации имел дефолтные настройки, т.е. был бы всегда, хоть как то, разумно инициализирован.
 * Изменить дефолтные настройки можно двумя способами: либо создавать объект используя конструктор с параметром в виде имени конфигурационного файла
 * либо, после создания "дефолтного" объекта, вызвать метод readFromFile(). И то и другое перезапишет значения тех параметров, которые указаны в конфигурационном
 * файле и которые пользователь желает поменять.
 * <br><br>
 *
 * Вариант 1:
 * <pre>
 * //  Сначала создается объект, хранящий дефолтную конфигурацию. Затем, его параметры перезаписываются из конфигурационного файла.
 * //  В конфигурационном файле могут быть заданы как все параметры, так и их часть. Соответственно, дефолтные значения могут быть
 * //  изменены не по всем параметрам.
 * Configuration config = new Configuration("tologstash.cfg");
 * </pre>
 *
 * Вариант 2:
 * <pre>
 * //  Создается объект хранящий дефолтную конфигурацию.
 * Configuration config = new Configuration();
 * //  Из конфигурационного файла вычитываются значения параметров, которые явно задал пользователь и эти параметры обновляются в объекте.
 * //  Параметры, которые не используются в конфигурационном файле, остаються дефолтными.
 * config.readFromFile("tologstash.cfg");
 * </pre>
 *
 * Примечание(логика работы класса):<br>
 * Класс является публичным, т.е. его экзмепляры будут способны создавать внешние клиенты. И это вполне логично, поскольку
 * конфигурацию модуля нужно создать(возможно, потом изменить), чтобы модуль, используя ее, заработал. См. выше.
 * Однако переменные, в которых хранятся значения параметров конфигурации имеют <u>уровень доступа пакета</u>, т.е. напрямую они будут
 * недоступны внешним клиентам. Работать(прописать, изменить) с этими значениями внешний клиент может только через файл конфигурации.
 */

public class Configuration {

    /** Включение/Отключение отладочных сообщений */
    boolean DEBUG = false;

    /** Файл, который будет подвергаться обработке */
    String PROCESS_FILE_NAME = "catalina.out";

    /** Кодировка файла, который будет подвергаться обработке */
    String PROCESS_FILE_CHARSET_NAME = "UTF-8";

    /**
     * Таймауты при попытках открытия файла для обработки.
     * <p> Розклад таймаутів за замовченням:
     * <ol>
     *     <li>По 15 секунд четыре раза</li>
     *     <li>По 60 секунд пять раз</li>
     *     <li>По 300 секунд(5 минут) шесть раз </li>
     *     <li>По 900 секунд(15 минут) постоянно</li>
     * </ol>
     */
    String[] PROCESS_FILE_OPEN_ATTEMPT_TIMEOUT = {"15/4", "60/5", "300/6", "900/0"};


    /** Максимальное количество строк, которые могут быть вычитаны из catalina.out за один раз */
    int MAX_NUMBER_LINE_FOR_READ = 5;
    /** Пауза в секундах между чтениями */
    long BETWEEN_READ_PAUSE = 15;


    /** Из лога, для отправки на логстеш, выбираются только строки, соответствующие данному регулярному выражению */
    String MAIN_FILTER_REGEXP = ".+";

    /**
     * Максимальное количество строк, которое нужно прочитать после найденной значащей строки(значащая строка - строка, соответствующая
     * основному фильтру) и проанализировать на соответствие с регулярными выражениями из {@link #AFTER_SIGNIFICANT_LINE_NOT_ADD}.
     * Если строка не подпадает ни под одно из этих выражений, добавить ее к найденной значащей строке. Если подпадает, то
     * эта строка должна уже рассматриваться как "стандартная", т.е. для нее должен быть уже задействован основной алгорим анализа
     * с использованием основного фильтра.
     */
    int AFTER_SIGNIFICANT_LINE_MAX_NUMBER_LINE_FOR_READ = 5;

    /**
     * После того как обнаружена значащая строка, т.е. строка, подпадающая под основной фильтр, начинаем читать последующие строки
     * и добавлять их в конец значащей строки, но только в том случае, когда они не подпадают ни под одно из регулярных выражений,
     * прописанных в этой переменной.
     */
    String[] AFTER_SIGNIFICANT_LINE_NOT_ADD = {".+\\sTRACE\\s.+", ".+\\sDEBUG\\s.+", ".+\\sINFO\\s.+", ".+\\sWARN\\s.+", ".+\\sERROR\\s.+"};


    /**
     * Имя "внутреннего" лога программы
     * <p>
     * Сюда будет логироваться то, что будет делать непосредственно эта программа.
     * Logback для этой цели использовать не представляется возможным. Logback будет заниматься отправкой того, что найдет
     * в обрабатываемом файле({@link #PROCESS_FILE_NAME}).
     * </p>
     */
    String INNER_LOG_FILE_NAME = "catalina_to_logstash.log";

    /** Имя конфигурационного data-файла, который будет памятью программы */
    String DATA_FILE_NAME = "catalina_to_logstash.data";

    /** Период, в секундах, проверки переименования обрабатываемого файла */
    int FILE_ROTATION_CONTROL_PERIOD = 30;

    /** Адрес логстеша */
    @Getter
    String LOGSTASH_ADDR = "";


    /**
     * Конструктор.
     * <p>
     *     Создается движок с параметрами заданными по умолчанию в классе Configuration.
     * </p>
     */
    public Configuration() {

    }

    /**
     * Конструктор.
     * <p>
     *     Создается движок с параметрами, заданными пользователем через конфигурационный файл.
     * </p>
     * @param fileName Имя конфигурационного файла.
     */
    public Configuration(String fileName) {
        readFromFile(fileName);
    }


    /**
     * Вычитка, разбор, присвоение соответствующим переменным значений параметров движка из конфигурационного файла.
     * @param fileName Имя конфигурационного файла.
     */
    public void readFromFile(String fileName) {
        //  В случае любых ошибок ввода/вывода пользователю на консоль об этом будет уведомление,
        //  а значения параметров, в подобной ситуации, будут по дефолту.
        try {

            BufferedReaderFileWithComments file = new BufferedReaderFileWithComments(fileName);

            String line;
            String key, value;
            int seperatorPosition;
            List<String> after_significant_line_not_add_List = new ArrayList<>();
            while ( (line = file.readLine()) != null ) {
                if ( (seperatorPosition = line.indexOf("=")) != -1 ) {

                    key = line.substring(0, seperatorPosition).toLowerCase().trim();
                    value = line.substring(seperatorPosition + 1).trim();

                    switch (key) {
                        case "debug": DEBUG = Boolean.parseBoolean(value); break;
                        case "process_file_name": PROCESS_FILE_NAME = value; break;
                        case "inner_log_file_name": INNER_LOG_FILE_NAME = value; break;
                        case "main_filter_regexp": MAIN_FILTER_REGEXP = value; break;
                        case "data_file_name": DATA_FILE_NAME = value; break;
                        case "max_number_line_for_read": MAX_NUMBER_LINE_FOR_READ = Integer.parseInt(value); break;
                        case "logstash_addr": LOGSTASH_ADDR = value; break;
                        case "after_significant_line_not_add": after_significant_line_not_add_List.add(value); break;
                    }

                }
            }

            if (after_significant_line_not_add_List.size() > 0) {
                AFTER_SIGNIFICANT_LINE_NOT_ADD = after_significant_line_not_add_List.toArray(new String[0]);
            }

        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
