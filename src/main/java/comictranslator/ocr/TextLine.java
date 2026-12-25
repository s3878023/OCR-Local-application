package comictranslator.ocr;

/** One line (or vertical column) of text. Score runs from 0 (a guess) to 1 (certain). */
public record TextLine(RotatedBox box, String text, double score) {
    public boolean vertical() {
        return box.vertical();
    }
}
