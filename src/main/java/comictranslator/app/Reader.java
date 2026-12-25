package comictranslator.app;

import comictranslator.book.Book;
import comictranslator.book.Books;
import comictranslator.book.PageImage;
import comictranslator.page.Language;
import comictranslator.page.Languages;
import comictranslator.page.PageText;
import comictranslator.page.ReadingOrder;
import comictranslator.store.Store;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Separator;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.DragEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.util.Duration;

/**
 * The reading window. Everything slow runs on background threads and comes back through Platform.runLater. Each time
 * another page is shown the visit number goes up, so a late result for an old page is saved but never shown.
 */
final class Reader extends BorderPane implements AutoCloseable {
    private static final int THUMBNAIL_WIDTH = 104;

    private final Store store;
    private final PageWorker worker;
    private final ExecutorService loading = thread("loading"), thumbnails = thread("thumbnails"), working = thread("working"), reading = thread("reading");
    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper("Comic Translator");

    private final PageView pageView = new PageView();
    private final TextPanel textPanel;
    private final ListView<Integer> pageList = new ListView<>();
    private final Map<Integer, Image> smallPages = new HashMap<>();
    private final Set<Integer> requested = new HashSet<>();
    /** Replaced when another comic or language is chosen, so late results for the old one aren't counted. */
    private Map<Integer, Boolean> translated = new HashMap<>();
    private Languages languages = Languages.DEFAULT;
    private final ComboBox<Language> comicLanguage = new ComboBox<>(), readingLanguage = new ComboBox<>();
    private boolean settingLanguages;
    private final ComboBox<ReadingOrder> order = new ComboBox<>();
    private final Label position = new Label(), zoomLabel = new Label(), status = new Label(), errorText = new Label();
    private final HBox errorBar = new HBox(12);
    private final ProgressBar progress = new ProgressBar();
    private final ToggleButton overlay = new ToggleButton("Show on page"), dark = new ToggleButton("Dark"),
            ahead = new ToggleButton("Translate whole comic");
    private final ComboBox<String> translator = new ComboBox<>();
    private Map<String, String> translators = Map.of();
    private final javafx.scene.control.MenuButton comicsMenu = new javafx.scene.control.MenuButton();
    private final Label offerText = new Label();
    private final HBox offer = new HBox(12, offerText, button("Open next comic", "Go on to the next comic (right arrow)", this::openNext));
    private final Label bookStatus = new Label();
    private final ProgressBar bookProgress = new ProgressBar(0);
    private final Button support = new Button("Support this project");
    /** Pages that can't be opened, so translating the whole comic doesn't get stuck on them. */
    private final Set<Integer> skipped = new HashSet<>();
    private final Button previous = button("◀", "Previous page (left arrow)", () -> show(this.index - 1));
    private final Button next = button("▶", "Next page (right arrow)", this::forward);
    private final Button retry = button("Retry page", "Read and translate this page again", this::retry);
    private final VBox welcome = new VBox(16);
    private final SplitPane split;
    private final PauseTransition settle = new PauseTransition(Duration.millis(350));

    private volatile Book book;
    private Path bookPath;
    /** Everything opened together. Each comic is one file, one folder or a group of images. */
    private List<List<Path>> comics = List.of();
    private int place;
    private boolean openingComic;
    private long arrived;
    /** Later comics that are completely translated, or that can't be opened. */
    private final Set<List<Path>> finished = new HashSet<>(), broken = new HashSet<>();
    /** The comic after this one that is being translated ahead. */
    private volatile Later later;
    private int laterSearch;
    private int index;
    /** Also read by background threads, to skip work nobody is waiting for. */
    private volatile int visit;
    private int opening;
    /** The page on screen always goes first, so the rest of the comic waits while this is true. */
    private boolean pageWaiting, aheadRunning;
    private Upcoming upcoming;
    private PageImage page;
    private PageText text;

    Reader(Store store, PageWorker worker) {
        this.store = store;
        this.worker = worker;
        getStyleClass().add("reader");
        getStylesheets().add(Reader.class.getResource("/comictranslator/reader.css").toExternalForm());
        textPanel = new TextPanel(new EditActions(), languageBar());
        pageView.selectedProperty().bindBidirectional(textPanel.selectedProperty());
        pageView.hoveredProperty().bindBidirectional(textPanel.hoveredProperty());
        pageView.selectedProperty().addListener((o, a, b) -> pageView.scrollTo(b.intValue()));
        pageView.zoomProperty().addListener((o, a, b) -> zoomLabel.setText(Math.round(b.doubleValue() * 100) + "%"));

        buildPageList();
        comicsMenu.setFocusTraversable(false);
        comicsMenu.setMaxWidth(Double.MAX_VALUE);
        comicsMenu.setTooltip(new Tooltip("The comics you opened together"));
        comicsMenu.setOnShowing(e -> fillComicsMenu());
        var left = new VBox(comicsMenu, pageList);
        left.getStyleClass().add("comics");
        VBox.setVgrow(pageList, Priority.ALWAYS);
        offer.getStyleClass().add("offer");
        offer.setAlignment(Pos.CENTER);
        offer.getChildren().getLast().setFocusTraversable(false);
        offer.setManaged(false);
        offer.setVisible(false);
        var middle = new BorderPane(pageView);
        middle.setBottom(offer);
        split = new SplitPane(left, middle, textPanel);
        split.setDividerPositions(0.1, 0.72);
        SplitPane.setResizableWithParent(left, false);
        SplitPane.setResizableWithParent(textPanel, false);
        buildWelcome();
        setTop(new VBox(toolbar(), errorBar()));
        setCenter(new StackPane(split, welcome));
        setBottom(statusBar());
        acceptDrops();
        loadSettings();
        showControls(false);
    }

    ReadOnlyStringProperty titleProperty() {
        return title.getReadOnlyProperty();
    }

    // ---- Layout ----

    private ToolBar toolbar() {
        overlay.setTooltip(new Tooltip("Put the translation over the original bubbles (E)"));
        overlay.selectedProperty().bindBidirectional(pageView.overlayShownProperty());
        overlay.setOnAction(e -> remember("overlay", overlay.isSelected()));
        dark.setOnAction(e -> {
            setDark(dark.isSelected());
            remember("dark", dark.isSelected());
        });
        order.getItems().setAll(ReadingOrder.values());
        order.setTooltip(new Tooltip("The order in which bubbles are numbered"));
        order.setOnAction(e -> {
            remember("order", order.getValue().name());
            if (text != null) display(text, null);
        });
        position.setMinWidth(70);
        position.setAlignment(Pos.CENTER);
        zoomLabel.setMinWidth(46);
        zoomLabel.setAlignment(Pos.CENTER);
        ahead.setTooltip(new Tooltip("Keep translating the rest of the comic while you read"));
        ahead.setOnAction(e -> {
            remember("ahead", ahead.isSelected());
            showBookProgress();
            continueAhead();
        });
        for (var c : List.of(overlay, dark, order, ahead, translator)) c.setFocusTraversable(false);
        dark.setTooltip(new Tooltip("Dark mode"));
        setUpTranslators();
        var bar = new ToolBar(button("Open file", "Open images, CBZ, ZIP or PDF (Cmd O)", this::chooseFile),
                button("Open folder", "Open a folder of images", this::chooseFolder), line(),
                previous, position, next, line(),
                button("−", "Zoom out (Cmd −)", () -> pageView.zoomBy(1 / 1.2)), zoomLabel, button("+", "Zoom in (Cmd +)", () -> pageView.zoomBy(1.2)),
                button("Fit width", "Fit the page's width (W)", () -> pageView.setFit(PageView.Fit.WIDTH)),
                button("Fit page", "Show the whole page (P)", () -> pageView.setFit(PageView.Fit.PAGE)), line(),
                overlay, ahead, translator, retry, button("Glossary", "Fixed translations of character names", this::editGlossary), dark);
        // On a narrow window whole buttons move into the » menu, rather than every name being cut off.
        for (var c : bar.getItems()) if (c instanceof javafx.scene.control.ButtonBase b) b.setMinWidth(Region.USE_PREF_SIZE);
        return bar;
    }

    private void setUpTranslators() {
        translators = worker.translators();
        translator.getItems().setAll(translators.keySet());
        translator.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(String name) {
                return name == null ? "" : translators.getOrDefault(name, name);
            }

            @Override
            public String fromString(String shown) {
                return shown;
            }
        });
        translator.setId("translator");
        translator.setTooltip(new Tooltip("The translator to use. Pages already translated stay as they are until you choose Retry page."));
        translator.setManaged(translators.size() > 1);
        translator.setVisible(translators.size() > 1);
        String saved = setting("translator", "");
        if (translators.containsKey(saved)) worker.useTranslator(saved);
        translator.setValue(translators.containsKey(saved) ? saved : translators.keySet().stream().filter(n -> n.startsWith("qwen")).findFirst().orElse(null));
        translator.setOnAction(e -> {
            String chosen = translator.getValue();
            if (chosen == null) return;
            worker.useTranslator(chosen);
            remember("translator", chosen);
            if (book != null && !textPanel.busyProperty().get()) status.setText("New pages will use " + translators.get(chosen) + ". Choose Retry page to redo this one.");
        });
    }

    private GridPane languageBar() {
        comicLanguage.getItems().setAll(Language.READABLE);
        readingLanguage.getItems().setAll(Language.WRITABLE);
        comicLanguage.setId("comic-language");
        readingLanguage.setId("reading-language");
        comicLanguage.setTooltip(new Tooltip("The language this comic is written in"));
        readingLanguage.setTooltip(new Tooltip("The language you want to read"));
        var bar = new GridPane();
        bar.addRow(0, new Label("Comic is in"), comicLanguage);
        bar.addRow(1, new Label("Translate to"), readingLanguage);
        bar.addRow(2, new Label("Bubble order"), order);
        order.setId("order");
        for (var box : List.of(comicLanguage, readingLanguage, order)) {
            box.setMaxWidth(Double.MAX_VALUE);
            box.setFocusTraversable(false);
            GridPane.setHgrow(box, Priority.ALWAYS);
        }
        for (var box : List.of(comicLanguage, readingLanguage)) box.setOnAction(e -> chooseLanguages());
        return bar;
    }

    private void showLanguages(Languages chosen) {
        languages = chosen;
        settingLanguages = true;
        comicLanguage.setValue(chosen.from());
        readingLanguage.setValue(chosen.to());
        settingLanguages = false;
        textPanel.setLanguages(chosen);
    }

    /** Shows the same page in the newly chosen languages. Translations in the other languages stay saved. */
    private void chooseLanguages() {
        if (settingLanguages || book == null) return;
        var chosen = new Languages(comicLanguage.getValue(), readingLanguage.getValue());
        if (chosen.equals(languages)) return;
        if (chosen.from() == chosen.to()) {
            if (chosen.from() == languages.from()) {
                showLanguages(languages);
                showError("This comic is already in " + chosen.to() + ". If it isn't, change \"Comic is in\" first.");
                return;
            }
            chosen = new Languages(chosen.from(), chosen.from() == Language.ENGLISH ? Language.VIETNAMESE : Language.ENGLISH);
        }
        showLanguages(chosen);
        remember("languages", chosen.code());
        remember("languages:" + bookPath, chosen.code());
        dropLater();
        finished.clear();
        translated = new HashMap<>();
        pageList.refresh();
        showBookProgress();
        countSaved(book);
        int current = index;
        index = -1;
        show(current);
    }

    private HBox errorBar() {
        errorText.setWrapText(true);
        HBox.setHgrow(errorText, Priority.ALWAYS);
        errorText.setMaxWidth(Double.MAX_VALUE);
        errorBar.getChildren().setAll(errorText, button("Close", "Hide this message", () -> showError(null)));
        errorBar.setAlignment(Pos.CENTER_LEFT);
        errorBar.getStyleClass().add("error-bar");
        showError(null);
        return errorBar;
    }

    /** The button is hidden until there is a page to open. */
    void showSupport(Runnable openPage) {
        support.setOnAction(e -> openPage.run());
        support.setManaged(true);
        support.setVisible(true);
    }

    private HBox statusBar() {
        support.setFocusTraversable(false);
        support.setManaged(false);
        support.setVisible(false);
        progress.setPrefWidth(180);
        progress.setVisible(false);
        var space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        var bar = new HBox(12, status, progress, space, bookStatus, bookProgress, support);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("status-bar");
        return bar;
    }

    private void buildWelcome() {
        var heading = new Label("Drop a comic here");
        heading.getStyleClass().add("welcome-title");
        var hint = new Label("JPG, PNG, WEBP, CBZ, ZIP, PDF or a folder. You can drop several comics at once.");
        hint.getStyleClass().add("chinese");
        var buttons = new HBox(10, button("Open file", "Open images, CBZ, ZIP or PDF", this::chooseFile), button("Open folder", "Open a folder of images", this::chooseFolder));
        buttons.setAlignment(Pos.CENTER);
        welcome.getChildren().setAll(heading, hint, buttons);
        welcome.setAlignment(Pos.CENTER);
        welcome.getStyleClass().add("welcome");
    }

    private void buildPageList() {
        pageList.getStyleClass().add("page-list");
        pageList.setMinWidth(THUMBNAIL_WIDTH + 44);
        pageList.setFocusTraversable(false);
        pageList.setCellFactory(l -> new PageCell());
        pageList.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
            if (b != null && b != index) show(b);
        });
    }

    private final class PageCell extends ListCell<Integer> {
        private final ImageView view = new ImageView();
        private final Label caption = new Label();
        private final VBox box = new VBox(4, view, caption);

        PageCell() {
            box.setAlignment(Pos.CENTER);
        }

        @Override
        protected void updateItem(Integer item, boolean empty) {
            super.updateItem(item, empty);
            setGraphic(empty || item == null ? null : box);
            if (empty || item == null) return;
            view.setImage(smallPages.get(item));
            box.setMinHeight(smallPages.containsKey(item) ? Region.USE_COMPUTED_SIZE : 150);
            caption.setText((item + 1) + (translated.getOrDefault(item, false) ? "  ✓" : ""));
            if (!smallPages.containsKey(item)) loadThumbnail(item, this);
        }
    }

    private void loadThumbnail(int number, PageCell cell) {
        if (!requested.add(number)) return;
        Book from = book;
        var counts = translated;
        var chosen = languages;
        inBackground(thumbnails, () -> {
            // Skip pages already scrolled past, so a long book doesn't build up a queue.
            if (from != book || !Integer.valueOf(number).equals(cell.getItem())) return null;
            var loaded = from.load(number);
            return Map.entry(FxImages.thumbnail(loaded.image(), THUMBNAIL_WIDTH, 180), store.hasPage(chosen.saveKey(loaded.key())));
        }, result -> {
            if (from != book) return;
            requested.remove(number);
            if (result == null) return;
            smallPages.put(number, result.getKey());
            if (result.getValue()) markTranslated(counts, number);
            else pageList.refresh();
        }, error -> {
            if (from == book) smallPages.put(number, null); // the page itself explains the problem when opened
        });
    }

    // ---- Opening ----

    private void chooseFile() {
        var files = askForFiles();
        if (!files.isEmpty()) open(files);
    }

    private List<Path> askForFiles() {
        var chooser = new FileChooser();
        chooser.setTitle("Open a comic");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Comics", "*.cbz", "*.zip", "*.pdf", "*.jpg", "*.jpeg", "*.png", "*.webp"));
        startFolder().ifPresent(chooser::setInitialDirectory);
        List<File> files = chooser.showOpenMultipleDialog(getScene().getWindow());
        return files == null ? List.of() : files.stream().map(File::toPath).toList();
    }

    private void chooseFolder() {
        var folder = askForFolder();
        if (!folder.isEmpty()) open(folder);
    }

    private List<Path> askForFolder() {
        var chooser = new DirectoryChooser();
        chooser.setTitle("Open a folder of images or comics");
        startFolder().ifPresent(chooser::setInitialDirectory);
        File folder = chooser.showDialog(getScene().getWindow());
        return folder == null ? List.of() : List.of(folder.toPath());
    }

    private Optional<File> startFolder() {
        String saved = setting("folder", "");
        return saved.isEmpty() || !Files.isDirectory(Path.of(saved)) ? Optional.empty() : Optional.of(new File(saved));
    }

    /** Opens one or more comics. They replace the ones that were open. */
    void open(List<Path> paths) {
        int number = ++opening;
        openingComic = false; // whatever was being opened is no longer wanted
        showError(null);
        status.setText("Opening…");
        inBackground(loading, () -> Books.comics(paths), found -> {
            if (number == opening) openComic(found.comics(), 0, null, ignoredNote(found));
        }, error -> {
            status.setText("");
            showError(message(error));
        });
    }

    private static String ignoredNote(Books.Selection found) {
        if (found.ignored().isEmpty()) return null;
        return "Left out, because this app can't open them: " + String.join(", ", found.ignored().stream().map(p -> p.getFileName().toString()).toList()) + ".";
    }

    /** Puts more comics at the end of the list, without disturbing the one being read. */
    void add(List<Path> paths) {
        if (paths.isEmpty()) return;
        inBackground(loading, () -> Books.comics(paths), found -> {
            var all = new java.util.ArrayList<>(comics);
            found.comics().stream().filter(c -> !all.contains(c)).forEach(all::add);
            int added = all.size() - comics.size();
            comics = List.copyOf(all);
            broken.removeAll(found.comics());
            if (!textPanel.busyProperty().get()) status.setText(added == 1 ? "1 comic added" : added + " comics added");
            showError(ignoredNote(found));
            showOffer();
            continueAhead();
        }, error -> showError(message(error)));
    }

    /** The languages chosen for this comic before, or otherwise the ones given. */
    private Languages languagesFor(Path path, Languages otherwise) throws java.sql.SQLException {
        String chosen = store.setting("languages:" + path, "");
        // Comics read before other languages existed were Chinese to English.
        return chosen.isEmpty() && store.setting("position:" + path, "").isEmpty() ? otherwise : Languages.parse(chosen);
    }

    /** previous is null for newly opened comics, and otherwise the languages of the comic just read. */
    private void openComic(List<List<Path>> list, int wanted, Languages previous, String note) {
        int number = ++opening;
        openingComic = true;
        showError(null);
        status.setText("Opening…");
        List<Path> paths = list.get(wanted);
        Path path = paths.getFirst().toAbsolutePath();
        inBackground(loading, () -> {
            var chosen = languagesFor(path, previous != null ? previous : Languages.parse(store.setting("languages", "")));
            Book opened = Books.open(paths);
            String saved = store.setting("position:" + path, "");
            int position = saved.isEmpty() ? 0 : Math.clamp(Integer.parseInt(saved), 0, opened.size() - 1);
            // Going on to a comic that was read to the end before starts it again.
            return new Opened(opened, previous != null && position == opened.size() - 1 ? 0 : position, chosen);
        }, result -> {
            if (number != opening) {
                closeQuietly(result.book);
                return;
            }
            openingComic = false;
            dropLater();
            if (list != comics) {
                finished.clear();
                broken.clear();
            }
            broken.remove(paths);
            comics = list;
            place = wanted;
            if (!result.languages.equals(languages)) finished.clear();
            Book old = book;
            book = result.book;
            bookPath = path;
            if (old != null) loading.execute(() -> closeQuietly(old));
            remember("folder", bookPath.getParent().toString());
            title.set(book.title() + " – Comic Translator");
            smallPages.clear();
            requested.clear();
            translated = new HashMap<>();
            showLanguages(result.languages);
            remember("languages:" + bookPath, languages.code());
            skipped.clear();
            index = -1;
            pageList.getItems().setAll(java.util.stream.IntStream.range(0, book.size()).boxed().toList());
            showControls(true);
            showBookProgress();
            countSaved(book);
            show(result.position);
            if (note != null) showError(note);
        }, error -> {
            if (number != opening) return;
            openingComic = false;
            status.setText("");
            if (list == comics) {
                broken.add(paths);
                showOffer();
                showError(message(error));
            } else if (wanted + 1 < list.size()) openComic(list, wanted + 1, previous, message(error));
            else showError(message(error));
        });
    }

    // ---- The list of comics ----

    private static String name(List<Path> comic) {
        Path first = comic.getFirst().toAbsolutePath();
        String name = (comic.size() > 1 ? first.getParent() : first).getFileName().toString();
        return comic.size() > 1 || Files.isDirectory(first) ? name : name.replaceFirst("\\.[^.]+$", "");
    }

    private void fillComicsMenu() {
        var items = new java.util.ArrayList<javafx.scene.control.MenuItem>();
        for (int i = 0; i < comics.size(); i++) {
            int number = i;
            var comic = comics.get(i);
            var item = new javafx.scene.control.CheckMenuItem(name(comic) + (finished.contains(comic) ? "  ✓" : broken.contains(comic) ? "  (can't be opened)" : ""));
            item.setMnemonicParsing(false);
            item.setSelected(i == place);
            item.setOnAction(e -> {
                if (number != place) openComic(comics, number, languages, null);
            });
            items.add(item);
        }
        var files = new javafx.scene.control.MenuItem("Add files…");
        files.setOnAction(e -> add(askForFiles()));
        var folder = new javafx.scene.control.MenuItem("Add folder…");
        folder.setOnAction(e -> add(askForFolder()));
        items.addAll(List.of(new javafx.scene.control.SeparatorMenuItem(), files, folder));
        comicsMenu.getItems().setAll(items);
    }

    /** The place of the next comic in the list, or -1. */
    private int nextComic() {
        for (int i = place + 1; i < comics.size(); i++) if (!broken.contains(comics.get(i))) return i;
        return -1;
    }

    private void openNext() {
        int following = nextComic();
        if (following >= 0 && !openingComic) openComic(comics, following, languages, null);
    }

    /** The next page, or the next comic after the last page. */
    private void forward() {
        if (book == null) return;
        if (index < book.size() - 1) show(index + 1);
        else if (System.nanoTime() - arrived > 500_000_000L) openNext(); // so holding the key down doesn't run into the next comic
    }

    /** On the last page, offers the next comic. */
    private void showOffer() {
        comicsMenu.setText(comics.size() < 2 ? "Comics" : "Comic " + (place + 1) + " of " + comics.size());
        boolean last = book != null && index == book.size() - 1;
        int following = nextComic();
        boolean shown = last && following >= 0;
        if (shown) offerText.setText("Last page. Next: " + name(comics.get(following)));
        offer.setVisible(shown);
        offer.setManaged(shown);
        next.setDisable(last && following < 0);
    }

    private record Opened(Book book, int position, Languages languages) {}

    /** Finds the pages translated earlier, so the count is right from the start. */
    private void countSaved(Book from) {
        var counts = translated;
        var chosen = languages;
        inBackground(thumbnails, () -> {
            var saved = new java.util.ArrayList<Integer>();
            for (int i = 0; i < from.size() && from == book; i++) {
                try {
                    if (store.hasPage(chosen.saveKey(from.key(i)))) saved.add(i);
                } catch (java.io.IOException e) {
                    // A damaged page. It is explained when the reader opens it.
                }
            }
            return saved;
        }, saved -> saved.forEach(i -> markTranslated(counts, i)), error -> {});
    }

    private void acceptDrops() {
        setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) e.acceptTransferModes(TransferMode.COPY);
            e.consume();
        });
        setOnDragEntered(e -> welcome.getStyleClass().add("drop"));
        setOnDragExited(e -> welcome.getStyleClass().remove("drop"));
        setOnDragDropped((DragEvent e) -> {
            var files = e.getDragboard().getFiles().stream().map(File::toPath).toList();
            e.setDropCompleted(!files.isEmpty());
            e.consume();
            if (!files.isEmpty()) open(files);
        });
    }

    // ---- Showing a page ----

    private void show(int number) {
        if (book == null || number < 0 || number >= book.size() || number == index) return;
        index = number;
        int thisVisit = ++visit;
        Book from = book;
        page = null;
        text = null;
        pageWaiting = true;
        settle.stop();
        setWorking(null);
        showError(null);
        position.setText((number + 1) + " / " + book.size());
        previous.setDisable(number == 0);
        arrived = System.nanoTime();
        showOffer();
        retry.setDisable(true);
        pageList.getSelectionModel().select(Integer.valueOf(number));
        pageList.scrollTo(Math.max(0, number - 1));
        textPanel.setText(null, "Opening the page…");
        remember("position:" + bookPath, number);

        var counts = translated;
        var chosen = languages;
        inBackground(loading, () -> {
            if (thisVisit != visit) return null;
            var loaded = from.load(number);
            return new Loaded(loaded, FxImages.toFx(loaded.image()), store.page(chosen.saveKey(loaded.key())));
        }, loaded -> {
            if (thisVisit != visit || loaded == null) return;
            page = loaded.page;
            pageView.setPage(loaded.image);
            retry.setDisable(false);
            if (loaded.saved.isPresent()) {
                display(loaded.saved.get(), "Translated earlier");
                markTranslated(counts, number);
                pageWaiting = false;
                continueAhead();
            } else {
                textPanel.setText(null, "Getting ready to translate…");
                // Wait a moment, so pages that are only flicked past aren't translated.
                settle.setOnFinished(e -> process(false));
                settle.playFromStart();
            }
        }, error -> {
            if (thisVisit != visit) return;
            pageView.setPage(null);
            textPanel.setText(null, "This page can't be shown.");
            showError(message(error));
            skipped.add(number);
            pageWaiting = false;
            continueAhead();
        });
    }

    private record Loaded(PageImage page, Image image, Optional<PageText> saved) {}

    /** Reads and translates the page on screen. The result is saved even if the reader has moved on. */
    private void process(boolean again) {
        if (page == null) return;
        int thisVisit = visit, number = index;
        var counts = translated;
        var chosen = languages;
        PageImage target = page;
        ReadingOrder wanted = order.getValue();
        retry.setDisable(true);
        pageWaiting = true;
        setWorking(aheadRunning ? "Finishing another page first…" : "Reading the text…");
        textPanel.setText(null, "Reading the text…");
        inBackground(working, () -> {
            if (thisVisit != visit) return null;
            // It may have been translated in the background since it was opened.
            var saved = store.page(chosen.saveKey(target.key()));
            if (!again && saved.isPresent()) return saved.get();
            var result = worker.process(target.image(), wanted, chosen, store.glossary(chosen), chinese -> Platform.runLater(() -> {
                if (thisVisit != visit || chinese.items().isEmpty()) return;
                display(chinese, null);
                setWorking("Translating… The first page takes a little longer.");
            }));
            store.savePage(chosen.saveKey(target.key()), result);
            return result;
        }, result -> {
            if (result == null) return;
            markTranslated(counts, number);
            if (thisVisit != visit) return;
            setWorking(null);
            retry.setDisable(false);
            display(result, "Translated and saved");
            pageWaiting = false;
            continueAhead();
        }, error -> {
            if (thisVisit != visit) return;
            setWorking(null);
            retry.setDisable(false);
            if (text == null) textPanel.setText(null, "This page couldn't be translated.");
            else display(text, "");
            showError("This page couldn't be translated. " + message(error) + " Choose Retry page to try again.");
        });
    }

    private void retry() {
        if (page == null || textPanel.busyProperty().get()) return;
        if (text != null && text.items().stream().anyMatch(PageText.Item::edited)
                && !confirm("Translate this page again?", "Your edits on this page will be replaced.", "Translate again")) return;
        showError(null);
        text = null;
        pageView.setText(new PageText(List.of()), page.image());
        settle.stop();
        process(true);
    }

    // ---- The rest of the comic ----

    /** Translates one more page in the background, then calls itself again. Continues from the page being read. */
    private void continueAhead() {
        if (!ahead.isSelected() || book == null || pageWaiting || aheadRunning || reading.isShutdown() || textPanel.busyProperty().get()) return;
        Book from = book;
        int[] left = java.util.stream.IntStream.range(0, from.size()).map(i -> (index + i) % from.size())
                .filter(i -> !translated.getOrDefault(i, false) && !skipped.contains(i)).limit(2).toArray();
        var counts = translated;
        if (left.length > 0)
            translateAhead(from, languages, left[0], left.length > 1 ? left[1] : -1, number -> markTranslated(counts, number), skipped::add);
        else translateLater();
    }

    /** With this comic finished, goes on with the ones after it in the list. */
    private void translateLater() {
        var current = later;
        if (current != null && current.left.isEmpty()) {
            finished.add(current.comic);
            dropLater();
            current = null;
        }
        if (current != null) {
            int number = current.left.removeFirst();
            translateAhead(current.book, current.languages, number, current.left.isEmpty() ? -1 : current.left.getFirst(), n -> {}, n -> {});
            showBookProgress();
            return;
        }
        var comic = comics.stream().skip(place + 1).filter(c -> !finished.contains(c) && !broken.contains(c)).findFirst().orElse(null);
        showBookProgress();
        if (comic == null) return;
        int search = laterSearch;
        var otherwise = languages;
        aheadRunning = true;
        inBackground(reading, () -> {
            var chosen = languagesFor(comic.getFirst().toAbsolutePath(), otherwise);
            Book opened = Books.open(comic);
            var left = new java.util.ArrayDeque<Integer>();
            for (int i = 0; i < opened.size(); i++) {
                try {
                    if (!store.hasPage(chosen.saveKey(opened.key(i)))) left.add(i);
                } catch (java.io.IOException e) {
                    // A damaged page. It is explained when the reader opens it.
                }
            }
            return new Later(comic, opened, chosen, left);
        }, found -> {
            aheadRunning = false;
            if (search == laterSearch) later = found;
            else closeQuietly(found.book);
            continueAhead();
        }, error -> {
            aheadRunning = false;
            broken.add(comic);
            showOffer();
            continueAhead();
        });
    }

    private record Later(List<Path> comic, Book book, Languages languages, java.util.Deque<Integer> left) {}

    private void dropLater() {
        laterSearch++;
        var old = later;
        later = null;
        if (old != null) reading.execute(() -> closeQuietly(old.book));
    }

    /** Whether a comic is still open, or still being translated ahead. */
    private boolean needed(Book from) {
        var ahead = later;
        return from == book || ahead != null && from == ahead.book;
    }

    private void translateAhead(Book from, Languages chosen, int number, int following, java.util.function.IntConsumer translated, java.util.function.IntConsumer damaged) {
        aheadRunning = true;
        ReadingOrder wanted = order.getValue();
        var now = upcoming != null && upcoming.matches(from, number, chosen, wanted) ? upcoming : readAhead(from, number, chosen, wanted);
        // The text of the page after it is read during the translation, so the translator doesn't have to wait.
        upcoming = following >= 0 ? readAhead(from, following, chosen, wanted) : null;
        inBackground(working, () -> {
            if (!needed(from)) return false;
            ReadPage page;
            try {
                page = now.result().get();
            } catch (java.util.concurrent.ExecutionException e) {
                throw e.getCause() instanceof Exception cause ? cause : e;
            }
            if (page.text() != null && !store.hasPage(page.key())) store.savePage(page.key(), worker.translate(page.text(), chosen, store.glossary(chosen)));
            return true;
        }, done -> {
            aheadRunning = false;
            if (done) translated.accept(number);
            continueAhead();
        }, error -> {
            aheadRunning = false;
            if (needed(from) && error instanceof comictranslator.book.BookException) damaged.accept(number);
            else if (needed(from)) {
                if (from != book) dropLater(); // so that the page that failed is looked for again
                ahead.setSelected(false);
                showError("Translating " + (from == book ? "the whole comic" : "\"" + from.title() + "\"") + " stopped at page " + (number + 1) + ". " + message(error) + " Choose Translate whole comic to continue.");
            }
            showBookProgress();
            continueAhead();
        });
    }

    /** The text is null if the page was already saved. */
    private record ReadPage(String key, PageText text) {}

    private record Upcoming(Book book, int number, Languages languages, ReadingOrder order, java.util.concurrent.Future<ReadPage> result) {
        boolean matches(Book book, int number, Languages languages, ReadingOrder order) {
            return this.book == book && this.number == number && this.languages.equals(languages) && this.order == order;
        }
    }

    private Upcoming readAhead(Book from, int number, Languages chosen, ReadingOrder wanted) {
        return new Upcoming(from, number, chosen, wanted, reading.submit(() -> {
            if (!needed(from)) return new ReadPage("", null);
            var target = from.load(number);
            String key = chosen.saveKey(target.key());
            return new ReadPage(key, store.hasPage(key) ? null : worker.read(target.image(), wanted, chosen));
        }));
    }

    private void showBookProgress() {
        long done = translated.values().stream().filter(t -> t).count();
        boolean shown = book != null && (book.size() > 1 || comics.size() > 1);
        var next = later;
        bookStatus.setVisible(shown);
        bookProgress.setVisible(shown && ahead.isSelected() && done < book.size());
        if (!shown) return;
        if (done == book.size() && next != null) {
            int total = next.book.size(), ready = total - next.left.size() - (aheadRunning ? 1 : 0);
            bookProgress.setVisible(ahead.isSelected());
            bookProgress.setProgress((double) ready / total);
            bookStatus.setText("Next comic: " + ready + " of " + total + " pages translated");
            return;
        }
        bookProgress.setProgress((double) done / book.size());
        boolean all = place + 1 < comics.size() && finished.containsAll(comics.subList(place + 1, comics.size()));
        bookStatus.setText(done < book.size() ? done + " of " + book.size() + " pages translated" : all ? "All comics translated" : "Whole comic translated");
    }

    private void display(PageText newText, String message) {
        text = newText.sorted(order.getValue(), page.image().getWidth(), page.image().getHeight());
        pageView.setText(text, page.image());
        textPanel.setText(text, "No " + languages.from() + " text was found on this page. If some was missed, choose Add missed text and draw a box around it.");
        if (message != null) status.setText(message);
    }

    private void markTranslated(Map<Integer, Boolean> counts, int number) {
        if (counts != translated) return;
        translated.put(number, true);
        pageList.refresh();
        showBookProgress();
    }

    /** Null means nothing is going on. */
    private void setWorking(String message) {
        textPanel.busyProperty().set(message != null);
        progress.setVisible(message != null);
        status.setText(message == null ? "" : message);
    }

    // ---- Editing ----

    private final class EditActions implements TextPanel.Actions {
        @Override
        public void save(int i, String chinese, String english) {
            change(text.with(i, text.items().get(i).withChinese(chinese).withEnglish(english, true)), i, "Saved");
        }

        @Override
        public void remove(int i) {
            change(text.with(i, null), -1, "Deleted");
        }

        @Override
        public void translateAgain(int i, String chinese) {
            if (chinese.isEmpty()) return;
            var item = text.items().get(i).withChinese(chinese);
            var chosen = languages;
            editInBackground(i, "Translating…", glossary -> item.withEnglish(worker.translate(chinese, chosen, glossary), false));
        }

        @Override
        public void redrawBox(int i) {
            draw(i);
        }

        @Override
        public void addBox() {
            draw(-1);
        }

        private void draw(int i) {
            status.setText("Drag a box around the text. Press Esc to cancel.");
            var image = page.image();
            var chosen = languages;
            pageView.startDrawing(area -> editInBackground(i, "Reading the box…", glossary -> worker.processArea(image, area, chosen, glossary)));
        }
    }

    private interface Edit {
        PageText.Item run(Map<String, String> glossary) throws Exception;
    }

    private void editInBackground(int i, String message, Edit edit) {
        int thisVisit = visit;
        PageText before = text;
        String key = languages.saveKey(page.key());
        showError(null);
        setWorking(message);
        display(before, null);
        var chosen = languages;
        inBackground(working, () -> {
            var item = edit.run(store.glossary(chosen));
            store.savePage(key, before.with(i, item));
            return item;
        }, item -> {
            if (thisVisit != visit) return;
            setWorking(null);
            PageText after = before.with(i, item);
            display(after, "Saved");
            pageView.selectedProperty().set(text.items().indexOf(item));
            continueAhead();
            if (item.chinese().isBlank()) showError("No text could be read in that box. Try drawing it closer to the text, or choose Edit and type the translation yourself.");
        }, error -> {
            if (thisVisit != visit) return;
            setWorking(null);
            display(before, "");
            showError(message(error));
            continueAhead();
        });
    }

    private void change(PageText newText, int select, String message) {
        String key = languages.saveKey(page.key());
        PageText.Item item = select < 0 ? null : newText.items().get(select);
        display(newText, message);
        if (item != null) pageView.selectedProperty().set(text.items().indexOf(item));
        PageText toSave = text;
        requestFocus();
        inBackground(loading, () -> {
            store.savePage(key, toSave);
            return true;
        }, ok -> {}, error -> showError("Your change couldn't be saved. " + message(error)));
    }

    private void editGlossary() {
        try {
            var dialog = new GlossaryDialog(store.glossary(languages), languages);
            dialog.initOwner(getScene().getWindow());
            dialog.getDialogPane().getStylesheets().setAll(getStylesheets());
            dialog.getDialogPane().getStyleClass().setAll(getStyleClass());
            var result = dialog.showAndWait();
            if (result.isPresent()) store.saveGlossary(languages, result.get());
        } catch (Exception e) {
            showError("The glossary couldn't be saved. " + message(e));
        }
    }

    // ---- Keyboard ----

    void installKeys(Scene scene) {
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (key(e, scene.getFocusOwner() instanceof TextInputControl)) e.consume();
        });
    }

    private boolean key(KeyEvent e, boolean typing) {
        if (e.isShortcutDown()) {
            switch (e.getCode()) {
                case O -> chooseFile();
                case EQUALS, PLUS, ADD -> pageView.zoomBy(1.2);
                case MINUS, SUBTRACT -> pageView.zoomBy(1 / 1.2);
                case DIGIT0 -> pageView.setFit(PageView.Fit.WIDTH);
                default -> {
                    return false;
                }
            }
            return true;
        }
        if (typing || book == null || e.isAltDown() || e.isControlDown()) return false;
        switch (e.getCode()) {
            case RIGHT -> forward();
            case LEFT -> show(index - 1);
            case DOWN -> pageView.scrollBy(0.15);
            case UP -> pageView.scrollBy(-0.15);
            case PAGE_UP -> pageView.scrollBy(-0.9);
            case PAGE_DOWN, SPACE -> {
                if (!pageView.scrollBy(e.isShiftDown() ? -0.9 : 0.9) && !e.isShiftDown()) forward();
            }
            case HOME -> show(0);
            case END -> show(book.size() - 1);
            case E -> overlay.fire();
            case W -> pageView.setFit(PageView.Fit.WIDTH);
            case P -> pageView.setFit(PageView.Fit.PAGE);
            case ESCAPE -> {
                if (pageView.isDrawing()) {
                    pageView.stopDrawing();
                    status.setText("");
                } else pageView.selectedProperty().set(-1);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    // ---- Small helpers ----

    private void showControls(boolean open) {
        welcome.setVisible(!open);
        split.setVisible(open);
        for (var c : List.of(previous, next, retry)) c.setDisable(!open);
    }

    private void showError(String message) {
        errorBar.setVisible(message != null);
        errorBar.setManaged(message != null);
        errorText.setText(message == null ? "" : message);
    }

    private static String message(Throwable error) {
        if (error instanceof OutOfMemoryError) return "The computer ran out of memory for this page.";
        if (error instanceof java.net.http.HttpTimeoutException) return "The translation took too long.";
        if (error instanceof java.net.ConnectException) return "Ollama isn't answering.";
        String text = error.getMessage();
        if (error instanceof java.io.IOException && text != null) return text;
        return "Something unexpected went wrong (" + error.getClass().getSimpleName() + (text == null ? "" : ": " + text) + ").";
    }

    private boolean confirm(String heading, String details, String action) {
        var yes = new ButtonType(action, javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        var alert = new Alert(Alert.AlertType.CONFIRMATION, details, yes, ButtonType.CANCEL);
        alert.setTitle("Comic Translator");
        alert.setHeaderText(heading);
        alert.initOwner(getScene().getWindow());
        return alert.showAndWait().filter(b -> b == yes).isPresent();
    }

    private void loadSettings() {
        order.setValue(ReadingOrder.valueOf(setting("order", ReadingOrder.AUTOMATIC.name())));
        overlay.setSelected(Boolean.parseBoolean(setting("overlay", "false")));
        ahead.setSelected(Boolean.parseBoolean(setting("ahead", "true")));
        dark.setSelected(Boolean.parseBoolean(setting("dark", "false")));
        setDark(dark.isSelected());
    }

    private void setDark(boolean on) {
        getStyleClass().removeAll("dark");
        if (on) getStyleClass().add("dark");
    }

    private String setting(String name, String fallback) {
        try {
            return store.setting(name, fallback);
        } catch (java.sql.SQLException e) {
            return fallback;
        }
    }

    private void remember(String name, Object value) {
        inBackground(loading, () -> {
            store.saveSetting(name, value.toString());
            return true;
        }, ok -> {}, error -> {});
    }

    private static <T> void inBackground(ExecutorService where, Callable<T> work, Consumer<T> done, Consumer<Throwable> failed) {
        if (where.isShutdown()) return;
        where.execute(() -> {
            try {
                T result = work.call();
                Platform.runLater(() -> done.accept(result));
            } catch (Throwable error) {
                Platform.runLater(() -> failed.accept(error));
            }
        });
    }

    private static ExecutorService thread(String name) {
        return Executors.newSingleThreadExecutor(work -> {
            var thread = new Thread(work, name);
            thread.setDaemon(true);
            return thread;
        });
    }

    private static Button button(String text, String help, Runnable action) {
        var button = new Button(text);
        button.setTooltip(new Tooltip(help));
        button.setFocusTraversable(false);
        button.setOnAction(e -> action.run());
        return button;
    }

    private static Separator line() {
        return new Separator(Orientation.VERTICAL);
    }

    private static void closeQuietly(Book old) {
        try {
            old.close();
        } catch (java.io.IOException e) {
            // Nothing useful to tell the reader: the book is no longer on screen.
        }
    }

    @Override
    public void close() {
        visit++;
        thumbnails.shutdownNow();
        working.shutdownNow();
        reading.shutdownNow();
        loading.shutdown();
        try { // let the last edit and page position reach the disk
            loading.awaitTermination(3, java.util.concurrent.TimeUnit.SECONDS);
            store.close();
        } catch (InterruptedException | java.sql.SQLException e) {
            Thread.currentThread().interrupt();
        }
        worker.close();
    }
}
