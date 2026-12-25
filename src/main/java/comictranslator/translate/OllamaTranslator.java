package comictranslator.translate;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Translates with a model running in Ollama on this computer. */
public final class OllamaTranslator implements Translator {
    private static final Gson GSON = new Gson();
    private static final Pattern NUMBERED = Pattern.compile("^\\s*\\[?(\\d+)[\\].:]\\s*(.+)$");

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final URI address;
    private final String model;
    private final boolean translationOnlyModel;

    public OllamaTranslator(URI server, String model) {
        this.address = server.resolve("/api/chat");
        this.model = model;
        this.translationOnlyModel = model.startsWith("translategemma");
    }

    @Override
    public List<String> translate(List<String> bubbles, Map<String, String> glossary) throws IOException, InterruptedException {
        if (bubbles.isEmpty()) return List.of();
        var used = new java.util.LinkedHashMap<String, String>();
        glossary.forEach((chinese, english) -> {
            if (bubbles.stream().anyMatch(b -> b.contains(chinese))) used.put(chinese, english);
        });
        var numbered = new StringBuilder();
        for (int i = 0; i < bubbles.size(); i++) numbered.append('[').append(i + 1).append("] ").append(bubbles.get(i)).append('\n');
        String[] result = translationOnlyModel
                ? readNumbered(ask(plainPrompt(numbered.toString().strip(), used), null), bubbles.size())
                : readJson(ask(instructions(bubbles.size(), used) + "\n\n" + numbered, schema(bubbles.size())), bubbles.size());
        // If the model skipped a bubble, ask for that one alone rather than leaving a gap.
        for (int i = 0; i < result.length; i++)
            if (result[i] == null || result[i].isBlank()) result[i] = ask(plainPrompt(bubbles.get(i), used), null).strip();
        return Arrays.asList(result);
    }

    private static String instructions(int count, Map<String, String> glossary) {
        return """
                You translate Chinese comics into natural, lively English. Below is all the text on one page, in reading \
                order. Each numbered item is one speech bubble, caption or sound effect.
                - Use the whole page as context, but translate each item separately and keep its number.
                - Write what a character would really say. Keep the tone, jokes and emotion. Add nothing.
                - Turn sound effects into short English comic sound effects.
                - Return exactly %d items, in English only.""".formatted(count)
                + (glossary.isEmpty() ? "" : "\n- Always use these names: " + names(glossary));
    }

    /** The wording TranslateGemma was trained on. */
    private static String plainPrompt(String text, Map<String, String> glossary) {
        return "You are a professional Chinese (zh) to English (en) translator. Your goal is to accurately convey the meaning "
                + "and nuances of the original Chinese text while adhering to English grammar, vocabulary, and cultural "
                + "sensitivities.\nProduce only the English translation, without any additional explanations or commentary."
                + (glossary.isEmpty() ? "" : " Always use these names: " + names(glossary) + ".")
                + " Please translate the following Chinese text into English:\n\n\n" + text;
    }

    private static String names(Map<String, String> glossary) {
        return String.join("; ", glossary.entrySet().stream().map(e -> e.getKey() + " = " + e.getValue()).toList());
    }

    private static Object schema(int count) {
        var item = Map.of("type", "object", "required", List.of("number", "english"),
                "properties", Map.of("number", Map.of("type", "integer"), "english", Map.of("type", "string")));
        return Map.of("type", "object", "required", List.of("items"),
                "properties", Map.of("items", Map.of("type", "array", "minItems", count, "maxItems", count, "items", item)));
    }

    private String ask(String prompt, Object format) throws IOException, InterruptedException {
        var body = new java.util.HashMap<String, Object>(Map.of("model", model, "stream", false,
                "messages", List.of(Map.of("role", "user", "content", prompt)),
                "options", Map.of("temperature", 0, "num_ctx", 4096, "num_predict", 2048)));
        if (format != null) body.put("format", format);
        if (!translationOnlyModel) body.put("think", false);
        var request = HttpRequest.newBuilder(address).timeout(Duration.ofMinutes(4))
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body))).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IOException("Ollama answered with an error: " + response.body());
        return JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonObject("message").get("content").getAsString();
    }

    static String[] readJson(String reply, int count) {
        var result = new String[count];
        try {
            for (var element : JsonParser.parseString(reply).getAsJsonObject().getAsJsonArray("items")) {
                JsonObject item = element.getAsJsonObject();
                put(result, item.get("number").getAsInt(), item.get("english").getAsString());
            }
        } catch (JsonParseException | IllegalStateException | NullPointerException e) {
            // A reply that was cut off: keep what arrived, the caller asks again for the rest.
        }
        return result;
    }

    static String[] readNumbered(String reply, int count) {
        var result = new String[count];
        int current = 0;
        for (String line : reply.lines().toList()) {
            var m = NUMBERED.matcher(line);
            if (m.matches()) put(result, current = Integer.parseInt(m.group(1)), m.group(2));
            else if (!line.isBlank() && current >= 1 && current <= count && result[current - 1] != null)
                result[current - 1] += " " + line.strip();
        }
        return result;
    }

    private static void put(String[] result, int number, String english) {
        if (number >= 1 && number <= result.length) result[number - 1] = english.strip().replaceFirst("^\\[\\d+]\\s*", "");
    }
}
