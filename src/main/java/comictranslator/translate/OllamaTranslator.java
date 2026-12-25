package comictranslator.translate;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import comictranslator.page.Language;
import comictranslator.page.Languages;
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
    private static final Pattern FINISHED = Pattern.compile("[{,]\\s*\"(\\d{1,4})\"\\s*:\\s*(\"(?:[^\"\\\\]|\\\\.)*+\")");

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
    public List<String> translate(List<String> bubbles, Languages languages, Map<String, String> glossary) throws IOException, InterruptedException {
        if (bubbles.isEmpty()) return List.of();
        var used = new java.util.LinkedHashMap<String, String>();
        glossary.forEach((chinese, english) -> {
            if (bubbles.stream().anyMatch(b -> b.toLowerCase(java.util.Locale.ROOT).contains(chinese.toLowerCase(java.util.Locale.ROOT)))) used.put(chinese, english);
        });
        var numbered = new StringBuilder();
        for (int i = 0; i < bubbles.size(); i++) numbered.append('[').append(i + 1).append("] ").append(shorten(bubbles.get(i))).append('\n');
        // Models sometimes repeat themselves without end, above all on drawn-out sounds. These limits are generous for a
        // real translation, and stop one page from holding up the rest of the comic.
        int letters = bubbles.stream().mapToInt(b -> shorten(b).length()).sum();
        int longest = bubbles.stream().mapToInt(b -> shorten(b).length()).max().getAsInt();
        // One Chinese character says as much as a whole word, and most languages need more word pieces than English.
        int perLetter = (languages.from().spaced() ? 1 : 3) + (languages.to() == Language.ENGLISH ? 0 : 2);
        int limit = Math.min(2048, 80 + 15 * bubbles.size() + perLetter * letters);
        String[] result = translationOnlyModel
                ? readNumbered(ask(plainPrompt(numbered.toString().strip(), languages, used), null, limit), bubbles.size())
                : readJson(ask(instructions(bubbles.size(), languages, used) + "\n\n" + numbered, schema(bubbles.size(), Math.min(600, 60 + (languages.from().spaced() ? 3 : 8) * longest)), limit), bubbles.size());
        // If the model skipped a bubble, ask for that one alone rather than leaving a gap.
        for (int i = 0; i < result.length; i++)
            if (result[i] == null || result[i].isBlank()) {
                String bubble = shorten(bubbles.get(i));
                result[i] = ask(plainPrompt(bubble, languages, used), null, 40 + perLetter * bubble.length()).strip();
            }
        return Arrays.stream(result).map(OllamaTranslator::tidy).toList();
    }

    /** 啊啊啊啊啊啊 becomes 啊啊啊: it means the same, and long repeats set the model off. */
    static String shorten(String chinese) {
        return chinese.replaceAll("(\\P{N})\\1{3,}", "$1$1$1");
    }

    /** "Ahhhhhhhhh" becomes "Ahhh", and "ha ha ha ha ha ha" becomes "ha ha ha". */
    static String tidy(String english) {
        return english.replaceAll("(\\P{N}{1,12}?)\\1{4,}", "$1$1$1").strip();
    }

    private static String instructions(int count, Languages languages, Map<String, String> glossary) {
        return """
                You translate %s comics into natural, lively %s. Below is all the text on one page, in reading \
                order. Each numbered item is one speech bubble, caption or sound effect.
                - Use the whole page as context, but translate each item separately and keep its number.
                - Write what a character would really say. Keep the tone, jokes and emotion. Add nothing.
                - Turn sound effects into short %s comic sound effects.
                - Answer in %s only, as one translation for each number from 1 to %d: {"1": "...", "2": "..."}""".formatted(languages.from(), languages.to(), languages.to(), languages.to(), count)
                + (glossary.isEmpty() ? "" : "\n- Always use these names: " + names(glossary));
    }

    /** The wording TranslateGemma was trained on. */
    private static String plainPrompt(String text, Languages languages, Map<String, String> glossary) {
        String from = languages.from().toString(), to = languages.to().toString();
        return "You are a professional " + from + " (" + languages.from().code() + ") to " + to + " (" + languages.to().code() + ") translator. Your goal is to accurately convey the meaning "
                + "and nuances of the original " + from + " text while adhering to " + to + " grammar, vocabulary, and cultural "
                + "sensitivities.\nProduce only the " + to + " translation, without any additional explanations or commentary."
                + (glossary.isEmpty() ? "" : " Always use these names: " + names(glossary) + ".")
                + " Please translate the following " + from + " text into " + to + ":\n\n\n" + text;
    }

    private static String names(Map<String, String> glossary) {
        return String.join("; ", glossary.entrySet().stream().map(e -> e.getKey() + " = " + e.getValue()).toList());
    }

    /** {"1": "...", "2": "..."}: writing is the slowest step, so the reply holds little besides the translations. */
    private static Object schema(int count, int maxLength) {
        var numbers = new java.util.LinkedHashMap<String, Object>(); // the model fills them in this order
        for (int i = 1; i <= count; i++) numbers.put(String.valueOf(i), Map.of("type", "string", "maxLength", maxLength));
        return Map.of("type", "object", "required", List.copyOf(numbers.keySet()), "properties", numbers);
    }

    private String ask(String prompt, Object format, int limit) throws IOException, InterruptedException {
        var body = new java.util.HashMap<String, Object>(Map.of("model", model, "stream", false,
                "messages", List.of(Map.of("role", "user", "content", prompt)),
                "options", Map.of("temperature", 0, "num_ctx", 4096, "num_predict", limit)));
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
            JsonObject items = JsonParser.parseString(reply).getAsJsonObject();
            for (int i = 1; i <= count; i++) if (items.has(String.valueOf(i))) put(result, i, items.get(String.valueOf(i)).getAsString());
        } catch (JsonParseException | IllegalStateException | UnsupportedOperationException e) {
            // A reply that was cut off: keep the finished items, the caller asks again for the rest.
            var finished = FINISHED.matcher(reply);
            while (finished.find()) put(result, Integer.parseInt(finished.group(1)), JsonParser.parseString(finished.group(2)).getAsString());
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
