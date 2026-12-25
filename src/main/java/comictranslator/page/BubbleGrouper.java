package comictranslator.page;

import comictranslator.ocr.RotatedBox;
import comictranslator.ocr.TextLine;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/** Joins neighbouring lines into bubbles and puts the bubbles in reading order. */
public final class BubbleGrouper {
    private BubbleGrouper() {}

    public static List<Bubble> group(List<TextLine> lines, ReadingOrder order) {
        var groups = new ArrayList<List<TextLine>>();
        for (TextLine line : lines) {
            var joined = new ArrayList<TextLine>(List.of(line));
            groups.removeIf(g -> g.stream().anyMatch(other -> together(line, other)) && joined.addAll(g));
            groups.add(joined);
        }
        return sort(groups.stream().map(BubbleGrouper::bubble).toList(), Bubble::area, order);
    }

    private static Bubble bubble(List<TextLine> lines) {
        boolean vertical = lines.stream().filter(TextLine::vertical).count() * 2 > lines.size();
        // Columns run right to left. Rows run top to bottom, and pieces of the same row left to right.
        var sorted = bands(lines, l -> bounds(l.box()), vertical);
        var area = bounds(sorted.getFirst().box());
        for (TextLine l : sorted) area = area.createUnion(bounds(l.box()));
        return new Bubble(area, List.copyOf(sorted));
    }

    static boolean together(TextLine a, TextLine b) {
        if (a.vertical() != b.vertical() || Math.abs(a.box().angle() - b.box().angle()) > Math.toRadians(20)) return false;
        double sizeA = size(a), sizeB = size(b), size = Math.min(sizeA, sizeB);
        if (Math.max(sizeA, sizeB) > size * 1.8) return false;
        Rectangle2D ra = bounds(a.box()), rb = bounds(b.box());
        double overX = Math.min(ra.getMaxX(), rb.getMaxX()) - Math.max(ra.getMinX(), rb.getMinX());
        double overY = Math.min(ra.getMaxY(), rb.getMaxY()) - Math.max(ra.getMinY(), rb.getMinY());
        double along = a.vertical() ? overY : overX, across = a.vertical() ? overX : overY;
        double shorter = a.vertical() ? Math.min(ra.getHeight(), rb.getHeight()) : Math.min(ra.getWidth(), rb.getWidth());
        boolean stacked = across > -0.8 * size && along > 0.3 * shorter;
        boolean continued = along > -0.8 * size && across > 0.6 * size;
        return stacked || continued;
    }

    private static double size(TextLine l) {
        return l.vertical() ? l.box().width() : l.box().height();
    }

    static <T> List<T> sort(List<T> bubbles, Function<T, Rectangle2D> area, ReadingOrder order) {
        Comparator<T> byTop = Comparator.comparingDouble(b -> area.apply(b).getMinY());
        if (order == ReadingOrder.VERTICAL_SCROLL) return bubbles.stream().sorted(byTop).toList();
        var remaining = new ArrayList<>(bubbles);
        remaining.sort(byTop);
        var result = new ArrayList<T>();
        while (!remaining.isEmpty()) {
            // A row is every bubble that shares at least half its height with the highest one left.
            Rectangle2D first = area.apply(remaining.getFirst());
            var row = new ArrayList<>(remaining.stream().filter(b -> {
                Rectangle2D r = area.apply(b);
                double shared = Math.min(first.getMaxY(), r.getMaxY()) - Math.max(first.getMinY(), r.getMinY());
                return r == first || shared >= 0.5 * Math.min(first.getHeight(), r.getHeight());
            }).toList());
            remaining.removeAll(row);
            Comparator<T> byX = Comparator.comparingDouble(b -> area.apply(b).getCenterX());
            row.sort(order == ReadingOrder.RIGHT_TO_LEFT ? byX.reversed() : byX);
            result.addAll(row);
        }
        return List.copyOf(result);
    }

    private static List<TextLine> bands(List<TextLine> lines, Function<TextLine, Rectangle2D> area, boolean vertical) {
        var remaining = new ArrayList<>(lines);
        Comparator<TextLine> outer = Comparator.comparingDouble(l -> vertical ? -area.apply(l).getCenterX() : area.apply(l).getCenterY());
        Comparator<TextLine> inner = Comparator.comparingDouble(l -> vertical ? area.apply(l).getMinY() : area.apply(l).getMinX());
        remaining.sort(outer);
        var result = new ArrayList<TextLine>();
        while (!remaining.isEmpty()) {
            TextLine first = remaining.getFirst();
            double middle = vertical ? area.apply(first).getCenterX() : area.apply(first).getCenterY();
            var band = new ArrayList<>(remaining.stream()
                    .filter(l -> Math.abs((vertical ? area.apply(l).getCenterX() : area.apply(l).getCenterY()) - middle) < 0.5 * size(first)).toList());
            remaining.removeAll(band);
            band.sort(inner);
            result.addAll(band);
        }
        return result;
    }

    static Rectangle2D bounds(RotatedBox b) {
        double c = Math.abs(Math.cos(b.angle())), s = Math.abs(Math.sin(b.angle()));
        double w = b.width() * c + b.height() * s, h = b.width() * s + b.height() * c;
        return new Rectangle2D.Double(b.centerX() - w / 2, b.centerY() - h / 2, w, h);
    }
}
