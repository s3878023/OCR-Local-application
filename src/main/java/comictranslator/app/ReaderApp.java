package comictranslator.app;

import comictranslator.store.Store;
import java.nio.file.Path;
import java.util.List;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

public final class ReaderApp extends Application {
    private Reader reader;

    @Override
    public void start(Stage stage) throws Exception {
        reader = new Reader(new Store(Main.root().resolve("data/comics.db")), new LocalPageWorker(Main.root()));
        var scene = new Scene(reader, 1360, 860);
        reader.installKeys(scene);
        stage.titleProperty().bind(reader.titleProperty());
        stage.setMinWidth(860);
        stage.setMinHeight(560);
        stage.setScene(scene);
        stage.show();
        List<Path> files = getParameters().getUnnamed().stream().map(Path::of).toList();
        if (!files.isEmpty()) reader.open(files);
    }

    @Override
    public void stop() {
        if (reader != null) reader.close();
        System.exit(0); // don't wait for a page that is still being translated
    }
}
