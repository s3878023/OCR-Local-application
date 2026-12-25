package comictranslator.store;

import com.google.gson.Gson;
import comictranslator.page.PageText;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Saves translated pages, the glossary and settings in one SQLite file. Safe to use from several threads. */
public final class Store implements AutoCloseable {
    private static final Gson GSON = new Gson();
    private final Connection db;

    public Store(Path file) throws SQLException, IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        db = DriverManager.getConnection("jdbc:sqlite:" + file);
        try (var s = db.createStatement()) {
            s.execute("pragma journal_mode = wal");
            s.execute("create table if not exists page(key text primary key, content text not null, saved text default current_timestamp)");
            s.execute("create table if not exists glossary(chinese text primary key, english text not null)");
            s.execute("create table if not exists setting(name text primary key, value text not null)");
        }
    }

    public synchronized Optional<PageText> page(String key) throws SQLException {
        return value("select content from page where key = ?", key).map(json -> GSON.fromJson(json, PageText.class));
    }

    public synchronized boolean hasPage(String key) throws SQLException {
        return value("select '1' from page where key = ?", key).isPresent();
    }

    public synchronized void savePage(String key, PageText page) throws SQLException {
        run("insert or replace into page(key, content) values(?, ?)", key, GSON.toJson(page));
    }

    public synchronized Map<String, String> glossary() throws SQLException {
        var result = new LinkedHashMap<String, String>();
        try (var s = db.createStatement(); var r = s.executeQuery("select chinese, english from glossary order by rowid")) {
            while (r.next()) result.put(r.getString(1), r.getString(2));
        }
        return result;
    }

    public synchronized void saveGlossary(Map<String, String> entries) throws SQLException {
        db.setAutoCommit(false);
        try {
            run("delete from glossary");
            for (var e : entries.entrySet()) run("insert into glossary values(?, ?)", e.getKey(), e.getValue());
            db.commit();
        } catch (SQLException e) {
            db.rollback();
            throw e;
        } finally {
            db.setAutoCommit(true);
        }
    }

    public synchronized String setting(String name, String fallback) throws SQLException {
        return value("select value from setting where name = ?", name).orElse(fallback);
    }

    public synchronized void saveSetting(String name, String value) throws SQLException {
        run("insert or replace into setting values(?, ?)", name, value);
    }

    private Optional<String> value(String sql, String key) throws SQLException {
        try (var s = db.prepareStatement(sql)) {
            s.setString(1, key);
            try (var r = s.executeQuery()) {
                return r.next() ? Optional.of(r.getString(1)) : Optional.empty();
            }
        }
    }

    private void run(String sql, String... values) throws SQLException {
        try (var s = db.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) s.setString(i + 1, values[i]);
            s.executeUpdate();
        }
    }

    @Override
    public synchronized void close() throws SQLException {
        db.close();
    }
}
