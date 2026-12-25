package comictranslator.page;

import java.lang.Character.UnicodeScript;
import java.util.List;
import java.util.Set;

/** A language comics are written in, or can be translated into. */
public enum Language {
    ENGLISH("English", "en"),
    VIETNAMESE("Vietnamese", "vi"),
    CHINESE("Chinese", "zh"),
    SIMPLIFIED_CHINESE("Simplified Chinese", "zh-Hans"),
    TRADITIONAL_CHINESE("Traditional Chinese", "zh-Hant"),
    JAPANESE("Japanese", "ja"),
    KOREAN("Korean", "ko"),
    THAI("Thai", "th"),
    INDONESIAN("Indonesian", "id"),
    SPANISH("Spanish", "es"),
    FRENCH("French", "fr"),
    GERMAN("German", "de"),
    PORTUGUESE("Portuguese", "pt"),
    ITALIAN("Italian", "it"),
    RUSSIAN("Russian", "ru"),
    HINDI("Hindi", "hi");

    /** Languages the installed text reader knows every letter of. */
    public static final List<Language> READABLE = List.of(CHINESE, JAPANESE, ENGLISH, SPANISH, FRENCH, GERMAN, PORTUGUESE, ITALIAN, INDONESIAN);
    /** Languages the translator can write. */
    public static final List<Language> WRITABLE = java.util.Arrays.stream(values()).filter(l -> l != CHINESE).toList();

    private final String label, code;

    Language(String label, String code) {
        this.label = label;
        this.code = code;
    }

    public String code() {
        return code;
    }

    /** Chinese and Japanese are written without spaces, and one character says about as much as a word. */
    public boolean spaced() {
        return this != CHINESE && this != SIMPLIFIED_CHINESE && this != TRADITIONAL_CHINESE && this != JAPANESE;
    }

    /** Whether text found on a page is worth translating. Signs in another alphabet and page numbers aren't. */
    public boolean matches(String text) {
        if (spaced()) return text.codePoints().filter(c -> UnicodeScript.of(c) == UnicodeScript.LATIN).count() >= 2;
        var scripts = this == JAPANESE ? Set.of(UnicodeScript.HAN, UnicodeScript.HIRAGANA, UnicodeScript.KATAKANA) : Set.of(UnicodeScript.HAN);
        return text.codePoints().anyMatch(c -> scripts.contains(UnicodeScript.of(c)));
    }

    @Override
    public String toString() {
        return label;
    }
}
