package dk.tools.loggerport;

import java.io.*;
import java.time.LocalDateTime;

/**
 * Реалізація внутрішнього логера для виводу лога до файла
 */
public class ToFileLogger implements LoggerPort {

    private PrintWriter file;

    public ToFileLogger(String logFileName) throws IOException {
        //  Я хотел использовать конструкцию инициализации дескриптора файла с немедленным сбросом
        //  выводимой информации в файл - autoFlush=true(второй параметр).

        //  PrintWriter(Writer, boolean)

        //  Writer <- PrintWriter
        //  Writer <- OutputStreamWriter <- FileWriter

        //  PrintWriter - печать форматированного представления объектов в текстовый поток
        //  Writer - абстрактный класс для записи символьных потоков
        //  OutputStreamWriter - "мост" от символьных потоков к байтовым потокам
        //  FileWriter - удобный класс для записи символьных файлов
        file = new PrintWriter(new FileWriter(logFileName, true), true);
    }

    @Override
    public void add(String s) {
        file.println(LocalDateTime.now() + "  " + s);
    }

}
