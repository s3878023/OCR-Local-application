package comictranslator.translate;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

/** Starts the project's own copy of Ollama when it is first needed and stops it when the app closes. */
public final class OllamaServer implements AutoCloseable {
    /** Private ports, so this never clashes with another copy of Ollama. The first is also set in scripts/env.sh. */
    public static final int PROJECT_PORT = 11535, STANDALONE_PORT = 11536;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final Path folder, models, data;
    private final URI address;
    private volatile Process process;

    /** folder holds the ollama program. Models and everything Ollama writes go in the other two. */
    public OllamaServer(Path folder, Path models, Path data, int port) {
        this.folder = folder;
        this.models = models;
        this.data = data;
        this.address = URI.create("http://127.0.0.1:" + port);
    }

    public URI address() {
        return address;
    }

    /** Looks at the files, so Ollama doesn't have to be running. */
    public boolean installed(String model) {
        String[] parts = model.split(":");
        return Files.isRegularFile(models.resolve("manifests/registry.ollama.ai/library").resolve(parts[0]).resolve(parts[1]));
    }

    /** The models that are completely downloaded, with their full names. */
    public java.util.List<String> installed() {
        Path library = models.resolve("manifests/registry.ollama.ai/library");
        if (!Files.isDirectory(library)) return java.util.List.of();
        try (var files = Files.walk(library, 2)) {
            return files.filter(f -> Files.isRegularFile(f) && !f.getFileName().toString().startsWith("."))
                    .map(f -> f.getParent().getFileName() + ":" + f.getFileName()).sorted().toList();
        } catch (IOException | java.io.UncheckedIOException e) {
            return java.util.List.of();
        }
    }

    public synchronized void ensureRunning(String model) throws IOException, InterruptedException {
        ensureStarted();
        String installed = get("/api/tags");
        if (installed == null || !installed.contains("\"" + model + "\""))
            throw new IOException("The translation model \"" + model + "\" isn't installed. Close the app and open it again to download it.");
    }

    private synchronized void ensureStarted() throws IOException, InterruptedException {
        if (get("/api/version") == null) start();
    }

    /** Downloads a model from Ollama's library. Ollama checks it, and continues where an earlier download stopped. */
    public void download(String model, BiConsumer<Long, Long> progress, BooleanSupplier stopped) throws IOException, InterruptedException {
        if (get("/api/version") == null) repairDownloads();
        ensureStarted();
        var request = HttpRequest.newBuilder(address.resolve("/api/pull"))
                .POST(HttpRequest.BodyPublishers.ofString(new Gson().toJson(Map.of("model", model)))).build();
        var reply = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        var done = new HashMap<String, Long>();
        var total = new HashMap<String, Long>();
        // Closing the reply is how Ollama is told to stop. It reports several times a second, so stopping is quick.
        try (var lines = new BufferedReader(new InputStreamReader(reply.body(), StandardCharsets.UTF_8))) {
            for (String line; (line = lines.readLine()) != null; ) {
                if (stopped.getAsBoolean()) return;
                var message = JsonParser.parseString(line).getAsJsonObject();
                if (message.has("error")) throw new IOException(message.get("error").getAsString());
                if ("success".equals(message.get("status").getAsString())) return;
                if (!message.has("digest") || !message.has("total")) continue;
                String part = message.get("digest").getAsString();
                total.put(part, message.get("total").getAsLong());
                if (message.has("completed")) done.put(part, message.get("completed").getAsLong());
                progress.accept(sum(done), sum(total));
            }
        }
        throw new IOException("Ollama stopped before the download was finished.");
    }

    private static long sum(Map<String, Long> parts) {
        return parts.values().stream().mapToLong(Long::longValue).sum();
    }

    /**
     * An interruption can leave an empty progress file, which stops Ollama from continuing. A download is split into equal
     * pieces, each with its own progress file, so the empty one can be written again. Only that piece starts over.
     */
    void repairDownloads() throws IOException {
        Path blobs = models.resolve("blobs");
        if (!Files.isDirectory(blobs)) return;
        List<Path> files;
        try (var all = Files.list(blobs)) {
            files = all.filter(f -> f.getFileName().toString().contains("-partial-")).toList();
        }
        for (Path empty : files) {
            if (Files.size(empty) > 0) continue;
            String name = empty.getFileName().toString();
            String whole = name.substring(0, name.lastIndexOf('-'));
            long number = Long.parseLong(name.substring(name.lastIndexOf('-') + 1));
            long pieceSize = 0;
            for (Path f : files) {
                if (!f.getFileName().toString().startsWith(whole + "-") || Files.size(f) == 0) continue;
                var piece = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
                long n = piece.get("N").getAsLong();
                if (n > 0) pieceSize = piece.get("Offset").getAsLong() / n;
            }
            Path data = blobs.resolve(whole);
            long start = number * pieceSize, total = Files.exists(data) ? Files.size(data) : 0;
            if (pieceSize > 0 && start < total)
                Files.writeString(empty, new Gson().toJson(Map.of("N", number, "Offset", start, "Size", Math.min(pieceSize, total - start), "Completed", 0)));
            else // not enough is known, so this file is downloaded again from the start
                for (Path f : files) if (f.getFileName().toString().startsWith(whole + "-")) Files.deleteIfExists(f);
        }
    }

    private void start() throws IOException, InterruptedException {
        Path program = folder.resolve("ollama");
        if (!Files.isExecutable(program)) throw new IOException("Ollama is missing. Install the app again, or run scripts/setup.sh.");
        Files.createDirectories(models);
        Files.createDirectories(data.resolve("home"));
        Files.createDirectories(data.resolve("tmp"));
        Files.createDirectories(data.resolve("logs"));
        var builder = new ProcessBuilder(program.toString(), "serve").redirectErrorStream(true)
                .redirectOutput(data.resolve("logs/ollama.log").toFile());
        builder.environment().putAll(java.util.Map.of(
                "HOME", data.resolve("home").toString(),
                "TMPDIR", data.resolve("tmp").toString(),
                "OLLAMA_HOST", address.getAuthority(),
                "OLLAMA_MODELS", models.toString(),
                "OLLAMA_NO_CLOUD", "1",
                "OLLAMA_NOPRUNE", "1", // otherwise it deletes the finished parts of a stopped download
                "OLLAMA_MAX_LOADED_MODELS", "1"));
        process = builder.start();
        Runtime.getRuntime().addShutdownHook(new Thread(process::destroy));
        // The first start on a computer can take half a minute, while macOS checks the graphics chip.
        long end = System.nanoTime() + Duration.ofMinutes(3).toNanos();
        while (System.nanoTime() < end) {
            if (get("/api/version") != null) return;
            if (!process.isAlive()) break;
            Thread.sleep(250);
        }
        throw new IOException("Ollama didn't start. The details are in " + data.resolve("logs/ollama.log") + ".");
    }

    /** The reply, or null if nothing answers. */
    private String get(String path) throws InterruptedException {
        try {
            var reply = http.send(HttpRequest.newBuilder(address.resolve(path)).timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofString());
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
