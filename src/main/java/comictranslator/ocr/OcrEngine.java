package comictranslator.ocr;

import java.awt.image.BufferedImage;
import java.util.List;

/** Finds and reads the text on a comic page. Kept as an interface so the engine can be swapped. */
public interface OcrEngine extends AutoCloseable {
    List<TextLine> read(BufferedImage page) throws Exception;

    @Override
    void close() throws Exception;
}
