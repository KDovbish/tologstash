package dk.tools.tologstash;

import java.io.IOException;

/**
 * Частина двигуна: Клас для роботи з data-файлом(пам'ять додатка)
 * <p>
 * В конфигурационном data-файле храниться inode текущего обрабатываемого файла и позиция файлового указателя
 * с которого нужно начинать очередное чтение.<br>
 * Важно! Как и в других классах, частях движка, класс работает с переменными, определяемыми внутри основного класса движка Engine.
 * В данном случае, речь идет об открытом файловом дескрипторе data-файла.
 * </p>
 */
class DataFile {

    private final int OFFSET_INODE = 0;
    private final int OFFSET_FILEPOINTER = 8;

    private Engine engine;

    DataFile(Engine engine) {
        this.engine = engine;
    }

    /**
     * Отримати значення inode, збережене у data-файлі
     * @return inode
     * @throws IOException Люба помилка IO
     */
    long getInode() throws IOException {
        engine.dataFile.seek(OFFSET_INODE);
        return engine.dataFile.readLong();
    }

    /**
     * Зберегти значення inode у data-файлі
     * @param inode Значення inode для збереження
     * @throws IOException Люба помилка IO
     */
    void setInode(long inode) throws IOException {
        engine.dataFile.seek(OFFSET_INODE);
        engine.dataFile.writeLong(inode);
    }

    /**
     * Получить значение файлового указателя, сохраненное в data-файде
     * @return inode
     * @throws IOException Люба помилка IO
     */
    long getFilePointer() throws IOException {
        engine.dataFile.seek(OFFSET_FILEPOINTER);
        return engine.dataFile.readLong();
    }

    /**
     * Сохранить значение файлового указателя в data-файле
     * @param filePointer Значение файлового указателя для сохранения
     * @throws IOException Люба помилка IO
     */
    void setFilePointer(long filePointer) throws IOException {
        engine.dataFile.seek(OFFSET_FILEPOINTER);
        engine.dataFile.writeLong(filePointer);
    }

}
