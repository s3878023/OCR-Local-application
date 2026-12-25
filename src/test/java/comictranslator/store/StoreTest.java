package comictranslator.store;

import static org.junit.jupiter.api.Assertions.*;

import comictranslator.page.Language;
import comictranslator.page.Languages;
import comictranslator.page.PageText;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StoreTest {
    @TempDir Path dir;

    @Test
    void keepsTheGlossaryFromBeforeOtherLanguages() throws Exception {
        try (var db = java.sql.DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("old.db")); var s = db.createStatement()) {
            s.execute("create table glossary(chinese text primary key, english text not null)");
            s.execute("insert into glossary values('萝卜头', 'Carrot')");
        }
        for (int i = 0; i < 2; i++)
            try (var store = new Store(dir.resolve("old.db"))) {
                assertEquals(Map.of("萝卜头", "Carrot"), store.glossary(Languages.DEFAULT));
            }
    }

    @Test
    void everythingSurvivesReopening() throws Exception {
        var page = new PageText(List.of(new PageText.Item(1, 2, 3, 4, true, "你好", "It's \"me\"", true)));
        var names = new LinkedHashMap<>(Map.of("萝卜头", "Carrot"));
        names.put("科魔那", "Komona");
        try (var store = new Store(dir.resolve("a/b.db"))) {
            store.savePage("k", page);
            store.saveGlossary(Languages.DEFAULT, Map.of("old", "gone"));
            store.saveGlossary(Languages.DEFAULT, names);
            store.saveSetting("dark", "true");
        }
        try (var store = new Store(dir.resolve("a/b.db"))) {
            assertEquals(page, store.page("k").orElseThrow());
            assertTrue(store.hasPage("k"));
            assertTrue(store.page("other").isEmpty());
            assertEquals(names, store.glossary(Languages.DEFAULT));
            assertEquals(Map.of(), store.glossary(new Languages(Language.CHINESE, Language.VIETNAMESE)));
            assertEquals("true", store.setting("dark", "false"));
            assertEquals("x", store.setting("missing", "x"));
        }
    }
}
