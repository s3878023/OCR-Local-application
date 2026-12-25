package comictranslator.app;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;

/** Runs JavaFX code from tests. The toolkit can only be started once, so every test shares it. */
public final class Fx {
    private static volatile Throwable hiddenError;

    static {
        Platform.setImplicitExit(false);
        try {
            Platform.startup(() -> {});
            Platform.runLater(() -> Thread.currentThread().setUncaughtExceptionHandler((t, e) -> hiddenError = e));
        } catch (IllegalStateException alreadyRunning) {
            // fine
        }
    }

    private Fx() {}

    /** Errors inside the window don't stop a test by themselves, so each test checks for them at the end. */
    static void failOnHiddenError() {
        Throwable e = hiddenError;
        hiddenError = null;
        if (e != null) throw new AssertionError("The window hit an error", e);
    }

    public static void later(Runnable work) {
        Platform.runLater(work);
    }

    static <T> T get(Callable<T> work) throws Exception {
        var result = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try {
                result.complete(work.call());
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        return result.get(10, TimeUnit.SECONDS);
    }

    static void run(Runnable work) throws Exception {
        get(() -> {
            work.run();
            return null;
        });
    }

    static void waitFor(String what, Callable<Boolean> condition) throws Exception {
        waitFor(what, 10, condition);
    }

    static void waitFor(String what, int seconds, Callable<Boolean> condition) throws Exception {
        long end = System.nanoTime() + seconds * 1_000_000_000L;
        while (!get(condition)) {
            if (System.nanoTime() > end) throw new AssertionError("Waited too long for: " + what);
            Thread.sleep(20);
        }
    }

    static void save(javafx.scene.image.Image image, Path file) throws Exception {
        int w = (int) image.getWidth(), h = (int) image.getHeight();
        var copy = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) copy.setRGB(x, y, image.getPixelReader().getArgb(x, y));
        Files.createDirectories(file.toAbsolutePath().getParent());
        javax.imageio.ImageIO.write(copy, "png", file.toFile());
    }
}
