package comictranslator.ocr;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;

/** Shows the Chinese text found on real pages with different settings: args are folder, size, box threshold. */
final class TryOcrSettings {
    public static void main(String[] args) throws Exception {
        var settings = new PaddleOcr.Settings(Integer.parseInt(args[1]), Float.parseFloat(args[2]), 0.3);
        var out = new StringBuilder("\n== " + settings + "\n");
        try (var ocr = new PaddleOcr(Path.of("models/ocr"), settings); var files = Files.list(Path.of(args[0]))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".jpg")).sorted().toList()) {
                long start = System.nanoTime();
                var lines = ocr.read(ImageIO.read(file.toFile()));
                out.append(file.getFileName().toString().replaceAll(".*_|\\.jpg", "")).append(String.format(" %.1fs ", (System.nanoTime() - start) / 1e9))
                        .append(lines.stream().filter(l -> l.text().matches(".*[\\p{IsHan}!！].*"))
                                .map(l -> l.text() + String.format("(%.2f)", l.score())).collect(Collectors.joining(" / "))).append("\n");
            }
        }
        try (var ocr = new PaddleOcr(Path.of("models/ocr"), new PaddleOcr.Settings(settings.detectSize(), settings.boxThreshold(), 0.5))) {
            for (var page : SamplePages.all()) {
                var score = Accuracy.score(page, ocr.read(page.image()));
                out.append(String.format("sample %-30s %.1f%% stray %d %s%n", page.name(), score.percent(), score.linesOutside(), score.mistakes()));
            }
        }
        System.out.print(out);
    }
}
