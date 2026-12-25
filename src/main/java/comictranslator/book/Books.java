package comictranslator.book;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

/** Opens images, folders, CBZ/ZIP files and PDFs. */
public final class Books {
    private static final List<String> IMAGES = List.of(".jpg", ".jpeg", ".png", ".webp");
    private static final long MAX_IMAGE_BYTES = 200L << 20, MAX_PIXELS = 150_000_000;
    private static final int PDF_LONG_SIDE = 2000, MAX_FOLDER_DEPTH = 4;

    static {
        ImageIO.setUseCache(false);
    }

    private Books() {}

    /** Each comic is what open() needs. Files that aren't comics are only listed, so they don't stop the rest. */
    public record Selection(List<List<Path>> comics, List<Path> ignored) {}

    /**
     * Sorts out what was dropped or chosen: every CBZ, ZIP, PDF and folder is a comic of its own, and loose images together
     * are one comic. A folder that holds comic files instead of images stands for those files.
     */
    public static Selection comics(List<Path> paths) throws IOException {
        for (Path p : paths) mustExist(p);
        var comics = new java.util.ArrayList<List<Path>>();
        var images = new java.util.ArrayList<Path>();
        var ignored = new java.util.ArrayList<Path>();
        for (Path p : paths.stream().map(Path::toAbsolutePath).distinct().sorted(Comparator.comparing(p -> p.getFileName().toString(), NATURAL)).toList()) {
            if (Files.isDirectory(p)) {
                var inside = comicFiles(p);
                if (inside.isEmpty()) comics.add(List.of(p));
                else inside.forEach(f -> comics.add(List.of(f)));
            } else if (isImage(p.toString())) images.add(p);
            else if (isComicFile(p)) comics.add(List.of(p));
            else ignored.add(p);
        }
        if (!images.isEmpty()) comics.addFirst(List.copyOf(images));
        if (comics.isEmpty()) return new Selection(paths.stream().map(List::of).toList(), List.of()); // open() explains what is wrong
        return new Selection(List.copyOf(comics), List.copyOf(ignored));
    }

    /** The comic files in a folder, or nothing if the folder is itself a comic made of images. */
    private static List<Path> comicFiles(Path folder) {
        try (Stream<Path> walk = Files.walk(folder, MAX_FOLDER_DEPTH)) {
            var files = walk.filter(Files::isRegularFile).toList();
            if (files.stream().anyMatch(f -> isImage(folder.relativize(f).toString()))) return List.of();
            return files.stream().filter(Books::isComicFile).sorted(Comparator.comparing(f -> folder.relativize(f).toString(), NATURAL)).toList();
        } catch (IOException | java.io.UncheckedIOException e) {
            return List.of(); // open() explains what is wrong
        }
    }

    private static boolean isComicFile(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return !name.startsWith(".") && Stream.of(".cbz", ".zip", ".pdf").anyMatch(name::endsWith);
    }

    private static void mustExist(Path p) throws BookException {
        if (!Files.exists(p)) throw new BookException("\"" + p.getFileName() + "\" can't be found. It may have been moved or deleted.");
    }

    /** Opens one comic file or folder, or several images as one book. */
    public static Book open(List<Path> paths) throws IOException {
        if (paths.isEmpty()) throw new BookException("Nothing was selected.");
        for (Path p : paths) mustExist(p);
        if (paths.size() > 1) {
            var images = paths.stream().filter(p -> isImage(p.toString())).sorted(Comparator.comparing(Path::toString, NATURAL)).toList();
            if (images.size() != paths.size()) throw new BookException("Only images can be combined into one comic.");
            return new ImageBook(images.getFirst().toAbsolutePath().getParent().getFileName() + " (" + images.size() + " images)", images.getFirst().toAbsolutePath().getParent(), images);
        }
        Path path = paths.getFirst().toAbsolutePath();
        String name = path.getFileName().toString(), lower = name.toLowerCase(Locale.ROOT);
        if (Files.isDirectory(path)) {
            try (Stream<Path> files = Files.walk(path, MAX_FOLDER_DEPTH)) {
                var images = files.filter(f -> isImage(path.relativize(f).toString()) && Files.isRegularFile(f))
                        .sorted(Comparator.comparing(f -> path.relativize(f).toString(), NATURAL)).toList();
                if (images.isEmpty()) throw new BookException("\"" + name + "\" has no JPG, PNG or WEBP images in it.");
                return new ImageBook(name, path, images);
            } catch (java.io.UncheckedIOException e) {
                throw new BookException("\"" + name + "\" can't be read. macOS may be blocking access to that folder.", e);
            }
        }
        if (isImage(lower)) return new ImageBook(name, path.getParent(), List.of(path));
        if (lower.endsWith(".cbz") || lower.endsWith(".zip")) return new ZipBook(name, path);
        if (lower.endsWith(".pdf")) return new PdfBook(name, path);
        if (lower.endsWith(".cbr") || lower.endsWith(".rar")) throw new BookException("CBR and RAR files aren't supported. Convert \"" + name + "\" to CBZ, or unpack it and open the folder.");
        throw new BookException("\"" + name + "\" isn't a comic this app can open. Use JPG, PNG, WEBP, CBZ, ZIP, PDF or a folder of images.");
    }

    /** Skips hidden files and the extra files macOS adds to ZIPs. */
    static boolean isImage(String path) {
        String lower = path.toLowerCase(Locale.ROOT).replace('\\', '/');
        if (lower.startsWith("__macosx/") || lower.contains("/__macosx/")) return false;
        String file = lower.substring(lower.lastIndexOf('/') + 1);
        return !file.startsWith(".") && IMAGES.stream().anyMatch(file::endsWith);
    }

    private static final Pattern PARTS = Pattern.compile("(?<=\\d)(?=\\D)|(?<=\\D)(?=\\d)");

    /** Sorts "page 2" before "page 10". */
    static final Comparator<String> NATURAL = (a, b) -> {
        String[] x = PARTS.split(a.toLowerCase(Locale.ROOT)), y = PARTS.split(b.toLowerCase(Locale.ROOT));
        for (int i = 0; i < Math.min(x.length, y.length); i++) {
            boolean numbers = x[i].matches("[0-9]+") && y[i].matches("[0-9]+");
            int c = numbers ? new BigInteger(x[i]).compareTo(new BigInteger(y[i])) : x[i].compareTo(y[i]);
            if (c != 0) return c;
        }
        return x.length != y.length ? Integer.compare(x.length, y.length) : a.compareTo(b);
    };

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String keyOf(byte[] bytes) {
        return HexFormat.of().formatHex(sha256().digest(bytes));
    }

    private static PageImage decode(byte[] bytes, String name) throws IOException {
        try (var in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new BookException("\"" + name + "\" is damaged or isn't really an image.");
            var reader = readers.next();
            try {
                reader.setInput(in);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) throw new BookException("\"" + name + "\" is too large to open.");
                return new PageImage(keyOf(bytes), opaque(reader.read(0)));
            } finally {
                reader.dispose();
            }
        } catch (BookException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new BookException("\"" + name + "\" is damaged or uses a format this app can't read.", e);
        }
    }

    /** Transparent areas become white, like paper. */
    private static BufferedImage opaque(BufferedImage image) {
        if (image.getType() == BufferedImage.TYPE_INT_RGB) return image;
        var copy = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = copy.createGraphics();
        g.drawImage(image, 0, 0, java.awt.Color.WHITE, null);
        g.dispose();
        return copy;
    }

    private static byte[] readLimited(InputStream in, String name) throws IOException {
        byte[] bytes = in.readNBytes((int) MAX_IMAGE_BYTES + 1);
        if (bytes.length > MAX_IMAGE_BYTES) throw new BookException("\"" + name + "\" is too large to open.");
        return bytes;
    }

    private record ImageBook(String title, Path root, List<Path> files) implements Book {
        @Override
        public int size() {
            return files.size();
        }

        @Override
        public String pageName(int index) {
            return root.relativize(files.get(index).toAbsolutePath()).toString();
        }

        @Override
        public String key(int index) throws IOException {
            return keyOf(read(index));
        }

        @Override
        public PageImage load(int index) throws IOException {
            return decode(read(index), pageName(index));
        }

        private byte[] read(int index) throws IOException {
            try (var in = Files.newInputStream(files.get(index))) {
                return readLimited(in, pageName(index));
            } catch (java.nio.file.NoSuchFileException e) {
                throw new BookException("\"" + pageName(index) + "\" was moved or deleted.", e);
            }
        }
    }

    private static final class ZipBook implements Book {
        private final String title;
        private final ZipFile zip;
        private final List<? extends ZipEntry> pages;

        ZipBook(String title, Path path) throws IOException {
            this.title = title;
            this.zip = openZip(title, path);
            pages = zip.stream().filter(e -> !e.isDirectory() && isImage(e.getName())).sorted(Comparator.comparing(ZipEntry::getName, NATURAL)).toList();
            if (pages.isEmpty()) {
                zip.close();
                throw new BookException("\"" + title + "\" has no JPG, PNG or WEBP images in it.");
            }
        }

        private static ZipFile openZip(String title, Path path) throws IOException {
            try {
                return new ZipFile(path.toFile(), StandardCharsets.UTF_8);
            } catch (ZipException e) {
                try { // Older Chinese ZIP files store file names in GB18030.
                    return new ZipFile(path.toFile(), Charset.forName("GB18030"));
                } catch (IOException again) {
                    throw new BookException("\"" + title + "\" is damaged, or isn't really a ZIP or CBZ file.", e);
                }
            }
        }

        @Override
        public String title() {
            return title;
        }

        @Override
        public int size() {
            return pages.size();
        }

        @Override
        public String pageName(int index) {
            return pages.get(index).getName();
        }

        @Override
        public String key(int index) throws IOException {
            return keyOf(read(index));
        }

        @Override
        public PageImage load(int index) throws IOException {
            return decode(read(index), pageName(index));
        }

        private byte[] read(int index) throws IOException {
            try (var in = zip.getInputStream(pages.get(index))) {
                return readLimited(in, pageName(index));
            } catch (ZipException e) {
                throw new BookException("\"" + pageName(index) + "\" is damaged, or the file is password-protected.", e);
            }
        }

        @Override
        public void close() throws IOException {
            zip.close();
        }
    }

    private static final class PdfBook implements Book {
        private final String title, key;
        private final PDDocument document;

        PdfBook(String title, Path path) throws IOException {
            this.title = title;
            try {
                document = Loader.loadPDF(path.toFile());
            } catch (InvalidPasswordException e) {
                throw new BookException("\"" + title + "\" is protected by a password, so it can't be opened.", e);
            } catch (IOException e) {
                throw new BookException("\"" + title + "\" is damaged, or isn't really a PDF.", e);
            }
            var digest = sha256();
            try (var in = new DigestInputStream(Files.newInputStream(path), digest)) {
                in.transferTo(java.io.OutputStream.nullOutputStream());
            }
            key = HexFormat.of().formatHex(digest.digest());
            if (size() == 0) {
                document.close();
                throw new BookException("\"" + title + "\" has no pages.");
            }
        }

        @Override
        public String title() {
            return title;
        }

        @Override
        public int size() {
            return document.getNumberOfPages();
        }

        @Override
        public String pageName(int index) {
            return "Page " + (index + 1);
        }

        @Override
        public String key(int index) {
            return key + "#" + index;
        }

        /** PDFBox can draw only one page at a time. */
        @Override
        public synchronized PageImage load(int index) throws IOException {
            var box = document.getPage(index).getCropBox();
            // Sharp enough for small text. Long strips keep a readable width.
            float scale = Math.max(PDF_LONG_SIDE / Math.max(box.getWidth(), box.getHeight()), 1000 / box.getWidth());
            scale = (float) Math.min(scale, Math.sqrt(MAX_PIXELS / 4.0 / (box.getWidth() * box.getHeight())));
            try {
                return new PageImage(key(index), new PDFRenderer(document).renderImage(index, scale, ImageType.RGB));
            } catch (IOException | RuntimeException e) {
                throw new BookException("Page " + (index + 1) + " of \"" + title + "\" can't be shown.", e);
            }
        }

        @Override
        public synchronized void close() throws IOException {
            document.close();
        }
    }
}
