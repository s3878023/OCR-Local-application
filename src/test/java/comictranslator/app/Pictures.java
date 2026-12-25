package comictranslator.app;

import comictranslator.store.Store;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.stage.Stage;

/** Opens the real window with the real models, reads a few pages and saves pictures of it. Arg: output folder. */
final class Pictures {
    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        Path out = Path.of(args[0]), db = Path.of("data/tmp/pictures.db");
        for (String end : List.of("", "-wal", "-shm")) Files.deleteIfExists(Path.of(db + end));
        var store = new Store(db);
        store.saveGlossary(comictranslator.page.Languages.DEFAULT, Map.of("萝卜头", "Carrot", "科魔那", "Komona"));
        var pepper = Path.of("data/test-pages/pepper-carrot");
        store.saveSetting("position:" + pepper.toAbsolutePath(), "6");
        Reader[] reader = new Reader[1];
        Scene[] scene = new Scene[1];
        Fx.run(() -> {
            reader[0] = new Reader(store, new LocalPageWorker(Path.of("").toAbsolutePath()));
            scene[0] = new Scene(reader[0], 1360, 860);
            reader[0].installKeys(scene[0]);
            var stage = new Stage();
            stage.setTitle("Comic Translator (automatic check)");
            stage.setScene(scene[0]);
            stage.show();
        });
        picture(scene[0], out, "1-welcome");
        long start = System.nanoTime();
        Fx.run(() -> reader[0].open(List.of(pepper)));
        waitForStatus(reader[0], "Translated and saved");
        System.out.printf("first page %.1f s including loading the models%n", (System.nanoTime() - start) / 1e9);
        Fx.run(() -> ((PageView) reader[0].lookup(".page-view")).selectedProperty().set(4));
        Thread.sleep(1500); // thumbnails
        picture(scene[0], out, "2-reading");
        Fx.run(() -> {
            toggle(reader[0], "Show translation on page");
            toggle(reader[0], "Dark mode");
            ((PageView) reader[0].lookup(".page-view")).setFit(PageView.Fit.PAGE);
        });
        picture(scene[0], out, "3-dark-with-english");
        for (String sample : List.of("4-traditional-small-vertical", "6-long-scroll-strip")) {
            Fx.run(() -> {
                ((PageView) reader[0].lookup(".page-view")).setFit(PageView.Fit.WIDTH);
                reader[0].open(List.of(Path.of("data/test-pages/samples/" + sample + ".png")));
            });
            Fx.waitFor("title", () -> reader[0].titleProperty().get().contains(sample));
            waitForStatus(reader[0], "Translated and saved");
            picture(scene[0], out, sample);
        }
        Fx.run(reader[0]::close);
        Fx.failOnHiddenError();
        System.exit(0);
    }

    private static void toggle(Reader reader, String name) {
        reader.lookupAll(".toggle-button").stream().map(ToggleButton.class::cast).filter(b -> b.getText().equals(name)).findFirst().orElseThrow().fire();
    }

    private static void waitForStatus(Reader reader, String status) throws Exception {
        Fx.waitFor(status, 120, () -> reader.lookupAll(".status-bar .label").stream().anyMatch(n -> ((Label) n).getText().equals(status)));
    }

    private static void picture(Scene scene, Path out, String name) throws Exception {
        Thread.sleep(300);
        Fx.save(Fx.get(() -> scene.snapshot(null)), out.resolve(name + ".png"));
    }
}
