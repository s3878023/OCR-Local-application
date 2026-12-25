package comictranslator.ocr;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class PaddleOcrTest {
    @Test
    void readsEverySamplePage() throws Exception {
        try (var ocr = new PaddleOcr(Path.of("models/ocr"))) {
            for (var page : SamplePages.all()) {
                var score = Accuracy.score(page, ocr.read(page.image()));
                assertTrue(score.percent() >= 97, page.name() + " " + score);
                assertEquals(0, score.linesOutside(), page.name() + " found text in the artwork");
            }
        }
    }

    @Test
    void blankAndTinyPagesGiveNoText() throws Exception {
        try (var ocr = new PaddleOcr(Path.of("models/ocr"))) {
            assertEquals(List.of(), ocr.read(new BufferedImage(600, 900, BufferedImage.TYPE_INT_RGB)));
            assertEquals(List.of(), ocr.read(new BufferedImage(5, 5, BufferedImage.TYPE_INT_ARGB)));
        }
    }

    @Test
    void ignoresSparklesButKeepsShouts() {
        assertFalse(PaddleOcr.looksLikeText("*米+*****"));
        assertFalse(PaddleOcr.looksLikeText(" "));
        assertTrue(PaddleOcr.looksLikeText("!!!"));
        assertTrue(PaddleOcr.looksLikeText("……"));
        assertTrue(PaddleOcr.looksLikeText("让-人-佩-服！"));
    }

    @Test
    void measuresTiltedBox() {
        double a = Math.toRadians(20), c = Math.cos(a), s = Math.sin(a);
        var corners = java.util.stream.Stream.of(new double[] {-50, -10}, new double[] {50, -10}, new double[] {50, 10}, new double[] {-50, 10})
                .map(p -> new Point2D.Double(200 + p[0] * c - p[1] * s, 100 + p[0] * s + p[1] * c)).toList();
        var box = RotatedBox.around(corners);
        assertEquals(200, box.centerX(), 1e-6);
        assertEquals(100, box.centerY(), 1e-6);
        assertEquals(100, box.width(), 1e-6);
        assertEquals(20, box.height(), 1e-6);
        assertEquals(a, box.angle(), 1e-6);
        assertFalse(box.vertical());
    }

    @Test
    void keepsTheWideBlankInTheCharacterList() throws Exception {
        var characters = PaddleOcr.readCharacters(Path.of("models/ocr/rec/inference.yml"));
        assertEquals(18708, characters.size());
        assertTrue(characters.contains("\u3000"));
        assertTrue(characters.contains("'"));
    }
}
