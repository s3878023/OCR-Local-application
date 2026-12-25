package comictranslator.page;

import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

/** Everything known about the text on one page. This is what gets saved. */
public record PageText(List<Item> items) {
    /**
     * One speech bubble, caption or sound effect. "chinese" is the original text and "english" the translation, whatever the
     * languages: the names are part of the saved data. The translation is empty until there is one.
     */
    public record Item(double x, double y, double width, double height, boolean vertical, String chinese, String english, boolean edited) {
        public Rectangle2D area() {
            return new Rectangle2D.Double(x, y, width, height);
        }

        public static Item of(Bubble bubble, Language language) {
            var a = bubble.area();
            return new Item(a.getX(), a.getY(), a.getWidth(), a.getHeight(), bubble.vertical(), bubble.text(language), "", false);
        }

        public Item withEnglish(String text, boolean byHand) {
            return new Item(x, y, width, height, vertical, chinese, text, byHand);
        }

        public Item withChinese(String text) {
            return new Item(x, y, width, height, vertical, text, english, edited);
        }
    }

    public PageText {
        items = List.copyOf(items);
    }

    public PageText sorted(ReadingOrder order, double pageWidth, double pageHeight) {
        long columns = items.stream().filter(Item::vertical).count();
        return new PageText(BubbleGrouper.sort(items, Item::area, order.resolve(columns * 2 > items.size(), pageWidth, pageHeight)));
    }

    /** Replaces one item, or adds it when index is -1. A null item removes it. */
    public PageText with(int index, Item item) {
        var copy = new ArrayList<>(items);
        if (index < 0) copy.add(item);
        else if (item == null) copy.remove(index);
        else copy.set(index, item);
        return new PageText(copy);
    }

    public PageText withEnglish(List<String> english) {
        var copy = new ArrayList<Item>();
        for (int i = 0; i < items.size(); i++) copy.add(items.get(i).withEnglish(english.get(i), false));
        return new PageText(copy);
    }
}
