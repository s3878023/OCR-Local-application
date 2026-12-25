package comictranslator.app;

import comictranslator.page.Languages;
import comictranslator.page.PageText;
import comictranslator.page.ReadingOrder;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.function.Consumer;

/** The slow work behind the window. Always called from a background thread. */
public interface PageWorker extends AutoCloseable {
    /** Finds the original text on a page. May be called while another page is being translated. */
    PageText read(BufferedImage page, ReadingOrder order, Languages languages) throws Exception;

    PageText translate(PageText text, Languages languages, Map<String, String> glossary) throws Exception;

    /** Reads and translates a page. onText receives the original text as soon as it is known, before the translation. */
    default PageText process(BufferedImage page, ReadingOrder order, Languages languages, Map<String, String> glossary, Consumer<PageText> onText) throws Exception {
        PageText text = read(page, order, languages);
        onText.accept(text);
        return translate(text, languages, glossary);
    }

    /** Reads and translates one area drawn by hand. */
    PageText.Item processArea(BufferedImage page, Rectangle2D area, Languages languages, Map<String, String> glossary) throws Exception;

    String translate(String original, Languages languages, Map<String, String> glossary) throws Exception;

    /** The translators to choose from: the name to use, and the name to show. */
    default Map<String, String> translators() {
        return Map.of();
    }

    /** Used from the next translation on. */
    default void useTranslator(String name) {}

    @Override
    void close();
}
