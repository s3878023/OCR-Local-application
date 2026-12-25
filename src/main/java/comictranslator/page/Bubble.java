package comictranslator.page;

import comictranslator.ocr.TextLine;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.stream.Collectors;

/** Lines of text that belong together, in the order they are read. */
public record Bubble(Rectangle2D area, List<TextLine> lines) {
    public String text() {
        return lines.stream().map(TextLine::text).collect(Collectors.joining());
    }

    public boolean vertical() {
        return lines.stream().filter(TextLine::vertical).count() * 2 > lines.size();
    }

    /** The lines joined the way the language is written: with spaces, and words split over two lines made whole. */
    public String text(Language language) {
        if (!language.spaced()) return text();
        return lines.stream().map(l -> l.text().strip()).collect(Collectors.joining(" ")).replaceAll("(?<=\\p{L})- (?=\\p{L})", "");
    }
}
