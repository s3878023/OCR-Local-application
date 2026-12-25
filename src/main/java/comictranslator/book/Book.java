package comictranslator.book;

import java.io.IOException;

/** An opened comic. Pages are loaded one at a time, so large books don't fill the memory. */
public interface Book extends AutoCloseable {
    String title();

    int size();

    String pageName(int index);

    PageImage load(int index) throws IOException;

    @Override
    default void close() throws IOException {}
}
