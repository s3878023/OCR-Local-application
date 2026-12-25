package comictranslator.app;

import java.time.Duration;
import java.util.Locale;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** The first screen a new user sees. It downloads the translation model, then hands over to the reader. */
final class WelcomeView extends StackPane {
    private static final long SPARE_BYTES = 2_000_000_000L, COMFORTABLE_MEMORY = 15L << 30;

    private final ModelInstaller installer;
    private final Runnable finished;
    private final Label status = new Label(), error = new Label();
    private final ProgressBar bar = new ProgressBar(0);
    private final Button action = new Button();
    private volatile boolean stopped = true;
    private boolean running;
    private Thread work;
    private long startedAt, startedFrom = -1;

    WelcomeView(ModelInstaller installer, long freeBytes, long memoryBytes, Runnable finished) {
        this.installer = installer;
        this.finished = finished;
        getStyleClass().addAll("reader", "first-run");
        getStylesheets().add(WelcomeView.class.getResource("/comictranslator/reader.css").toExternalForm());

        var heading = new Label("Welcome to Comic Translator");
        heading.getStyleClass().add("welcome-title");
        var intro = text("Read comics in your own language. Everything runs on this Mac, so your comics stay private and it works offline.");
        var need = text("There is one thing to download first: the translator, " + gigabytes(ModelInstaller.DOWNLOAD_BYTES)
                + ". You only do this once. You can stop and continue whenever you like.");
        var source = text("Qwen 3.5, a free model from Ollama's library (ollama.com). It is kept in the \"Comic Translator\" folder in your home folder.");
        source.getStyleClass().add("quiet");
        var content = new VBox(14, heading, intro, need, source);
        if (memoryBytes < COMFORTABLE_MEMORY)
            content.getChildren().add(text("This Mac has " + Math.round(memoryBytes / (double) (1L << 30)) + " GB of memory. The app is made for 16 GB, so it may be slow here. Closing other apps helps."));
        error.setWrapText(true);
        error.getStyleClass().add("problem");
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.setVisible(false);
        action.getStyleClass().addAll("primary", "large");
        action.setDefaultButton(true);
        action.setOnAction(e -> {
            if (running) stop();
            else start();
        });
        action.setText("Download the translator");
        showError(freeBytes < ModelInstaller.DOWNLOAD_BYTES + SPARE_BYTES
                ? "This Mac has " + gigabytes(freeBytes) + " of free space. About " + gigabytes(ModelInstaller.DOWNLOAD_BYTES + SPARE_BYTES) + " is needed, so please free some space first." : null);
        var row = new HBox(14, action, status);
        row.setAlignment(Pos.CENTER_LEFT);
        content.getChildren().addAll(error, bar, row);
        content.setMaxWidth(560);
        content.setMaxHeight(USE_PREF_SIZE);
        getChildren().setAll(content);
    }

    private void start() {
        running = true;
        stopped = false;
        startedFrom = -1;
        showError(null);
        bar.setProgress(-1);
        bar.setVisible(true);
        status.setText("Starting…");
        action.setText("Stop for now");
        work = new Thread(() -> {
            try {
                installer.download((done, total) -> Platform.runLater(() -> show(done, total)), () -> stopped);
                Platform.runLater(() -> end(null));
            } catch (Throwable problem) {
                Platform.runLater(() -> end(problem));
            }
        }, "model download");
        work.setDaemon(true);
        work.start();
    }

    /** Called when the app closes. Gives Ollama a moment to write down how far it got. */
    void close() {
        stopped = true;
        try {
            if (work != null) work.join(3000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void stop() {
        stopped = true;
        action.setDisable(true);
        status.setText("Stopping…");
    }

    private void show(long done, long total) {
        if (stopped || total <= 0) return;
        long now = System.nanoTime();
        if (startedFrom < 0) {
            startedFrom = done;
            startedAt = now;
        }
        bar.setProgress((double) done / total);
        String left = "";
        double seconds = (now - startedAt) / 1e9;
        if (seconds > 5 && done > startedFrom) left = " · " + timeLeft(Duration.ofSeconds((long) ((total - done) * seconds / (done - startedFrom))));
        status.setText(done >= total ? "Checking the download…" : gigabytes(done) + " of " + gigabytes(total) + left);
    }

    private void end(Throwable problem) {
        running = false;
        action.setDisable(false);
        if (problem == null && installer.installed()) {
            finished.run();
            return;
        }
        action.setText("Continue the download");
        status.setText(stopped ? "Stopped. Your progress is saved." : "");
        if (stopped) return;
        String reason = problem instanceof java.io.IOException && problem.getMessage() != null ? problem.getMessage() : "Something unexpected went wrong.";
        showError("The download stopped. " + reason + " Check your internet connection, then choose Continue the download.");
        if (problem != null) problem.printStackTrace();
    }

    private void showError(String message) {
        error.setText(message == null ? "" : message);
        error.setVisible(message != null);
        error.setManaged(message != null);
    }

    static String timeLeft(Duration time) {
        long minutes = Math.max(1, Math.round(time.toSeconds() / 60.0));
        if (minutes < 60) return "about " + minutes + (minutes == 1 ? " minute left" : " minutes left");
        long hours = Math.round(minutes / 60.0);
        return "about " + hours + (hours == 1 ? " hour left" : " hours left");
    }

    static String gigabytes(long bytes) {
        return String.format(Locale.ROOT, "%.1f GB", bytes / 1e9);
    }

    private static Label text(String words) {
        var label = new Label(words);
        label.setWrapText(true);
        label.setMinHeight(USE_PREF_SIZE);
        return label;
    }
}
