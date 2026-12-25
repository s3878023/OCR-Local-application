package comictranslator.translate;

import comictranslator.ocr.PaddleOcr;
import comictranslator.ocr.TextLine;
import comictranslator.page.Bubble;
import comictranslator.page.BubbleGrouper;
import comictranslator.page.ReadingOrder;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import javax.imageio.ImageIO;

/** Translates the same pages with several models and writes a side-by-side web page. Args: server, output, models. */
final class CompareModels {
    private record Page(Path file, List<Bubble> bubbles, List<List<String>> english, List<Double> seconds) {}

    public static void main(String[] args) throws Exception {
        var glossary = Map.of("萝卜头", "Carrot", "科魔那", "Komona");
        Path output = Path.of(args[1]).toAbsolutePath();
        List<String> models = List.of(args).subList(2, args.length);
        var pages = new ArrayList<Page>();
        try (var ocr = new PaddleOcr(Path.of("models/ocr"))) {
            for (String folder : List.of("data/test-pages/pepper-carrot", "data/test-pages/samples"))
                try (Stream<Path> files = Files.list(Path.of(folder))) {
                    // Samples 7 and 8 repeat the dialogue of 1 and 2.
                    for (Path file : files.filter(f -> f.toString().matches(".*(E\\d+P\\d+\\.jpg|/[1-6]-.*\\.png)")).sorted().toList()) {
                        var lines = ocr.read(ImageIO.read(file.toFile()));
                        boolean columns = lines.stream().filter(TextLine::vertical).count() * 2 > lines.size();
                        var bubbles = BubbleGrouper.group(lines, columns ? ReadingOrder.RIGHT_TO_LEFT : ReadingOrder.LEFT_TO_RIGHT)
                                .stream().filter(b -> comictranslator.page.Language.CHINESE.matches(b.text())).toList();
                        if (!bubbles.isEmpty()) pages.add(new Page(file.toAbsolutePath(), bubbles, new ArrayList<>(), new ArrayList<>()));
                    }
                }
        }
        for (String model : models) {
            var translator = new OllamaTranslator(URI.create(args[0]), model);
            translator.translate(List.of("你好"), comictranslator.page.Languages.DEFAULT, Map.of()); // load the model first, so timings are fair
            for (Page page : pages) {
                long start = System.nanoTime();
                page.english.add(translator.translate(page.bubbles.stream().map(Bubble::text).toList(), comictranslator.page.Languages.DEFAULT, glossary));
                page.seconds.add((System.nanoTime() - start) / 1e9);
            }
        }
        var html = new StringBuilder("""
                <!doctype html><html lang="en"><meta charset="utf-8"><title>Translation comparison</title><style>
                body{font:16px/1.45 -apple-system,sans-serif;margin:2rem auto;max-width:1300px;padding:0 1rem;color:#222;background:#fff}
                section{display:grid;grid-template-columns:320px 1fr;gap:1.5rem;margin:2rem 0;border-top:1px solid #ccc;padding-top:1.5rem;align-items:start}
                img{width:100%;max-height:900px;object-fit:contain;object-position:top;border:1px solid #ddd}
                table{border-collapse:collapse;width:100%}th,td{text-align:left;vertical-align:top;padding:.5rem;border-bottom:1px solid #ddd}
                @media(max-width:900px){section{display:block}img{max-height:420px;margin-bottom:1rem}}th{background:#f3f3f3}h2{font-size:1rem;grid-column:1/-1;margin:0}</style>
                <h1>Translation comparison</h1><p>Both models saw exactly the same text. Click a page to enlarge it.
                <em>Pepper&amp;Carrot</em> pages: David Revoy, www.peppercarrot.com, CC BY 4.0. Its translations here are automatic.</p>
                """);
        for (Page page : pages) {
            String name = page.file.getFileName().toString().replaceAll("^.*Revoy_|\\.\\w+$", "");
            System.out.println("\n== " + name + "  " + page.seconds.stream().map("%.1fs"::formatted).toList());
            String image = output.getParent().relativize(page.file).toString().replace("&", "%26");
            html.append("<section><h2>").append(name).append("</h2><a href=\"").append(image).append("\"><img alt=\"Page ").append(name)
                    .append("\" src=\"").append(image).append("\"></a><table><tr><th>Chinese</th>");
            for (int m = 0; m < models.size(); m++) html.append("<th>").append(models.get(m)).append("<br><small>%.1f seconds</small></th>".formatted(page.seconds.get(m)));
            html.append("</tr>");
            for (int i = 0; i < page.bubbles.size(); i++) {
                html.append("<tr><td lang=\"zh\">").append(escape(page.bubbles.get(i).text())).append("</td>");
                System.out.println(page.bubbles.get(i).text());
                for (int m = 0; m < models.size(); m++) {
                    html.append("<td>").append(escape(page.english.get(m).get(i))).append("</td>");
                    System.out.println("   " + (char) ('A' + m) + ": " + page.english.get(m).get(i));
                }
                html.append("</tr>");
            }
            html.append("</table></section>");
        }
        for (int m = 0; m < models.size(); m++) {
            int index = m;
            System.out.printf("%n%c = %s, average %.1f s per page", 'A' + m, models.get(m), pages.stream().mapToDouble(p -> p.seconds.get(index)).average().orElse(0));
        }
        System.out.println();
        Files.writeString(output, html.append("</html>"));
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;");
    }
}
