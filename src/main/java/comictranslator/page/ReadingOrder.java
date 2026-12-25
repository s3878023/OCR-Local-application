package comictranslator.page;

/** Which bubble comes first when several sit side by side. */
public enum ReadingOrder {
    AUTOMATIC("Automatic"),
    LEFT_TO_RIGHT("Left to right"),
    RIGHT_TO_LEFT("Right to left"),
    VERTICAL_SCROLL("Vertical scroll");

    private final String label;

    ReadingOrder(String label) {
        this.label = label;
    }

    /** Pages with mostly vertical text read right to left, and very tall pages are scrolling strips. */
    public ReadingOrder resolve(boolean mostlyColumns, double pageWidth, double pageHeight) {
        if (this != AUTOMATIC) return this;
        if (pageHeight > pageWidth * 2.2) return VERTICAL_SCROLL;
        return mostlyColumns ? RIGHT_TO_LEFT : LEFT_TO_RIGHT;
    }

    @Override
    public String toString() {
        return label;
    }
}
