package comictranslator;

import static org.junit.jupiter.api.Assertions.*;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;

/** Checks that every installed library and OCR model really works on this computer. */
class SetupCheckTest {
    private static final String TEXT = "你好世界";

    @Test
    void javaIsVersion21ForAppleSilicon() {
        assertEquals(21, Runtime.version().feature());
        assertEquals("aarch64", System.getProperty("os.arch"));
    }

    @Test
    void sqliteSavesAndReads() throws Exception {
        Path file = Files.createTempFile("check", ".db");
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + file); var s = c.createStatement()) {
            s.execute("create table t(x text)");
            s.execute("insert into t values('" + TEXT + "')");
            try (var r = s.executeQuery("select x from t")) {
                assertTrue(r.next());
                assertEquals(TEXT, r.getString(1));
            }
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    void pdfPageBecomesAnImage() throws Exception {
        var out = new ByteArrayOutputStream();
        try (var doc = new PDDocument()) {
            doc.addPage(new PDPage());
            doc.save(out);
        }
        try (var doc = Loader.loadPDF(out.toByteArray())) {
            assertTrue(new PDFRenderer(doc).renderImageWithDPI(0, 72).getWidth() > 500);
        }
    }

    @Test
    void webpImageOpens() throws Exception {
        byte[] webp = Base64.getDecoder().decode("UklGRiQAAABXRUJQVlA4IBgAAAAwAQCdASoBAAEAAwA0JaQAA3AA/vuUAAA=");
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(webp));
        assertNotNull(image, "no WEBP reader found");
        assertEquals(1, image.getWidth());
    }

    @Test
    void javaFxStarts() throws Exception {
        var done = new CompletableFuture<Double>();
        comictranslator.app.Fx.later(() -> {
            try {
                var label = new javafx.scene.control.Label(TEXT);
                new javafx.scene.Scene(new javafx.scene.layout.StackPane(label), 200, 100);
                done.complete(label.snapshot(null, null).getWidth());
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        assertTrue(done.get(30, TimeUnit.SECONDS) > 0);
    }

    @Test
    void paddleDetectionModelFindsText() throws Exception {
        BufferedImage page = drawText(640, 640, 60, 260, 100);
        float[][][][] map = (float[][][][]) run("models/ocr/det/inference.onnx", page,
                new float[] {0.406f, 0.456f, 0.485f}, new float[] {0.225f, 0.224f, 0.229f});
        assertTrue(map[0][0][225][250] > 0.3 || map[0][0][225][150] > 0.3, "text area not detected");
        assertTrue(map[0][0][600][600] < 0.3, "blank area detected as text");
    }

    @Test
    void paddleRecognitionModelReadsChinese() throws Exception {
        float[] half = {0.5f, 0.5f, 0.5f};
        float[][][] steps = (float[][][]) run("models/ocr/rec/inference.onnx", drawText(320, 48, 10, 37, 36), half, half);
        List<String> characters = characters();
        var text = new StringBuilder();
        int previous = 0;
        for (float[] step : steps[0]) {
            int best = 0;
            for (int i = 1; i < step.length; i++) if (step[i] > step[best]) best = i;
            if (best != 0 && best != previous && best <= characters.size()) text.append(characters.get(best - 1));
            previous = best;
        }
        System.out.println("CHECK PP-OCRv6 read: " + text);
        assertEquals(TEXT, text.toString().strip());
    }

    private static BufferedImage drawText(int width, int height, int x, int baseline, int size) {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, width, height);
        g.setColor(Color.BLACK);
        g.setFont(new Font("PingFang SC", Font.PLAIN, size));
        g.drawString(TEXT, x, baseline);
        g.dispose();
        return image;
    }

    /** Paddle models expect blue, green, red planes, normalised with the given mean and deviation. */
    private static Object run(String model, BufferedImage image, float[] mean, float[] deviation) throws Exception {
        int w = image.getWidth(), h = image.getHeight();
        FloatBuffer data = FloatBuffer.allocate(3 * w * h);
        for (int c = 0; c < 3; c++)
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++)
                    data.put((((image.getRGB(x, y) >> (8 * c)) & 255) / 255f - mean[c]) / deviation[c]);
        data.flip();
        OrtEnvironment env = OrtEnvironment.getEnvironment();
        try (var options = new OrtSession.SessionOptions();
                var session = env.createSession(model, options);
                var input = OnnxTensor.createTensor(env, data, new long[] {1, 3, h, w});
                var result = session.run(Map.of(session.getInputNames().iterator().next(), input))) {
            return result.get(0).getValue();
        }
    }

    private static List<String> characters() throws Exception {
        var list = new ArrayList<String>();
        boolean inside = false;
        for (String line : Files.readAllLines(Path.of("models/ocr/rec/inference.yml"))) {
            // Do not strip: one entry is a wide blank (U+3000), and losing it shifts every later character.
            if (line.startsWith("  character_dict:")) inside = true;
            else if (inside && line.startsWith("  - ")) {
                String value = line.substring(4);
                if (value.length() > 2 && value.startsWith("'") && value.endsWith("'"))
                    value = value.substring(1, value.length() - 1).replace("''", "'");
                list.add(value);
            } else if (inside) break;
        }
        return list;
    }
}
