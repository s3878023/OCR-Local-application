package comictranslator.app;

import static org.junit.jupiter.api.Assertions.*;

import comictranslator.page.Language;
import comictranslator.page.Languages;
import comictranslator.page.PageText;
import comictranslator.page.ReadingOrder;
import comictranslator.store.Store;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Drives the real window, off screen, with a pretend text reader and translator. */
class ReaderTest {
    @TempDir Path dir;
    private final List<Integer> processed = new CopyOnWriteArrayList<>(), read = new CopyOnWriteArrayList<>();
    private volatile CountDownLatch gate = new CountDownLatch(0);
    private volatile IOException failure;
    private volatile String translator;
    private Path comic;
    private boolean ahead;
    private Store store;
    private Reader reader;
    private Scene scene;

    /** Pages are told apart by their width: 401 is page 1, 402 is page 2 and so on. */
    private final PageWorker worker = new PageWorker() {
        @Override
        public PageText read(BufferedImage page, ReadingOrder order, Languages languages) {
            int number = page.getWidth() - 400;
            read.add(number);
            return new PageText(List.of(item(200, "右", number), item(20, "左", number)));
        }

        @Override
        public PageText translate(PageText text, Languages languages, Map<String, String> glossary) throws Exception {
            processed.add((int) text.items().getFirst().height() - 40);
            gate.await();
            if (failure != null) throw failure;
            return text.withEnglish(languages.to() == Language.VIETNAMESE ? List.of("Phải", "Trái") : List.of("Right", "Left"));
        }

        @Override
        public PageText.Item processArea(BufferedImage page, Rectangle2D a, Languages languages, Map<String, String> glossary) {
            return new PageText.Item(a.getX(), a.getY(), a.getWidth(), a.getHeight(), false, "新", "New", false);
        }

        @Override
        public String translate(String chinese, Languages languages, Map<String, String> glossary) {
            return "Again " + chinese;
        }

        @Override
        public Map<String, String> translators() {
            return new java.util.TreeMap<>(Map.of("a", "First", "b", "Second"));
        }

        @Override
        public void useTranslator(String name) {
            translator = name;
        }

        @Override
        public void close() {}
    };

    /** The height carries the page number, so the translation step can tell pages apart. */
    private static PageText.Item item(double x, String chinese, int page) {
        return new PageText.Item(x, 50, 80, 40 + page, false, chinese, "", false);
    }

    @BeforeEach
    void open() throws Exception {
        comic = Files.createDirectory(dir.resolve("comic"));
        for (int i = 1; i <= 12; i++) ImageIO.write(new BufferedImage(400 + i, 600, BufferedImage.TYPE_INT_RGB), "png", comic.resolve(i + ".png").toFile());
        newWindow();
    }

    private void newWindow() throws Exception {
        store = new Store(dir.resolve("test.db"));
        store.saveSetting("ahead", String.valueOf(ahead));
        Fx.run(() -> {
            reader = new Reader(store, worker);
            scene = new Scene(reader, 1300, 800);
            reader.installKeys(scene);
            reader.open(List.of(comic));
        });
    }

    @AfterEach
    void close() throws Exception {
        gate.countDown();
        Fx.run(reader::close);
        Fx.failOnHiddenError();
    }

    private void press(KeyCode code) throws Exception {
        Fx.run(() -> Event.fireEvent(reader, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false)));
    }

    private boolean shows(String text) {
        scene.snapshot(null); // lays the window out
        return reader.lookupAll(".label").stream().anyMatch(n -> n instanceof Label l && l.getText().equals(text) && visible(l));
    }

    private static boolean visible(Node n) {
        for (Node p = n; p != null; p = p.getParent()) if (!p.isVisible()) return false;
        return true;
    }

    private void click(String name) throws Exception {
        Fx.run(() -> {
            scene.snapshot(null);
            java.util.stream.Stream.concat(reader.lookupAll(".button").stream(), reader.lookupAll(".toggle-button").stream())
                    .map(javafx.scene.control.ButtonBase.class::cast).filter(b -> name.equals(b.getText())).findFirst().orElseThrow(() -> new AssertionError("No button " + name)).fire();
        });
    }

    private void waitForText(String text) throws Exception {
        Fx.waitFor(text, () -> shows(text));
    }

    @Test
    void translatesOnceAndRemembersThePage() throws Exception {
        waitForText("Translated and saved");
        press(KeyCode.RIGHT);
        waitForText("2 / 12");
        waitForText("Translated and saved");
        Fx.run(reader::close);
        newWindow();
        waitForText("Translated earlier");
        assertTrue(Fx.get(() -> shows("2 / 12")), "should reopen at the last page");
        assertEquals(List.of(1, 2), processed);
    }

    @Test
    void numbersFollowTheReadingOrder() throws Exception {
        waitForText("Translated and saved");
        List<String> leftFirst = Fx.get(this::englishInOrder);
        Fx.run(() -> ((javafx.scene.control.ComboBox<ReadingOrder>) reader.lookup("#order")).setValue(ReadingOrder.RIGHT_TO_LEFT));
        assertEquals(List.of("Left", "Right"), leftFirst);
        assertEquals(List.of("Right", "Left"), Fx.get(this::englishInOrder));
    }

    private List<String> englishInOrder() {
        scene.snapshot(null);
        return ((javafx.scene.layout.VBox) reader.lookup(".cards")).getChildren().stream().map(c -> ((Label) c.lookup(".english")).getText()).toList();
    }

    @Test
    void staysResponsiveAndSkipsPagesFlickedPast() throws Exception {
        gate = new CountDownLatch(1);
        waitForText("Translating…");
        long start = System.nanoTime();
        for (int i = 0; i < 6; i++) press(KeyCode.RIGHT);
        waitForText("7 / 12");
        assertTrue(System.nanoTime() - start < 2_000_000_000L, "the window was blocked by the translation");
        gate.countDown();
        waitForText("Translated and saved");
        assertEquals(List.of(1, 7), processed);
        Fx.waitFor("page 1 saved although it was left", () -> store.hasPage(comictranslator.book.Books.open(List.of(comic)).load(0).key()));
    }

    @Test
    void editsAreSaved() throws Exception {
        waitForText("Translated and saved");
        Fx.run(() -> ((PageView) reader.lookup(".page-view")).selectedProperty().set(0));
        click("Edit");
        Fx.run(() -> ((TextArea) reader.lookup(".card .text-area")).setText("My own words"));
        click("Save");
        waitForText("My own words");
        press(KeyCode.RIGHT);
        waitForText("Translated and saved");
        press(KeyCode.LEFT);
        waitForText("Translated earlier");
        assertTrue(Fx.get(() -> shows("My own words")));
        assertTrue(Fx.get(() -> shows("左   · edited")));
    }

    @Test
    void boxesCanBeAddedAndDeleted() throws Exception {
        waitForText("Translated and saved");
        click("Add missed text");
        press(KeyCode.ESCAPE);
        assertFalse(Fx.get(() -> ((PageView) reader.lookup(".page-view")).isDrawing()));
        click("Add missed text");
        Fx.run(() -> {
            var canvas = ((PageView) reader.lookup(".page-view")).lookup(".page-holder").lookup("ImageView").getParent();
            mouse(canvas, javafx.scene.input.MouseEvent.MOUSE_PRESSED, 30, 300);
            mouse(canvas, javafx.scene.input.MouseEvent.MOUSE_DRAGGED, 200, 400);
            mouse(canvas, javafx.scene.input.MouseEvent.MOUSE_RELEASED, 200, 400);
        });
        waitForText("New");
        assertEquals(3, Fx.get(this::englishInOrder).size());
        click("Delete"); // the new box is selected
        assertEquals(List.of("Left", "Right"), Fx.get(this::englishInOrder));
    }

    private static void mouse(Node target, javafx.event.EventType<javafx.scene.input.MouseEvent> type, double x, double y) {
        Event.fireEvent(target, new javafx.scene.input.MouseEvent(type, x, y, x, y, javafx.scene.input.MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, false, false, false, null));
    }

    @Test
    void problemsAreShownAndCanBeRetried() throws Exception {
        failure = new IOException("Ollama didn't start.");
        waitForText("This page couldn't be translated. Ollama didn't start. Choose Retry page to try again.");
        failure = null;
        click("Retry page");
        waitForText("Translated and saved");
        Fx.run(() -> reader.open(List.of(dir.resolve("missing.cbz"))));
        waitForText("\"missing.cbz\" can't be found. It may have been moved or deleted.");
        assertTrue(Fx.get(() -> shows("1 / 12")), "the open comic should stay open");
    }

    @Test
    void translatesTheWholeComicStartingFromThePageBeingRead() throws Exception {
        Files.writeString(comic.resolve("5.png"), "damaged");
        waitForText("Translated and saved");
        gate = new CountDownLatch(1);
        click("Translate whole comic");
        Fx.waitFor("page 2 started", () -> processed.contains(2));
        Fx.waitFor("page 3 read during the translation of page 2", () -> read.contains(3));
        press(KeyCode.END); // jump to page 12 while page 2 is still being translated
        waitForText("Finishing another page first…");
        gate.countDown();
        waitForText("11 of 12 pages translated");
        assertEquals(List.of(1, 2, 12, 3, 4, 6, 7, 8, 9, 10, 11), processed);
    }

    @Test
    void stopsWhenSwitchedOff() throws Exception {
        waitForText("Translated and saved");
        gate = new CountDownLatch(1);
        click("Translate whole comic");
        Fx.waitFor("page 2 started", () -> processed.contains(2));
        click("Translate whole comic");
        gate.countDown();
        waitForText("2 of 12 pages translated");
        assertEquals(List.of(1, 2), processed);
    }

    /** Three small comics with pages 21-22 and 41-42. The one between them can't be opened. */
    private List<Path> threeComics() throws Exception {
        for (int page : List.of(21, 22, 41, 42)) {
            Path folder = Files.createDirectories(dir.resolve("part " + page / 20));
            ImageIO.write(new BufferedImage(400 + page, 600, BufferedImage.TYPE_INT_RGB), "png", folder.resolve(page + ".png").toFile());
        }
        Files.writeString(dir.resolve("part 1b.cbz"), "damaged");
        return List.of(dir.resolve("part 2"), dir.resolve("part 1b.cbz"), dir.resolve("part 1"));
    }

    @Test
    void goesOnWithTheNextComic() throws Exception {
        waitForText("Translated and saved");
        var paths = threeComics();
        Fx.run(() -> reader.open(paths));
        waitForText("1 / 2");
        waitForText("Translated and saved");
        click("Translate whole comic");
        assertEquals(List.of(1, 21, 22, 41, 42), waitForProcessed(5));
        waitForText("Whole comic translated");
        assertFalse(Fx.get(() -> shows("Last page. Next: part 2")));
        press(KeyCode.RIGHT);
        waitForText("Last page. Next: part 2");
        press(KeyCode.RIGHT); // too soon, as when the key is held down
        assertTrue(Fx.get(() -> shows("2 / 2")));
        Thread.sleep(600);
        press(KeyCode.RIGHT);
        waitForText("1 / 2");
        waitForText("Translated earlier");
        press(KeyCode.RIGHT);
        waitForText("2 / 2");
        assertTrue(Fx.get(() -> !shows("Last page. Next: part 2") && reader.titleProperty().get().startsWith("part 2")));
        Fx.run(() -> reader.add(List.of(comic)));
        waitForText("Last page. Next: comic");
        click("Open next comic");
        waitForText("1 / 12");
        assertEquals(List.of(1, 21, 22, 41, 42), processed.subList(0, 5));
    }

    private List<Integer> waitForProcessed(int count) throws Exception {
        Fx.waitFor(count + " pages processed", () -> processed.size() >= count);
        return List.copyOf(processed);
    }

    @Test
    void theChosenTranslatorIsUsedAndRemembered() throws Exception {
        waitForText("Translated and saved");
        assertNull(translator);
        Fx.run(() -> ((javafx.scene.control.ComboBox<?>) reader.lookup("#translator")).getSelectionModel().select(1));
        waitForText("New pages will use Second. Choose Retry page to redo this one.");
        assertEquals("b", translator);
        Fx.waitFor("choice saved", () -> store.setting("translator", "").equals("b"));
        Fx.run(reader::close);
        translator = null;
        newWindow();
        assertEquals("b", translator);
        waitForText("Translated earlier");
    }

    @Test
    void eachLanguageIsKeptAndRemembered() throws Exception {
        waitForText("Translated and saved");
        chooseReadingLanguage(Language.VIETNAMESE);
        waitForText("Trái");
        waitForText("1 of 12 pages translated");
        Fx.run(reader::close);
        newWindow();
        waitForText("Translated earlier");
        assertTrue(Fx.get(() -> shows("Trái")), "the comic should reopen in the last language");
        chooseReadingLanguage(Language.ENGLISH);
        waitForText("Left");
        waitForText("Translated earlier");
        assertEquals(List.of(1, 1), processed);
    }

    @SuppressWarnings("unchecked")
    private void chooseReadingLanguage(Language language) throws Exception {
        Fx.run(() -> ((javafx.scene.control.ComboBox<Language>) reader.lookup("#reading-language")).setValue(language));
    }

    @Test
    void glossaryIgnoresUnfinishedRows() throws Exception {
        var entries = new java.util.LinkedHashMap<>(Map.of("萝卜头", "Carrot", "半", ""));
        assertEquals(Map.of("萝卜头", "Carrot"), Fx.get(() -> new GlossaryDialog(entries, Languages.DEFAULT).result()));
    }
}
