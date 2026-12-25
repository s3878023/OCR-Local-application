package comictranslator.app;

import comictranslator.page.Languages;
import comictranslator.page.PageText;
import java.util.ArrayList;
import java.util.List;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** The translations beside the page: one card per bubble. The selected card can be edited. */
final class TextPanel extends BorderPane {
    interface Actions {
        void save(int index, String chinese, String english);

        void translateAgain(int index, String chinese);

        void redrawBox(int index);

        void remove(int index);

        void addBox();
    }

    private final Actions actions;
    private final VBox cards = new VBox(8);
    private final ScrollPane scroll = new ScrollPane(cards);
    private final Label title = new Label();
    private Languages languages = Languages.DEFAULT;
    private final Button add = new Button("Add missed text");
    private final IntegerProperty selected = new SimpleIntegerProperty(-1), hovered = new SimpleIntegerProperty(-1);
    /** While the page is being worked on, editing is off so nothing can be overwritten. */
    private final BooleanProperty busy = new SimpleBooleanProperty(false);
    private List<VBox> shown = List.of();
    private PageText text;

    /** languageBar holds the language menus shown above the translations. */
    TextPanel(Actions actions, Node languageBar) {
        this.actions = actions;
        getStyleClass().add("text-panel");
        title.getStyleClass().add("panel-title");
        var space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        add.setOnAction(e -> actions.addBox());
        add.disableProperty().bind(busy);
        add.setVisible(false);
        add.setFocusTraversable(false);
        var header = new HBox(8, title, space, add);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("panel-header");
        languageBar.getStyleClass().add("language-bar");
        setTop(new VBox(languageBar, header));
        setLanguages(languages);
        cards.getStyleClass().add("cards");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setFocusTraversable(false);
        setCenter(scroll);
        selected.addListener((o, a, b) -> select(a.intValue(), b.intValue()));
        hovered.addListener((o, a, b) -> style());
        setMinWidth(280);
    }

    IntegerProperty selectedProperty() {
        return selected;
    }

    IntegerProperty hoveredProperty() {
        return hovered;
    }

    BooleanProperty busyProperty() {
        return busy;
    }

    void setLanguages(Languages chosen) {
        languages = chosen;
        title.setText(chosen.to().toString());
    }

    /** Null means the page's text isn't known yet, and the message says why. */
    void setText(PageText newText, String message) {
        shown = List.of(); // the old cards are gone before anything reacts to the selection changing
        selected.set(-1);
        text = newText;
        add.setVisible(newText != null);
        var list = new ArrayList<VBox>();
        if (newText != null) for (int i = 0; i < newText.items().size(); i++) list.add(card(i));
        shown = list;
        if (list.isEmpty()) {
            var note = new Label(message);
            note.setWrapText(true);
            note.getStyleClass().add("empty-note");
            cards.getChildren().setAll(note);
        } else cards.getChildren().setAll(list);
        scroll.setVvalue(0);
    }

    private VBox card(int index) {
        var card = new VBox(6);
        card.getStyleClass().add("card");
        card.setOnMouseClicked(e -> selected.set(index));
        card.setOnMouseEntered(e -> hovered.set(index));
        card.setOnMouseExited(e -> hovered.set(-1));
        fill(card, index, false);
        return card;
    }

    private void fill(VBox card, int index, boolean open) {
        var item = text.items().get(index);
        var number = new Label(String.valueOf(index + 1));
        number.getStyleClass().add("marker");
        number.setMinSize(22, 22);
        boolean waiting = item.english().isBlank();
        var english = new Label(waiting ? (busy.get() ? "Translating…" : "Not translated") : item.english());
        english.setWrapText(true);
        english.getStyleClass().add(waiting ? "waiting" : "english");
        english.setMinHeight(Region.USE_PREF_SIZE);
        var row = new HBox(10, number, english);
        var chinese = new Label(item.chinese().isBlank() ? "(no text could be read here)" : item.chinese() + (item.edited() ? "   · edited" : ""));
        chinese.setWrapText(true);
        chinese.getStyleClass().add("chinese");
        chinese.setMinHeight(Region.USE_PREF_SIZE);
        card.getChildren().setAll(row, chinese);
        if (open && !busy.get()) card.getChildren().add(new HBox(8,
                button("Edit", () -> edit(card, index)),
                button("Redraw box", () -> actions.redrawBox(index)),
                button("Delete", () -> actions.remove(index))));
    }

    private void edit(VBox card, int index) {
        var item = text.items().get(index);
        var english = area(item.english(), 3);
        var chinese = area(item.chinese(), 2);
        Runnable save = () -> actions.save(index, chinese.getText().strip(), english.getText().strip());
        card.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) fill(card, index, true);
            else if (e.getCode() == KeyCode.ENTER && e.isShortcutDown()) save.run();
            else return;
            e.consume();
        });
        var main = button("Save", save);
        main.getStyleClass().add("primary");
        card.getChildren().setAll(note(languages.to().toString()), english, note(languages.from() + " (fix it if it was misread, then translate again)"), chinese,
                new HBox(8, main, button("Translate again", () -> actions.translateAgain(index, chinese.getText().strip())),
                        button("Cancel", () -> fill(card, index, true))));
        english.requestFocus();
        english.end();
    }

    private static TextArea area(String text, int rows) {
        var area = new TextArea(text);
        area.setWrapText(true);
        area.setPrefRowCount(rows);
        area.setMinHeight(Region.USE_PREF_SIZE);
        return area;
    }

    private static Label note(String text) {
        var label = new Label(text);
        label.getStyleClass().add("chinese");
        label.setWrapText(true);
        return label;
    }

    private static Button button(String text, Runnable action) {
        var button = new Button(text);
        button.setMinWidth(Region.USE_PREF_SIZE);
        button.setOnAction(e -> action.run());
        return button;
    }

    private void select(int before, int now) {
        if (before >= 0 && before < shown.size()) fill(shown.get(before), before, false);
        if (now >= 0 && now < shown.size()) {
            fill(shown.get(now), now, true);
            Platform.runLater(() -> reveal(shown.size() > now ? shown.get(now) : null));
        }
        style();
    }

    private void reveal(Node card) {
        if (card == null) return;
        double view = scroll.getViewportBounds().getHeight(), hidden = cards.getHeight() - view;
        if (hidden <= 0) return;
        double top = scroll.getVvalue() * hidden, y = card.getBoundsInParent().getMinY(), end = card.getBoundsInParent().getMaxY();
        if (y < top) scroll.setVvalue(Math.max(0, (y - 8) / hidden));
        else if (end > top + view) scroll.setVvalue(Math.min(1, (end + 8 - view) / hidden));
    }

    private void style() {
        for (int i = 0; i < shown.size(); i++) {
            var style = shown.get(i).getStyleClass();
            style.setAll("card");
            if (i == selected.get()) style.add("selected");
            else if (i == hovered.get()) style.add("hovered");
        }
    }
}
