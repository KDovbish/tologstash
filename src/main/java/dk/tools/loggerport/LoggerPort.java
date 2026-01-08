package dk.tools.loggerport;

/**
 * Інтерфейс порта логування
 */
public interface LoggerPort {
    /**
     * Записати повідомлення до порта логування
     * @param s Повідомлення
     */
    void add(String s);
}
