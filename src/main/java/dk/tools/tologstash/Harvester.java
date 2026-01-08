package dk.tools.tologstash;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

import java.beans.beancontext.BeanContextChild;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Частина двигуна: Клас для читання файла для обробки та надсилання вичитанних повідомлень на логстеш
 */
class Harvester {

    final static Logger logger = LoggerFactory.getLogger(Harvester.class);

    /* private */ Engine engine;

    Harvester(Engine engine) {
        this.engine = engine;
    }

    /**
     * Произвести вычитку строк лога(сообщений) из файла для обрабатки и отправку полученных сообщений на логстеш
     * @throws IOException Любые ошибки ввода/вывода
     */
    void read() throws IOException {

        //  --- Отладка ---
        if (engine.config.DEBUG) System.out.println("Harvester.read()  engine.processFile.getFilePointer() before read: " + engine.processFile.getFilePointer());
        if (engine.config.DEBUG) System.out.println("Harvester.read()  engine.dataFileOperations.getFilePointer() before read: " + engine.dataFileOperations.getFilePointer());
        if (engine.config.DEBUG) System.out.println("Harvester.read()  engine.processFile.getFD().valid(): " + engine.processFile.getFD().valid());
        if (engine.config.DEBUG) System.out.println("Harvester.read()  engine.processFile.getChannel().size(): " + engine.processFile.getChannel().size());
        if (engine.config.DEBUG) System.out.println("Harvester.read()  engine.processFile.getChannel().isOpen(): " + engine.processFile.getChannel().isOpen());

        String s, addS;
        Level logLevel;
        int readLineCnt = 0;    //  прочитано строк
        int sentLineCnt = 0;    //  отправлено на логстеш строк
        for (int i = 0; i <= engine.config.MAX_NUMBER_LINE_FOR_READ - 1; i++) {
            //  Читаем строку из лога. Если обнаружен конец файла(readLine() вернул null), то дальше не читаем
            if ( (s = readLine()) == null ) break;

            //  --- Временно. Отладка ---
            //System.out.println(i + ":  s: " + "\"" + s + "\"");

            readLineCnt++;

            //  Если вычитанная строка подпадает под основной фильтр...
            if (s.matches(engine.config.MAIN_FILTER_REGEXP)) {

                //  Если вычитанная строка имеет внутри себя уровень логирования...
                if ( (logLevel = recognizeLogLevel(s)) != null ) {

                    //  Итак, вычитанная строка подходит под определение основной/значащей строки: она отвечает основному фильтру
                    //  и имеет внутри себя уровень логирования.
                    //  Проверяем и вычитываем возможные дополнительные строки этого сообщения, т.е. строки, которые не подпадают
                    //  ни под одно из регулярных выражений в массиве AFTER_SIGNIFICANT_LINE_NOT_ADD.
                    if ( (addS = readAddLine()).length() > 0 ) {
                        //  Добавляем вычитанные дополнительные строки к основной строке только в случае если дополнительные
                        //  строки не пустая строка. Добавление идет через системный разделитель строк, т.е. полностью имитируется
                        //  вид реального лога.
                        s = s + System.lineSeparator() + addS;
                    }

                    //  Отсылка сообщения на логстеш
                    switch (logLevel) {
                        case TRACE: logger.trace(s); break;
                        case DEBUG: logger.debug(s); break;
                        case INFO: logger.info(s); break;
                        case WARN: logger.warn(s); break;
                        case ERROR: logger.error(s); break;
                    }

                    //  --- Временно. Отладка ---
                    //System.out.println(s);

                    //  Увеличиваем счетчик отправленных строк.
                    //  Следует помнить, что если вдруг, в перечислении org.slf4j.event.Level появится новый уровень логирования, то
                    //  метод recognizeLogLevel(), являясь полностью универсальным для перечисления Level(т.е. этот метод не нужно
                    //  модифицировать при добавлении нового уровня в перечисление), сможет распознать новый уровень логирования
                    //  в строке. Но при этом, если будет добавлен новый уровень логирования, для того чтобы прошла отправка на логстеш,
                    //  нужно модифицировать свитч выше. Если этого не сделать, счетчик отправки увеличиться без отправки, а это не норм.
                    //  Но, думаю, что такая ситуация маловероятна, тем более, что в классе Logger, на текущий момент,
                    //  прописаны только методы логирования trace(), debug(), info(), warn(), error(). А они все есть в свиче.
                    sentLineCnt++;

                }

                //  Если в строке, которая подпала под основной фильтр, нет прописанного уровня логирования, данный алгоритм
                //  игнорирует отправку такой строки на логстеш
            }
        }

        //  Сохраняем текущую позицию указателя обрабатываемого файла в data-файле
        engine.dataFileOperations.setFilePointer(engine.processFile.getFilePointer());

        //  --- Отладка ---
        if (engine.config.DEBUG) System.out.println("Harvester.read()  engine.processFile.getFilePointer() after read: " + engine.processFile.getFilePointer());
        if (engine.config.DEBUG) System.out.println("Harvester.read()  engine.dataFileOperations.getFilePointer() after read: " + engine.dataFileOperations.getFilePointer());

        if (readLineCnt > 0 ) {
            engine.internalLog.add("Read: " + readLineCnt + "  Sent: " + sentLineCnt);
        }

    }


    /**
     * Распознать наличие уровня логирования в строке
     * @param s Анализируемая строка
     * @return Уровень логирования, который присутствует в строке либо null, в случае его отсутствия
     */
    Level recognizeLogLevel(String s) {

        for(Level logLevel : Level.values()) {
            if (s.matches(".*\\s" + logLevel + "\\s.*")) return logLevel;
        }
        return null;
    }


    /**
     * Вычитать дополнительные строки сообщения после основной строки сообщения.
     * <p>
     * Речь идет о реализации механизма работы с сообщениями, состоящими из нескольких строк. Классическим примером таких сообщений
     * являются сообщения уровня ERROR(строка сообщения, основная строка) с последующим выводом описания исключения(дополнительные строки,
     * которые не фиксируются как сообщения определенного уровня, но явно относятся к основной строке).
     * <p>
     * Допустимое количество дополнительных строк для вычитки определяется переменной {@link Configuration#AFTER_SIGNIFICANT_LINE_MAX_NUMBER_LINE_FOR_READ AFTER_SIGNIFICANT_LINE_MAX_NUMBER_LINE_FOR_READ}<br>
     * Дополнительные строки - это все строки, которые не подпадают под регулярные выражения прописанные в массиве {@link Configuration#AFTER_SIGNIFICANT_LINE_NOT_ADD AFTER_SIGNIFICANT_LINE_NOT_ADD}
     * <p>
     * Следует помнить, что данный метод не возращает null, как признак конца файла. Привелегия анализа конца файла лежит исключительно на
     * основном цикле чтения в методе {@link #read()}. Метод readAddLine() всегда возвратит строку, которую нужно добавить к основному сообщению, пусть
     * даже эта строка пустая.
     * <p>
     * Метод начинает работать с текущим положением файлового указателя в обрабатываемом файле и, по завершении работы метода,
     * файловый указатель должен быть установлен в положение, с которого должен продолжать читать основной цикл в методе {@link #read()}.
     * @return Все вычитанные дополнительные строки в виде единой строки с разделителями строк
     * @throws IOException Люба помилка IO
     */
    /* private */ String readAddLine() throws IOException {

        String addStr = "";

        long processFilePos;
        String s;
        for (int i = 1; i <= engine.config.AFTER_SIGNIFICANT_LINE_MAX_NUMBER_LINE_FOR_READ; i++) {

            //  Запоминаем позицию файлового указателя
            processFilePos = engine.processFile.getFilePointer();
            //  Читаем строку.
            //  В случае, если обнаружен конец файла, прерываем цикл и отдаем пользователю, то что уже успели собрать.
            //  Основной цикл чтения в методе read() сделает очередное чтение, обнаружит этот же конец файла...
            if ( (s = readLine()) == null ) break;
            //  Итак, строка вычитана. Соответствует ли она паттерну дополнительной строки?
            if (isThisAdditionalLine(s)) {
                //  Если да, то накапливаем/собираем эти дополнительные строки в одной переменной
                addStr = addStr + s + System.lineSeparator();
            } else {
                //  Если нет, то эта "не дополнительная" строка должна быть вычитана и повторно проанализирована основным
                //  циклом чтения в методе read(). Поэтому, возвращаем файловый указатель в положение, какое было у него
                //  перед чтением этой строки.
                //  Процесс вычитки дополнительных строк прекращаем. Отдаем то что собрали.
                engine.processFile.seek(processFilePos);
                break;
            }

        }

        return addStr;
    }

    /**
     * Проверить соответствует ли строка шаблонам дополнительной строки.
     * @param s Анализируемая строка.
     * @return true/false
     */
    /* private */ boolean isThisAdditionalLine(String s) {

        //  Если строка соответствует любому из регулярных выражений из массива AFTER_SIGNIFICANT_LINE_NOT_ADD, значит это
        //  не дополнительная строка. Поэтому идет инвертирование результата.
        //  В массиве заданы условия, т.е. ограничивающие факторы, для определения дополнительных строк. Если массив
        //  пустой, значит этих ограничивающих факторов нет и значит любая строка может считаться дополнительной. Если массив
        //  пустой, значит стрим возратит false. Инверсия вернет true.
        return ! Arrays.stream(engine.config.AFTER_SIGNIFICANT_LINE_NOT_ADD).anyMatch(e -> s.matches(e));

    }


    /**
     * Читаем строку из файла с произвольным доступом
     * @return Строка либо null, в случае достижения конца файла
     * @throws IOException Люба помилка IO
     */
    /* private */ String readLine() throws IOException {

        //  Список, куда будут складываться прочитанные байты строки
        List<Byte> list = new ArrayList<>();
        //  Байт, который вычитывается
        byte b;
        boolean eof = false;

        try {
            //  Читаем байты пока не встретиться 0x0A(перевод строки)
            while ( (b = engine.processFile.readByte()) != 0x0A ){
                list.add(b);
            }
        } catch (EOFException e) {
            //  В случае если обнаружен конец файла, цикл чтения прекращается
            eof = true;

            //  --- Отладка ---
            if (engine.config.DEBUG) e.printStackTrace();
        }

        //  Случай: <0A EOF>, т.е. первое же чтение обнаружило символ конца строки и дальнейшее чтение было прервано
        if (eof == false && list.size() == 0) return "";
        //  Случай: <EOF>, т.е. первая же попытка чтения обнаружила конец файла
        if (eof == true && list.size() == 0) return null;

        //  Дальше фактически рассматриваются все возможные случаи, когда list.size()>0...
        //  Случай <Строка 0D 0A> метод отдаст Строка
        //  Случай <Строка EOF> метод отдаст Строка, но внешний цикл еще раз вызовает этот метод, чтобы обнаружить EOF

        //  Анализ ситуации <...строка...>0x0D0x0A (конец строки на Windows)
        //  Если в файле в конце вычитанных байтов была комбинация 0x0D0x0A, то байт 0x0D будет сохранен в конце списка байтов.
        //  Помним, что для нас байт 0x0A - это признак конца строки. См. логику цикла чтения байтов выше.
        //  Убираем служебный байт 0x0D из конца списка вычитанных байтов.
        if (list.get(list.size() - 1) == 0x0D) {
            list.remove(list.size() - 1);
        }

        //  Преобразуем список Byte в массив byte
        byte[] arr = new byte[list.size()];
        for (int i = 0; i <= list.size() - 1; i++) {
            arr[i] = list.get(i);
        }

        //  Преобразуем массив байтов в строку, предполагая, что байты в массиве - это байты символов в кодировке UTF-8.
        //  (Дефолтное значение для PROCESS_FILE_CHARSET_NAME - это UTF-8)
        //  Отдаем строку. Помним, что внутри у нее кодировка уже не UTF-8, а UTF-16, поскольку строки в java кодируются
        //  именно в UTF-16.
        //  В данном случае, конструктору String было дано указание воспринимать байты в массиве как символы, закодированные в UTF-8 и, зная это,
        //  конструктор преобразовал полученные символы в символы java-строки в UTF-16.
        return new String(arr, Charset.forName(engine.config.PROCESS_FILE_CHARSET_NAME));

    }

}
