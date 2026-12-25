package comictranslator.page;

import static org.junit.jupiter.api.Assertions.*;

import comictranslator.ocr.RotatedBox;
import comictranslator.ocr.TextLine;
import java.util.List;
import org.junit.jupiter.api.Test;

class BubbleGrouperTest {
    private static TextLine line(String text, double x, double y, double w, double h) {
        return new TextLine(new RotatedBox(x + w / 2, y + h / 2, w, h, 0), text, 1);
    }

    private static List<String> texts(List<TextLine> lines, ReadingOrder order) {
        return BubbleGrouper.group(lines, order).stream().map(Bubble::text).toList();
    }

    @Test
    void joinsRowsTopToBottomAndPiecesLeftToRight() {
        var lines = List.of(line("C", 110, 135, 150, 25), line("B", 165, 100, 150, 25), line("A", 100, 101, 60, 25));
        assertEquals(List.of("ABC"), texts(lines, ReadingOrder.LEFT_TO_RIGHT));
    }

    @Test
    void readsColumnsRightToLeft() {
        var lines = List.of(line("B", 100, 100, 30, 200), line("A", 140, 100, 30, 120));
        assertEquals(List.of("AB"), texts(lines, ReadingOrder.RIGHT_TO_LEFT));
    }

    @Test
    void keepsNeighbouringBubblesApartAndOrdersThem() {
        var lines = List.of(line("right", 500, 100, 100, 25), line("left", 100, 110, 100, 25), line("below", 100, 600, 100, 25));
        assertEquals(List.of("left", "right", "below"), texts(lines, ReadingOrder.LEFT_TO_RIGHT));
        assertEquals(List.of("right", "left", "below"), texts(lines, ReadingOrder.RIGHT_TO_LEFT));
        assertEquals(List.of("right", "left", "below"), texts(lines, ReadingOrder.VERTICAL_SCROLL));
    }

    @Test
    void knowsWhichTextNeedsTranslating() {
        var bubbles = BubbleGrouper.group(List.of(line("WARNING 33", 0, 0, 100, 25), line("喂!", 0, 300, 100, 25)), ReadingOrder.LEFT_TO_RIGHT);
        assertFalse(Language.CHINESE.matches(bubbles.get(0).text()));
        assertTrue(Language.CHINESE.matches(bubbles.get(1).text()));
        assertTrue(Language.FRENCH.matches(bubbles.get(0).text()));
        assertTrue(Language.JAPANESE.matches("ドキドキ"));
    }

    @Test
    void joinsWordsTheWayTheLanguageIsWritten() {
        var lines = List.of(line("Bonjour mon", 100, 100, 150, 25), line("ami, c'est for-", 100, 130, 150, 25), line("midable!", 100, 160, 150, 25));
        var bubble = BubbleGrouper.group(lines, ReadingOrder.LEFT_TO_RIGHT).getFirst();
        assertEquals("Bonjour mon ami, c'est formidable!", bubble.text(Language.FRENCH));
    }
}
