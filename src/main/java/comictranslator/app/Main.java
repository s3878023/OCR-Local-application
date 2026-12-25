package comictranslator.app;

import java.io.PrintStream;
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

    /** The Open window makes macOS save its size and last folder in ~/Library/Preferences, whatever home folder is set. */
    private static void removeMacSettings() {
        String home = System.getenv("COMIC_REAL_HOME");
        if (home == null) return;
        try {
            var command = new ProcessBuilder("/usr/bin/defaults", "delete", "comictranslator.app")
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
            command.environment().remove("CFFIXED_USER_HOME");
            command.environment().put("HOME", home);
            command.start().waitFor(3, java.util.concurrent.TimeUnit.SECONDS);
            Files.deleteIfExists(Path.of(home, "Library/Preferences/comictranslator.app.plist"));
        } catch (java.io.IOException | InterruptedException e) {
            System.err.println("The Open window's settings couldn't be removed: " + e);
        }
    }

    public static void main(String[] args) throws Exception {
        if (!Files.isDirectory(root().resolve("models/ocr"))) {
            // Shown by macOS, so nothing is written next to an app that was moved.
            new ProcessBuilder("/usr/bin/osascript", "-e", "display alert \"Comic Translator can't find its files\" message "
                    + "\"Keep the app in its project folder, next to the tools, models and data folders. If those are missing, run scripts/setup.sh.\"")
                    .start().waitFor();
            return;
        }
        Path data = root().resolve("data"), tmp = Files.createDirectories(data.resolve("tmp"));
        if (System.getProperty("jpackage.app-version") != null) { // the Mac app has no Terminal window to show errors in
            Path logs = Files.createDirectories(data.resolve("logs"));
            System.setErr(new PrintStream(Files.newOutputStream(logs.resolve("app.log")), true));
            Runtime.getRuntime().addShutdownHook(new Thread(Main::removeMacSettings));
        }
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
