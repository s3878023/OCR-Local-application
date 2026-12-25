package comictranslator.app;

import comictranslator.page.Languages;
import java.util.LinkedHashMap;
import java.util.Map;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Names and their fixed translations, for one pair of languages. */
final class GlossaryDialog extends Dialog<Map<String, String>> {
    private final VBox rows = new VBox(8);

    private final Languages languages;

    GlossaryDialog(Map<String, String> entries, Languages languages) {
        this.languages = languages;
        setTitle("Glossary: " + languages.from() + " to " + languages.to());
        var intro = new Label("Names here are always translated the same way. Changes apply to pages translated from now on. To update a page you have already read, choose Retry page.");
        intro.setWrapText(true);
        entries.forEach(this::addRow);
        addRow("", "");
        var add = new Button("Add a name");
        add.setOnAction(e -> addRow("", ""));
        var scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        scroll.setPrefHeight(300);
        var content = new VBox(12, intro, scroll, add);
        content.setPrefWidth(520);
        getDialogPane().setContent(content);
        var save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().setAll(save, ButtonType.CANCEL);
        setResultConverter(b -> b == save ? result() : null);
        setResizable(true);
    }

    private void addRow(String chinese, String english) {
        var from = new TextField(chinese);
        from.setPromptText(languages.from() + " name");
        var to = new TextField(english);
        to.setPromptText(languages.to() + " name");
        var remove = new Button("Remove");
        var row = new HBox(8, from, to, remove);
        remove.setOnAction(e -> rows.getChildren().remove(row));
        HBox.setHgrow(from, Priority.ALWAYS);
        HBox.setHgrow(to, Priority.ALWAYS);
        rows.getChildren().add(row);
    }

    Map<String, String> result() {
        var result = new LinkedHashMap<String, String>();
        for (var node : rows.getChildren()) {
            var fields = ((HBox) node).getChildren();
            String from = ((TextField) fields.get(0)).getText().strip(), to = ((TextField) fields.get(1)).getText().strip();
            if (!from.isEmpty() && !to.isEmpty()) result.put(from, to);
        }
        return result;
    }
}
