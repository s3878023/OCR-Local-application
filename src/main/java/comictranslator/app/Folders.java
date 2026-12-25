package comictranslator.app;

import java.nio.file.Path;

/** Where the app's parts are. "ocr" and "ollama" are only read. Everything the app writes goes in the other two. */
record Folders(Path ocr, Path ollama, Path translationModels, Path data) {
    /** The version built inside the project folder. */
    static Folders project(Path root) {
        return new Folders(root.resolve("models/ocr"), root.resolve("tools/ollama"), root.resolve("models/translation"), root.resolve("data"));
    }

    /** The version people download. The app holds its own tools, and keeps the rest in one folder that is easy to find and delete. */
    static Folders standalone(Path insideApp, Path visible) {
        return new Folders(insideApp.resolve("ocr"), insideApp.resolve("ollama"), visible.resolve("models"), visible.resolve("data"));
    }

    static Folders find() {
        String insideApp = System.getProperty("comictranslator.standalone");
        if (insideApp == null) return project(Path.of(System.getProperty("comictranslator.home", "")).toAbsolutePath().normalize());
        String chosen = System.getenv("COMIC_TRANSLATOR_FOLDER"); // for tests
        return standalone(Path.of(insideApp), chosen == null ? Path.of(System.getProperty("user.home"), "Comic Translator") : Path.of(chosen));
    }
}
