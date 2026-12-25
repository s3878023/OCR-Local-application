package comictranslator.app;

import comictranslator.store.Store;
import comictranslator.translate.OllamaServer;
import java.nio.file.Path;
import java.util.List;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

public final class ReaderApp extends Application {
    private Stage stage;
    private LocalPageWorker worker;
    private WelcomeView welcome;
    private Reader reader;

    @Override
    public void start(Stage stage) throws Exception {
        this.stage = stage;
        boolean standalone = System.getProperty("comictranslator.standalone") != null;
        worker = new LocalPageWorker(Main.FOLDERS, standalone ? OllamaServer.STANDALONE_PORT : OllamaServer.PROJECT_PORT);
        stage.setMinWidth(860);
        stage.setMinHeight(560);
        if (worker.installed()) showReader();
        else {
            long memory = ((com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean()).getTotalMemorySize();
            stage.setTitle("Comic Translator");
            stage.setScene(new Scene(welcome = new WelcomeView(worker, Main.FOLDERS.data().toFile().getUsableSpace(), memory, this::showReader), 1000, 640));
        }
        stage.show();
    }

    private void showReader() {
        try {
            reader = new Reader(new Store(Main.FOLDERS.data().resolve("comics.db")), worker);
        } catch (java.sql.SQLException | java.io.IOException e) {
            throw new IllegalStateException("The saved translations can't be opened", e);
        }
        if (!Project.SUPPORT_URL.isBlank()) reader.showSupport(() -> getHostServices().showDocument(Project.SUPPORT_URL));
        boolean first = stage.getScene() == null;
        var scene = new Scene(reader, 1360, 860);
        reader.installKeys(scene);
        stage.titleProperty().bind(reader.titleProperty());
        stage.setScene(scene);
        if (!first) stage.centerOnScreen();
        List<Path> files = getParameters().getUnnamed().stream().map(Path::of).toList();
        if (!files.isEmpty()) reader.open(files);
    }

    @Override
    public void stop() {
        if (reader != null) reader.close();
        else if (worker != null) {
            if (welcome != null) welcome.close();
            worker.close();
        }
        System.exit(0); // don't wait for a page that is still being translated
    }
}
