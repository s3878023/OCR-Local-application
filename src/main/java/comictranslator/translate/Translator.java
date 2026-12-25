package comictranslator.translate;

import comictranslator.page.Languages;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Turns the text of one page into another language. Kept as an interface so the translation service can be swapped. */
public interface Translator {
    /**
     * @param bubbles the page's text in reading order, so the translator can use the whole page as context
     * @param glossary fixed translations of names, for example 萝卜头 to Carrot
     * @return one translation per bubble, in the same order
     */
    List<String> translate(List<String> bubbles, Languages languages, Map<String, String> glossary) throws IOException, InterruptedException;
}
