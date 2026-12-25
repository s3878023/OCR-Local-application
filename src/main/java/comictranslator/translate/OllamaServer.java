package comictranslator.translate;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/** Starts the project's own copy of Ollama when it is first needed and stops it when the app closes. */
public final class OllamaServer implements AutoCloseable {
    /** A private port, so this never clashes with another copy of Ollama. Also set in scripts/env.sh. */
    public static final URI ADDRESS = URI.create("http://127.0.0.1:11535");

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final Path root;
    private Process process;

    public OllamaServer(Path root) {
        this.root = root;
    }

    public synchronized void ensureRunning(String model) throws IOException, InterruptedException {
        if (get("/api/version") == null) start();
        String models = get("/api/tags");
        if (models == null || !models.contains("\"" + model + "\""))
            throw new IOException("The translation model \"" + model + "\" isn't installed. Run scripts/setup.sh to install it.");
    }

    private void start() throws IOException, InterruptedException {
        Path program = root.resolve("tools/ollama/ollama"), data = root.resolve("data");
        if (!Files.isExecutable(program)) throw new IOException("Ollama isn't installed in this folder. Run scripts/setup.sh to install it.");
        Files.createDirectories(data.resolve("home"));
        Files.createDirectories(data.resolve("tmp"));
        Files.createDirectories(data.resolve("logs"));
        var builder = new ProcessBuilder(program.toString(), "serve").redirectErrorStream(true)
                .redirectOutput(data.resolve("logs/ollama.log").toFile());
        builder.environment().putAll(java.util.Map.of(
                "HOME", data.resolve("home").toString(),
                "TMPDIR", data.resolve("tmp").toString(),
                "OLLAMA_HOST", ADDRESS.getAuthority(),
                "OLLAMA_MODELS", root.resolve("models/translation").toString(),
                "OLLAMA_NO_CLOUD", "1",
                "OLLAMA_MAX_LOADED_MODELS", "1"));
        process = builder.start();
        Runtime.getRuntime().addShutdownHook(new Thread(process::destroy));
        for (int i = 0; i < 120; i++) {
            if (get("/api/version") != null) return;
            if (!process.isAlive()) break;
            Thread.sleep(250);
        }
        throw new IOException("Ollama didn't start. The details are in data/logs/ollama.log.");
    }

    /** The reply, or null if nothing answers. */
    private String get(String path) throws InterruptedException {
        try {
            var reply = http.send(HttpRequest.newBuilder(ADDRESS.resolve(path)).timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofString());
            return reply.statusCode() == 200 ? reply.body() : null;
        } catch (IOException e) {
            return null;
        }
    }

    /** Doesn't wait for the lock, so closing the app works even while Ollama is starting. */
    @Override
    public void close() {
        Process p = process;
        if (p == null) return;
        p.destroy();
        try {
            if (!p.waitFor(5, TimeUnit.SECONDS)) p.destroyForcibly();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
