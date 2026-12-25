package comictranslator.translate;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

/** Uses a pretend Ollama, so these tests are quick and need no model. */
class OllamaTranslatorTest {
    private final List<String> requests = new CopyOnWriteArrayList<>();

    private List<String> translate(String model, int status, List<String> replies, List<String> bubbles, Map<String, String> glossary) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            requests.add(new String(exchange.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            String reply = replies.get(Math.min(requests.size(), replies.size()) - 1);
            byte[] body = new com.google.gson.Gson().toJson(Map.of("message", Map.of("content", reply))).getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            return new OllamaTranslator(URI.create("http://127.0.0.1:" + server.getAddress().getPort()), model).translate(bubbles, comictranslator.page.Languages.DEFAULT, glossary);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void keepsTheOrderEvenIfTheModelDoesNot() throws Exception {
        var reply = "{\"2\":\"Run!\",\"1\":\"Hi.\"}";
        assertEquals(List.of("Hi.", "Run!"), translate("qwen", 200, List.of(reply), List.of("你好", "快跑"), Map.of()));
        assertEquals(1, requests.size());
    }

    @Test
    void asksAgainForAMissingBubble() throws Exception {
        assertEquals(List.of("Hi.", "Run!"), translate("translategemma", 200, List.of("[1] Hi.", "Run!"), List.of("你好", "快跑"), Map.of()));
        assertEquals(2, requests.size());
    }

    @Test
    void sendsOnlyGlossaryNamesFoundOnThePage() throws Exception {
        translate("translategemma", 200, List.of("[1] Carrot!"), List.of("萝卜头！"), Map.of("萝卜头", "Carrot", "小辣椒", "Pepper"));
        assertTrue(requests.getFirst().contains("Carrot"));
        assertFalse(requests.getFirst().contains("Pepper"));
    }

    @Test
    void reportsErrorsAndSkipsEmptyPages() throws Exception {
        assertThrows(IOException.class, () -> translate("qwen", 500, List.of("x"), List.of("你好"), Map.of()));
        requests.clear();
        assertEquals(List.of(), translate("qwen", 200, List.of("x"), List.of(), Map.of()));
        assertEquals(0, requests.size());
    }

    @Test
    void stopsEndlessRepeats() throws Exception {
        var reply = "{\"1\":\"A" + "h".repeat(500) + "!\", \"2\": \"Ru"; // cut off
        assertEquals(List.of("Ahhh!", "Run!"), translate("qwen", 200, List.of(reply, "Run!"), List.of("啊".repeat(40), "快跑"), Map.of()));
        assertFalse(requests.getFirst().contains("啊啊啊啊"));
        assertTrue(requests.getFirst().contains("\"num_predict\":1"), "a short page gets a small limit");
        assertEquals("Ha ha! 1000000 coins...", OllamaTranslator.tidy("Ha ha! 1000000 coins......."));
    }

    @Test
    void survivesACutOffReply() {
        assertNull(OllamaTranslator.readJson("{\"1", 1)[0]);
        assertArrayEquals(new String[] {"Say \"hi\", 2: ok", null}, OllamaTranslator.readJson("{\"1\": \"Say \\\"hi\\\", 2: ok\", \"2\": \"Wai", 2));
    }
}
