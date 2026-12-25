package comictranslator.ocr;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** Scores OCR output against the known text. Punctuation and spaces are ignored. */
final class Accuracy {
    record Score(int characters, int errors, int linesOutside, List<String> mistakes) {
        double percent() {
            return 100.0 * Math.max(0, characters - errors) / characters;
        }
    }

    static Score score(SamplePages.Page page, List<TextLine> lines) {
        int characters = 0, errors = 0, used = 0;
        var mistakes = new java.util.ArrayList<String>();
        for (var bubble : page.bubbles()) {
            var inside = lines.stream().filter(l -> bubble.area().contains(l.box().centerX(), l.box().centerY()))
                    .sorted(bubble.vertical()
                            ? Comparator.<TextLine>comparingDouble(l -> -l.box().centerX())
                            : Comparator.<TextLine>comparingDouble(l -> l.box().centerY()))
                    .toList();
            used += inside.size();
            String expected = clean(String.join("", bubble.lines()));
            String actual = clean(inside.stream().map(TextLine::text).collect(Collectors.joining()));
            int distance = distance(expected, actual);
            characters += expected.length();
            errors += Math.min(distance, expected.length());
            if (distance > 0) mistakes.add(expected + " -> " + actual);
        }
        return new Score(characters, errors, lines.size() - used, mistakes);
    }

    private static String clean(String text) {
        return text.replaceAll("[^\\p{IsHan}\\p{IsAlphabetic}\\p{IsDigit}]", "");
    }

    static int distance(String a, String b) {
        var row = new int[b.length() + 1];
        for (int j = 0; j < row.length; j++) row[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int diagonal = row[0];
            row[0] = i;
            for (int j = 1; j < row.length; j++) {
                int next = Math.min(Math.min(row[j], row[j - 1]) + 1, diagonal + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                diagonal = row[j];
                row[j] = next;
            }
        }
        return row[b.length()];
    }
}
