package comictranslator.ocr;

import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A rectangle that may be tilted. The angle is in radians, always between -45 and 45 degrees, so width runs roughly
 * left to right and height runs roughly top to bottom.
 */
public record RotatedBox(double centerX, double centerY, double width, double height, double angle) {

    /** Text taller than this many times its width is a vertical column (the same rule PaddleOCR uses). */
    private static final double VERTICAL_RATIO = 1.5;

    public boolean vertical() {
        return height >= width * VERTICAL_RATIO;
    }

    public RotatedBox grow(double margin) {
        return new RotatedBox(centerX, centerY, width + 2 * margin, height + 2 * margin, angle);
    }

    public RotatedBox scaleAndMove(double scaleX, double scaleY, double dx, double dy) {
        return new RotatedBox(centerX * scaleX + dx, centerY * scaleY + dy, width * scaleX, height * scaleY, angle);
    }

    /** The smallest rectangle around the points, trying every edge direction of their outline. */
    public static RotatedBox around(List<Point2D.Double> points) {
        List<Point2D.Double> hull = hull(points);
        RotatedBox best = null;
        double bestArea = Double.MAX_VALUE;
        for (int i = 0; i < hull.size(); i++) {
            Point2D.Double a = hull.get(i), b = hull.get((i + 1) % hull.size());
            double angle = Math.atan2(b.y - a.y, b.x - a.x);
            angle -= Math.rint(angle / (Math.PI / 2)) * (Math.PI / 2);
            double cos = Math.cos(angle), sin = Math.sin(angle);
            double minU = 1e18, maxU = -1e18, minV = 1e18, maxV = -1e18;
            for (Point2D.Double p : hull) {
                double u = p.x * cos + p.y * sin, v = -p.x * sin + p.y * cos;
                minU = Math.min(minU, u);
                maxU = Math.max(maxU, u);
                minV = Math.min(minV, v);
                maxV = Math.max(maxV, v);
            }
            double area = (maxU - minU) * (maxV - minV);
            if (area < bestArea - 1e-9) {
                bestArea = area;
                double u = (minU + maxU) / 2, v = (minV + maxV) / 2;
                best = new RotatedBox(u * cos - v * sin, u * sin + v * cos, maxU - minU, maxV - minV, angle);
            }
        }
        return best;
    }

    private static List<Point2D.Double> hull(List<Point2D.Double> points) {
        var sorted = new ArrayList<>(points);
        sorted.sort(Comparator.<Point2D.Double>comparingDouble(p -> p.x).thenComparingDouble(p -> p.y));
        if (sorted.size() < 3) return sorted;
        var hull = new ArrayList<Point2D.Double>();
        for (int pass = 0; pass < 2; pass++) {
            int start = hull.size();
            for (Point2D.Double p : sorted) {
                while (hull.size() >= start + 2 && cross(hull.get(hull.size() - 2), hull.getLast(), p) <= 0) hull.removeLast();
                hull.add(p);
            }
            hull.removeLast();
            java.util.Collections.reverse(sorted);
        }
        return hull.isEmpty() ? sorted : hull;
    }

    private static double cross(Point2D.Double o, Point2D.Double a, Point2D.Double b) {
        return (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x);
    }
}
