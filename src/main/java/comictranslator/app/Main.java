package comictranslator.app;

import java.nio.file.Files;
import java.nio.file.Path;
import javafx.application.Application;

/** Starts the app. Keeps every file the app writes inside the project folder. */
public final class Main {
    private Main() {}

    /** The folder holding tools, models and data. */
    static Path root() {
        return Path.of(System.getProperty("comictranslator.home", "")).toAbsolutePath().normalize();
    }

    public static void main(String[] args) throws Exception {
        Path data = root().resolve("data"), tmp = Files.createDirectories(data.resolve("tmp"));
        // These libraries would otherwise write into hidden folders in the home folder.
        System.setProperty("java.io.tmpdir", tmp.toString());
        System.setProperty("org.sqlite.tmpdir", tmp.toString());
        System.setProperty("pdfbox.fontcache", tmp.toString());
        System.setProperty("javafx.cachedir", tmp.resolve("javafx").toString());
        System.setProperty("apple.awt.UIElement", "true"); // no second Dock icon from the image library
        System.setProperty("java.awt.headless", "true");
        Application.launch(ReaderApp.class, args);
    }
}
