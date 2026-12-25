package comictranslator.app;

import comictranslator.ocr.PaddleOcr;
import comictranslator.ocr.TextLine;
import comictranslator.page.Bubble;
import comictranslator.page.BubbleGrouper;
import comictranslator.page.Languages;
import comictranslator.page.PageText;
import comictranslator.page.ReadingOrder;
import comictranslator.translate.OllamaServer;
import comictranslator.translate.OllamaTranslator;
import comictranslator.translate.Translator;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** Does the work on this computer with PaddleOCR and Ollama. The models load on first use, so the window opens quickly. */
public final class LocalPageWorker implements PageWorker, ModelInstaller {
    /** The user's choice in stage 3. The full name matters: plain "qwen3.5:9b" is a different, larger build. */
    static final String MODEL = "qwen3.5:9b-q4_K_M";

    private final Folders folders;
    private final OllamaServer server;
    private volatile String model = MODEL;
    private volatile Translator translator;
    private PaddleOcr ocr;

    LocalPageWorker(Folders folders, int port) {
        this.folders = folders;
        server = new OllamaServer(folders.ollama(), folders.translationModels(), folders.data(), port);
        translator = new OllamaTranslator(server.address(), MODEL);
    }

    /** For the version in the project folder. */
    LocalPageWorker(Path root) {
        this(Folders.project(root), OllamaServer.PROJECT_PORT);
    }

    @Override
    public boolean installed() {
        return server.installed(MODEL);
    }

    @Override
    public void download(Progress progress, BooleanSupplier stopped) throws Exception {
        // Keeps the Mac awake until the download ends, or the app closes.
        var awake = new ProcessBuilder("/usr/bin/caffeinate", "-i", "-w", String.valueOf(ProcessHandle.current().pid())).start();
        try {
            server.download(MODEL, progress::update, stopped);
        } finally {
            awake.destroy();
        }
    }

    @Override
    public Map<String, String> translators() {
        var names = new java.util.LinkedHashMap<String, String>();
        for (String name : server.installed()) names.put(name, name.equals(MODEL) ? "Qwen 3.5" : name.startsWith("translategemma:") ? "TranslateGemma" : name);
        return names;
    }

    @Override
    public void useTranslator(String name) {
        if (name.equals(model)) return;
        translator = new OllamaTranslator(server.address(), name);
        model = name;
    }

    private synchronized PaddleOcr ocr() throws Exception {
        Path models = folders.ocr();
        if (!Files.exists(models.resolve("rec/inference.onnx"))) throw new java.io.IOException("The text-reading models are missing. Install the app again, or run scripts/setup.sh.");
        if (ocr == null) ocr = new PaddleOcr(models);
        return ocr;
    }

    @Override
    public PageText read(BufferedImage page, ReadingOrder order, Languages languages) throws Exception {
        List<TextLine> lines = ocr().read(page);
        boolean columns = lines.stream().filter(TextLine::vertical).count() * 2 > lines.size();
        return new PageText(BubbleGrouper.group(lines, order.resolve(columns, page.getWidth(), page.getHeight())).stream()
                .filter(b -> languages.from().matches(b.text())).map(b -> PageText.Item.of(b, languages.from())).toList());
    }

    @Override
    public PageText translate(PageText text, Languages languages, Map<String, String> glossary) throws Exception {
        if (text.items().isEmpty()) return text;
        server.ensureRunning(model);
        return text.withEnglish(translator.translate(text.items().stream().map(PageText.Item::chinese).toList(), languages, glossary));
    }

    @Override
    public PageText.Item processArea(BufferedImage page, Rectangle2D area, Languages languages, Map<String, String> glossary) throws Exception {
        Rectangle2D inside = area.createIntersection(new Rectangle2D.Double(0, 0, page.getWidth(), page.getHeight()));
        var crop = page.getSubimage((int) inside.getX(), (int) inside.getY(), (int) inside.getWidth(), (int) inside.getHeight());
        // Everything inside the box belongs together, however far apart the lines are.
        List<TextLine> lines = ocr().read(crop);
        String chinese;
        boolean vertical = lines.stream().filter(TextLine::vertical).count() * 2 > lines.size();
        if (lines.isEmpty()) {
            TextLine whole = ocr().readArea(page, inside);
            chinese = whole.text();
            vertical = whole.vertical();
        } else {
            var order = vertical ? ReadingOrder.RIGHT_TO_LEFT : ReadingOrder.LEFT_TO_RIGHT;
            var parts = BubbleGrouper.group(lines, order);
            chinese = parts.stream().map(b -> b.text(languages.from())).collect(java.util.stream.Collectors.joining(languages.from().spaced() ? " " : ""));
        }
        var item = new PageText.Item(inside.getX(), inside.getY(), inside.getWidth(), inside.getHeight(), vertical, chinese, "", false);
        return chinese.isBlank() ? item : item.withEnglish(translate(chinese, languages, glossary), false);
    }

    @Override
    public String translate(String original, Languages languages, Map<String, String> glossary) throws Exception {
        server.ensureRunning(model);
        return translator.translate(List.of(original), languages, glossary).getFirst();
    }

    @Override
    public void close() {
        // The text reader is left to the end of the program: closing it mid-page would crash the app.
        server.close();
    }
}
