package comictranslator.book;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BooksTest {
    @TempDir Path dir;

    private static byte[] png(int width) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, 20, BufferedImage.TYPE_INT_ARGB), "png", out);
        return out.toByteArray();
    }

    private static List<String> names(Book book) {
        return IntStream.range(0, book.size()).mapToObj(book::pageName).toList();
    }

    private String error(Path path) {
        return assertThrows(BookException.class, () -> Books.open(List.of(path)).close()).getMessage();
    }

    @Test
    void folderPagesAreInNaturalOrder() throws Exception {
        for (String n : List.of("page10.png", "page2.PNG", "page1.png", ".hidden.png", "notes.txt")) Files.write(dir.resolve(n), png(10));
        Files.write(Files.createDirectory(dir.resolve("chapter 2")).resolve("1.png"), png(10));
        try (var book = Books.open(List.of(dir))) {
            assertEquals(List.of("chapter 2/1.png", "page1.png", "page2.PNG", "page10.png"), names(book));
        }
    }

    @Test
    void severalFilesBecomeSeveralComics() throws Exception {
        for (String n : List.of("ch10.cbz", "ch2.pdf", "2.png", "1.png", "notes.txt")) Files.write(dir.resolve(n), png(10));
        Path comics = Files.createDirectory(dir.resolve("series")), pictures = Files.createDirectory(dir.resolve("pictures"));
        for (String n : List.of("b.cbz", "a.zip", "._a.zip")) Files.write(comics.resolve(n), png(10));
        Files.write(pictures.resolve("1.png"), png(10));
        var found = Books.comics(Stream.of("ch10.cbz", "notes.txt", "2.png", "series", "ch2.pdf", "1.png", "pictures").map(dir::resolve).toList());
        assertEquals(List.of(List.of("1.png", "2.png"), List.of("ch2.pdf"), List.of("ch10.cbz"), List.of("pictures"), List.of("a.zip"), List.of("b.cbz")),
                found.comics().stream().map(c -> c.stream().map(p -> p.getFileName().toString()).toList()).toList());
        assertEquals(List.of(dir.resolve("notes.txt").toAbsolutePath()), found.ignored());
    }

    @Test
    void zipSkipsJunkAndLoadsPages() throws Exception {
        Path file = dir.resolve("comic.cbz");
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            for (String n : List.of("b/2.png", "b/1.png", "__MACOSX/b/._1.png", "info.xml")) {
                zip.putNextEntry(new ZipEntry(n));
                zip.write(png(n.contains("1") ? 11 : 22));
            }
        }
        try (var book = Books.open(List.of(file))) {
            assertEquals(List.of("b/1.png", "b/2.png"), names(book));
            assertEquals(11, book.load(0).image().getWidth());
            assertNotEquals(book.load(0).key(), book.load(1).key());
        }
    }

    @Test
    void keyDependsOnContentsNotName() throws Exception {
        Path a = Files.write(dir.resolve("a.png"), png(10)), b = Files.write(dir.resolve("b.png"), png(10));
        assertEquals(Books.open(List.of(a)).load(0).key(), Books.open(List.of(b)).load(0).key());
        assertEquals(2, Books.open(List.of(b, a)).size());
    }

    @Test
    void transparentPagesBecomeWhite() throws Exception {
        assertEquals(0xFFFFFFFF, Books.open(List.of(Files.write(dir.resolve("a.png"), png(10)))).load(0).image().getRGB(5, 5));
    }

    @Test
    void pdfPagesAreSharpEnoughToRead() throws Exception {
        Path file = dir.resolve("comic.pdf");
        try (var doc = new PDDocument()) {
            doc.addPage(new PDPage());
            doc.addPage(new PDPage());
            doc.save(file.toFile());
        }
        try (var book = Books.open(List.of(file))) {
            assertEquals(2, book.size());
            assertTrue(book.load(1).image().getHeight() >= 1990);
            assertNotEquals(book.load(0).key(), book.load(1).key());
        }
    }

    @Test
    void problemsAreExplained() throws Exception {
        assertTrue(error(dir).contains("no JPG"));
        assertTrue(error(dir.resolve("gone.pdf")).contains("can't be found"));
        assertTrue(error(Files.writeString(dir.resolve("x.cbz"), "no")).contains("damaged"));
        assertTrue(error(Files.writeString(dir.resolve("x.pdf"), "no")).contains("damaged"));
        assertTrue(error(Files.writeString(dir.resolve("x.cbr"), "no")).contains("CBZ"));
        assertTrue(error(Files.writeString(dir.resolve("x.txt"), "no")).contains("isn't a comic"));
        var broken = Books.open(List.of(Files.writeString(dir.resolve("x.jpg"), "no")));
        assertTrue(assertThrows(BookException.class, () -> broken.load(0)).getMessage().contains("damaged"));
        Path locked = dir.resolve("locked.pdf");
        try (var doc = new PDDocument()) {
            doc.addPage(new PDPage());
            doc.protect(new StandardProtectionPolicy("owner", "secret-test", new AccessPermission()));
            doc.save(locked.toFile());
        }
        assertTrue(error(locked).contains("password"));
    }
}
