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

    /** English signs and page numbers need no translation. */
    public boolean hasChinese() {
        return text().codePoints().anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN);
    }
}
