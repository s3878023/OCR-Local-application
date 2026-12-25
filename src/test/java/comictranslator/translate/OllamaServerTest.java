package comictranslator.translate;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OllamaServerTest {
    @TempDir Path dir;

    @Test
    void repairsAnEmptyProgressFileWithoutLosingTheRest() throws Exception {
        Path blobs = Files.createDirectories(dir.resolve("blobs"));
        try (var data = new RandomAccessFile(blobs.resolve("sha256-ab-partial").toFile(), "rw")) {
            data.setLength(250);
        }
        String done = "{\"N\":1,\"Offset\":100,\"Size\":100,\"Completed\":100}";
        Files.writeString(blobs.resolve("sha256-ab-partial-0"), "");
        Files.writeString(blobs.resolve("sha256-ab-partial-1"), done);
        Files.writeString(blobs.resolve("sha256-ab-partial-2"), "");
        Files.writeString(blobs.resolve("sha256-cd-partial-0"), "");
        new OllamaServer(dir, dir, dir, 1).repairDownloads();
        assertEquals(done, Files.readString(blobs.resolve("sha256-ab-partial-1")));
        var last = JsonParser.parseString(Files.readString(blobs.resolve("sha256-ab-partial-2")));
        assertEquals(JsonParser.parseString("{\"N\":2,\"Offset\":200,\"Size\":50,\"Completed\":0}"), last);
        assertTrue(Files.size(blobs.resolve("sha256-ab-partial-0")) > 0);
        assertFalse(Files.exists(blobs.resolve("sha256-cd-partial-0")));
    }
}
