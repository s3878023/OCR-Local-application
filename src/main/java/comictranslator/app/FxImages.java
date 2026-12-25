package comictranslator.app;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;

/** Converts pages into JavaFX images. Expects TYPE_INT_RGB, which is what Books produces. */
final class FxImages {
    private FxImages() {}

    static Image toFx(BufferedImage image) {
        int w = image.getWidth(), h = image.getHeight();
        int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData().clone();
        for (int i = 0; i < pixels.length; i++) pixels[i] |= 0xFF000000;
        var result = new WritableImage(w, h);
        result.getPixelWriter().setPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), pixels, 0, w);
        return result;
    }

    /** A small copy for the page list. Very tall strips show only their top. */
    static Image thumbnail(BufferedImage image, int width, int maxHeight) {
        // Halving step by step keeps thin lines smooth.
        while (image.getWidth() >= width * 2 && image.getHeight() >= 2) {
            var half = new BufferedImage(image.getWidth() / 2, image.getHeight() / 2, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = half.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(image, 0, 0, half.getWidth(), half.getHeight(), null);
            g.dispose();
            image = half;
        }
        double scale = (double) width / image.getWidth();
        int h = (int) Math.clamp(image.getHeight() * scale, 1, maxHeight);
        var small = new BufferedImage(width, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = small.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(image, 0, 0, width, h, 0, 0, image.getWidth(), (int) Math.min(image.getHeight(), h / scale), null);
        g.dispose();
        return toFx(small);
    }
}
