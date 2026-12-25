package comictranslator.app;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.time.Duration;
import java.util.function.BooleanSupplier;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Test;

class WelcomeViewTest {
    private volatile boolean installed, finished;
    private volatile IOException failure;
    private volatile boolean waitForStop = true;
    private WelcomeView view;

    private final ModelInstaller installer = new ModelInstaller() {
        @Override
        public boolean installed() {
            return installed;
        }

        @Override
        public void download(Progress progress, BooleanSupplier stopped) throws Exception {
            if (failure != null) throw failure;
            progress.update(1_500_000_000L, 6_600_000_000L);
            while (waitForStop && !stopped.getAsBoolean()) Thread.sleep(5);
            installed = !waitForStop;
        }
    };

    private boolean shows(String text) {
        return view.lookupAll(".label").stream().anyMatch(n -> n instanceof Label l && l.isVisible() && l.getText().contains(text));
    }

    private void open(long free, long memory) throws Exception {
        Fx.run(() -> {
            view = new WelcomeView(installer, free, memory, () -> finished = true);
            new Scene(view, 900, 600).snapshot(null);
        });
    }

    private void press() throws Exception {
        Fx.run(() -> ((Button) view.lookup(".large")).fire());
    }

    @Test
    void canStopContinueAndFinish() throws Exception {
        open(50_000_000_000L, 16L << 30);
        assertFalse(Fx.get(() -> shows("free space") || shows("may be slow")));
        press();
        Fx.waitFor("progress", () -> shows("1.5 GB of 6.6 GB"));
        press();
        Fx.waitFor("stopped", () -> shows("Your progress is saved"));
        failure = new IOException("No connection.");
        press();
        Fx.waitFor("problem", () -> shows("No connection. Check your internet connection"));
        assertFalse(finished);
        failure = null;
        waitForStop = false;
        press();
        Fx.waitFor("finished", () -> finished);
        Fx.failOnHiddenError();
    }

    @Test
    void warnsAboutSmallMacs() throws Exception {
        open(3_000_000_000L, 8L << 30);
        assertTrue(Fx.get(() -> shows("3.0 GB of free space") && shows("8 GB of memory")));
        assertEquals("about 2 hours left", WelcomeView.timeLeft(Duration.ofMinutes(125)));
    }
}
