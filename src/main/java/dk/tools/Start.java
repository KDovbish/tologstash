package dk.tools;

import dk.tools.tologstash.Configuration;
import dk.tools.tologstash.Engine;
import org.apache.commons.cli.*;

import java.io.IOException;

public class Start {
    public static void main(String[] args) throws IOException, InterruptedException, NoSuchFieldException, IllegalAccessException {

        CommandLine commandLine;
        Configuration config;

        //  Определение и разбор параметров командной строки
        Options options = new Options()
                .addOption(Option.builder("c").longOpt("configfile").hasArg(true).required(false).desc("configuration file").build())
                .addOption(Option.builder("h").longOpt("help").hasArg(false).required(false).desc("").build());


        //  Стандартная первичная обработка параметров командной строки, которые задал пользователь
        try {
            commandLine = new DefaultParser().parse(options, args);
        } catch (ParseException pe) {
            new HelpFormatter().printHelp("java -jar catalina_to_logstash.jar", "Parameters:", options, "", true);
            return;
        }

        //  Если пользователь запросил помощь через параметр -h(--help)...
        if (commandLine.hasOption("help")) {
            new HelpFormatter().printHelp("java -jar catalina_to_logstash.jar", "Parameters:", options, "", true);
            return;
        }

        //  Инициализация движка: либо параметрами, заданными пользователем через конфигурационынй файл
        //  либо дефолтными, прописанными в коде класса Configuration
        if (commandLine.hasOption("configfile")) {
            config = new Configuration(commandLine.getOptionValue("configfile"));
        } else {
            config = new Configuration();
        }

        //  Записываем полученный от пользователя адрес логстеша в системную переменную, которую "видит" logback.xml
        if (config.getLOGSTASH_ADDR().isEmpty() == false) {
            System.setProperty("LOGSTASHADDR", config.getLOGSTASH_ADDR());
        }

        //  Запускаем движок...
        new Engine(config).run();

    }
}
