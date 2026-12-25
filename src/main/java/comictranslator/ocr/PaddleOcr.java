package comictranslator.ocr;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Reads text with the official PP-OCRv6 models: one model finds the lines, a second one reads each line. */
public final class PaddleOcr implements OcrEngine {
    // Values from the models' own inference.yml files.
    private static final float PIXEL_THRESHOLD = 0.2f, GROW_RATIO = 1.4f;
    private static final float[] DET_MEAN = {0.485f, 0.456f, 0.406f}, DET_DEVIATION = {0.229f, 0.224f, 0.225f};
    private static final float[] HALF = {0.5f, 0.5f, 0.5f};
    private static final int LINE_HEIGHT = 48, MIN_LINE_WIDTH = 320, MAX_LINE_WIDTH = 3200;

    /**
     * @param detectSize pages are resized so the finder sees about this many pixels across the longest side
     * @param boxThreshold how sure the finder must be that an area is text
     * @param minScore lines the reader is less sure about than this are usually drawings, not text
     */
    record Settings(int detectSize, float boxThreshold, double minScore) {}

    static final Settings DEFAULTS = new Settings(1280, 0.45f, 0.5);

    private final OrtEnvironment env = OrtEnvironment.getEnvironment();
    private final OrtSession detector, reader;
    private final List<String> characters;
    private final Settings settings;

    public PaddleOcr(Path models) throws OrtException, IOException {
        this(models, DEFAULTS);
    }

    PaddleOcr(Path models, Settings settings) throws OrtException, IOException {
        this.settings = settings;
        characters = readCharacters(models.resolve("rec/inference.yml"));
        detector = env.createSession(models.resolve("det/inference.onnx").toString(), new OrtSession.SessionOptions());
        reader = env.createSession(models.resolve("rec/inference.onnx").toString(), new OrtSession.SessionOptions());
    }

    @Override
    public List<TextLine> read(BufferedImage page) throws OrtException {
        var lines = new ArrayList<TextLine>();
        for (RotatedBox box : detect(page)) {
            TextLine line = readLine(page, box);
            if (line.score() >= settings.minScore() && looksLikeText(line.text())) lines.add(line);
        }
        return lines;
    }

    /** Reads a whole area as one line, for text the finder missed but the user marked by hand. */
    public TextLine readArea(BufferedImage page, java.awt.geom.Rectangle2D area) throws OrtException {
        return readLine(page, new RotatedBox(area.getCenterX(), area.getCenterY(), area.getWidth(), area.getHeight(), 0));
    }

    /** Stars and sparkles in the artwork get read as strings like "*+**". Real lettering is not mostly such signs. */
    static boolean looksLikeText(String text) {
        long signs = text.chars().filter(c -> "*+~^_|<>=\\/".indexOf(c) >= 0).count();
        return !text.isBlank() && signs * 2 <= text.length();
    }

    /** Long vertical-scroll strips are cut into overlapping pieces, so their text isn't shrunk until unreadable. */
    private List<RotatedBox> detect(BufferedImage page) throws OrtException {
        int w = page.getWidth(), h = page.getHeight();
        if (h <= w * 2.2) return detectPiece(page, 0);
        int piece = (int) (w * 1.5), overlap = w / 3;
        var boxes = new ArrayList<RotatedBox>();
        for (int top = 0; ; top += piece - overlap) {
            int bottom = Math.min(h, top + piece);
            // Each piece owns the middle of its overlaps, so text on a seam is kept exactly once.
            int from = top == 0 ? 0 : top + overlap / 2, to = bottom == h ? h : bottom - overlap / 2;
            for (RotatedBox b : detectPiece(page.getSubimage(0, top, w, bottom - top), top))
                if (b.centerY() >= from && b.centerY() < to) boxes.add(b);
            if (bottom == h) return boxes;
        }
    }

    private List<RotatedBox> detectPiece(BufferedImage image, int top) throws OrtException {
        double scale = Math.min(2.0, (double) settings.detectSize() / Math.max(image.getWidth(), image.getHeight()));
        int w = multipleOf32(image.getWidth() * scale), h = multipleOf32(image.getHeight() * scale);
        var resized = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = smooth(resized);
        g.drawImage(image, 0, 0, w, h, java.awt.Color.WHITE, null);
        g.dispose();
        float[][] map = ((float[][][][]) run(detector, toInput(resized, w, DET_MEAN, DET_DEVIATION), w, h))[0][0];
        double sx = (double) image.getWidth() / w, sy = (double) image.getHeight() / h;
        return boxes(map, settings.boxThreshold()).stream().map(b -> b.scaleAndMove(sx, sy, 0, top)).toList();
    }

    /** Turns the model's "how likely is each pixel text" map into boxes. */
    static List<RotatedBox> boxes(float[][] map, float boxThreshold) {
        int h = map.length, w = map[0].length;
        var seen = new boolean[h * w];
        var queue = new int[h * w];
        var result = new ArrayList<RotatedBox>();
        for (int start = 0; start < seen.length; start++) {
            if (seen[start] || map[start / w][start % w] <= PIXEL_THRESHOLD) continue;
            int head = 0, tail = 0;
            double sum = 0;
            var edge = new ArrayList<Point2D.Double>();
            queue[tail++] = start;
            seen[start] = true;
            while (head < tail) {
                int p = queue[head++], x = p % w, y = p / w;
                sum += map[y][x];
                boolean onEdge = false;
                for (int dy = -1; dy <= 1; dy++)
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = x + dx, ny = y + dy;
                        if (nx < 0 || ny < 0 || nx >= w || ny >= h || map[ny][nx] <= PIXEL_THRESHOLD) onEdge = true;
                        else if (!seen[ny * w + nx]) {
                            seen[ny * w + nx] = true;
                            queue[tail++] = ny * w + nx;
                        }
                    }
                if (onEdge) edge.add(new Point2D.Double(x, y));
            }
            if (tail < 12 || sum / tail < boxThreshold) continue;
            RotatedBox box = RotatedBox.around(edge);
            if (box == null || Math.min(box.width(), box.height()) < 3) continue;
            // The model marks a slightly shrunken text area, so grow it back.
            result.add(box.grow(box.width() * box.height() * GROW_RATIO / (2 * (box.width() + box.height()))));
        }
        return result;
    }

    private TextLine readLine(BufferedImage page, RotatedBox box) throws OrtException {
        // Vertical columns are turned on their side, which is how the model was trained to read them.
        double length = box.vertical() ? box.height() : box.width(), thickness = box.vertical() ? box.width() : box.height();
        double scale = LINE_HEIGHT / thickness;
        int w = Math.clamp((long) Math.ceil(length * scale), 8, MAX_LINE_WIDTH);
        var line = new BufferedImage(w, LINE_HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = smooth(line);
        var t = new AffineTransform();
        t.translate(w / 2.0, LINE_HEIGHT / 2.0);
        t.scale(w / length, scale);
        t.rotate(-box.angle() - (box.vertical() ? Math.PI / 2 : 0));
        t.translate(-box.centerX(), -box.centerY());
        g.drawImage(page, t, null);
        g.dispose();
        int padded = Math.max(w, MIN_LINE_WIDTH);
        return decode(box, ((float[][][]) run(reader, toInput(line, padded, HALF, HALF), padded, LINE_HEIGHT))[0]);
    }

    private TextLine decode(RotatedBox box, float[][] steps) {
        var text = new StringBuilder();
        double score = 0;
        int count = 0, previous = 0;
        for (float[] step : steps) {
            int best = 0;
            for (int i = 1; i < step.length; i++) if (step[i] > step[best]) best = i;
            if (best != 0 && best != previous) {
                text.append(best <= characters.size() ? characters.get(best - 1) : " ");
                score += step[best];
                count++;
            }
            previous = best;
        }
        return new TextLine(box, text.toString().strip(), count == 0 ? 0 : score / count);
    }

    /** Blue, green and red planes. Anything beyond the image's right edge stays at zero. */
    private static FloatBuffer toInput(BufferedImage image, int paddedWidth, float[] mean, float[] deviation) {
        int w = image.getWidth(), h = image.getHeight();
        int[] rgb = image.getRGB(0, 0, w, h, null, 0, w);
        var data = new float[3 * paddedWidth * h];
        for (int c = 0; c < 3; c++)
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++)
                    data[(c * h + y) * paddedWidth + x] = (((rgb[y * w + x] >> (8 * c)) & 255) / 255f - mean[c]) / deviation[c];
        return FloatBuffer.wrap(data);
    }

    private Object run(OrtSession session, FloatBuffer data, int w, int h) throws OrtException {
        try (var input = OnnxTensor.createTensor(env, data, new long[] {1, 3, h, w});
                var result = session.run(Map.of(session.getInputNames().iterator().next(), input))) {
            return result.get(0).getValue();
        }
    }

    private static Graphics2D smooth(BufferedImage image) {
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        return g;
    }

    private static int multipleOf32(double size) {
        return Math.max(32, (int) Math.round(size / 32) * 32);
    }

    /** Lines must not be stripped: one entry is a wide blank, and losing it would shift every later character. */
    static List<String> readCharacters(Path file) throws IOException {
        var list = new ArrayList<String>();
        boolean inside = false;
        for (String line : Files.readAllLines(file)) {
            if (line.startsWith("  character_dict:")) inside = true;
            else if (inside && line.startsWith("  - ")) {
                String value = line.substring(4);
                if (value.length() > 2 && value.startsWith("'") && value.endsWith("'"))
                    value = value.substring(1, value.length() - 1).replace("''", "'");
                list.add(value);
            } else if (inside) break;
        }
        return List.copyOf(list);
    }

    @Override
    public void close() throws OrtException {
        detector.close();
        reader.close();
    }
}
