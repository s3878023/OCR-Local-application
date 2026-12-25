package comictranslator.page;

/** The language a comic is written in, and the one it is read in. */
public record Languages(Language from, Language to) {
    public static final Languages DEFAULT = new Languages(Language.CHINESE, Language.ENGLISH);

    /** Short form used in saved data, for example "zh>en". */
    public String code() {
        return from.code() + ">" + to.code();
    }

    public static Languages parse(String code) {
        for (Language from : Language.READABLE)
            for (Language to : Language.WRITABLE)
                if (new Languages(from, to).code().equals(code)) return new Languages(from, to);
        return DEFAULT;
    }

    /** Where a page's translation is saved. Chinese to English keeps the plain key it had before other languages existed. */
    public String saveKey(String pageKey) {
        return equals(DEFAULT) ? pageKey : pageKey + "|" + code();
    }
}
