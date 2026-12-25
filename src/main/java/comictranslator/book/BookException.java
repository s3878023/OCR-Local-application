package comictranslator.book;

import java.io.IOException;

/** A problem with a comic file. The message is written for the reader and can be shown as it is. */
public final class BookException extends IOException {
    public BookException(String message) {
        super(message);
    }

    public BookException(String message, Throwable cause) {
        super(message, cause);
    }
}
