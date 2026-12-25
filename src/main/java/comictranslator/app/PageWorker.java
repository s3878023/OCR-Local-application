package comictranslator.app;

import comictranslator.page.PageText;
import comictranslator.page.ReadingOrder;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.function.Consumer;

/** The slow work behind the window. Always called from a background thread. */
public interface PageWorker extends AutoCloseable {
    /** Reads and translates a page. onText receives the Chinese as soon as it is known, before the translation. */
    PageText process(BufferedImage page, ReadingOrder order, Map<String, String> glossary, Consumer<PageText> onText) throws Exception;

    /** Reads and translates one area drawn by hand. */
    PageText.Item processArea(BufferedImage page, Rectangle2D area, Map<String, String> glossary) throws Exception;

    String translate(String chinese, Map<String, String> glossary) throws Exception;

    @Override
    void close();
}
