package comictranslator.ocr;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Reads every image in a folder, prints the text and saves copies with numbered boxes. */
final class ReadPages {
    public static void main(String[] args) throws Exception {
        Path results = Files.createDirectories(Path.of(args[1]));
        try (var ocr = new PaddleOcr(Path.of("models/ocr")); var files = Files.list(Path.of(args[0]))) {
            for (Path file : files.filter(f -> f.toString().matches("(?i).*\\.(jpe?g|png|webp)")).sorted().toList()) {
                var image = ImageIO.read(file.toFile());
                long start = System.nanoTime();
                var lines = ocr.read(image);
                System.out.printf("%n== %s  %dx%d  %.1fs  %d lines%n", file.getFileName(), image.getWidth(), image.getHeight(),
                        (System.nanoTime() - start) / 1e9, lines.size());
                var g = image.createGraphics();
                g.setStroke(new BasicStroke(3));
                g.setFont(new Font("Helvetica", Font.BOLD, 22));
                int n = 0;
                for (var line : lines) {
                    var b = line.box();
                    System.out.printf("%3d %.2f %s%s%n", ++n, line.score(), line.vertical() ? "| " : "- ", line.text());
                    var saved = g.getTransform();
                    g.rotate(b.angle(), b.centerX(), b.centerY());
                    g.setColor(line.vertical() ? Color.RED : Color.BLUE);
                    int x = (int) (b.centerX() - b.width() / 2), y = (int) (b.centerY() - b.height() / 2);
                    g.drawRect(x, y, (int) b.width(), (int) b.height());
                    g.setTransform(saved);
                    g.setColor(Color.MAGENTA);
                    g.drawString("" + n, x - 24, y + 18);
                }
                g.dispose();
                ImageIO.write(image, "png", results.resolve(file.getFileName().toString().replaceAll("\\.\\w+$", ".png")).toFile());
            }
        }
    }
}
