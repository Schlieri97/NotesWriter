package com.code.noteswriter;

import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

final class ScanImportDialog {
    private ScanImportDialog() { }

    static Optional<List<ScanImport.Page>> review(Window owner, ScanImport.Result result) {
        Dialog<List<ScanImport.Page>> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Scan-Import");
        dialog.setHeaderText("Erkannte Seiten prüfen");
        dialog.setResizable(true);
        ButtonType accept = new ButtonType("In den Editor übernehmen", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(accept, ButtonType.CANCEL);
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        List<List<TextField>> edits = new ArrayList<>();
        for (int index = 0; index < result.pages().size(); index++) {
            ScanImport.Page page = result.pages().get(index);
            List<TextField> fields = new ArrayList<>();
            VBox textEditor = new VBox(7);
            textEditor.setFillWidth(true);
            textEditor.setPadding(new Insets(4, 10, 4, 4));
            if (page.texts().isEmpty()) textEditor.getChildren().add(new Label("Kein Text erkannt."));
            for (ScanImport.TextLine text : page.texts()) {
                TextField field = new TextField(text.text());
                field.setAccessibleText("Erkannter Text " + (fields.size() + 1));
                fields.add(field);
                textEditor.getChildren().add(field);
            }
            edits.add(fields);
            ScrollPane scroll = new ScrollPane(textEditor);
            scroll.setFitToWidth(true);
            scroll.setPrefViewportWidth(285);
            scroll.setPrefViewportHeight(390);
            ImageView source = new ImageView(toFxImage(page.grips().source()));
            source.setPreserveRatio(true);
            source.setFitWidth(310);
            source.setFitHeight(435);
            long repeats = page.grips().cells().stream().filter(c -> c.token().startsWith("WIEDERHOLUNG|")
                    || c.token().split("\\|").length == 3).count();
            long notes = page.grips().cells().stream().filter(c -> !c.token().startsWith("WIEDERHOLUNG|")).count();
            Label counts = new Label(notes + " Griffe · " + (repeats + page.grips().pauses().size()) + " Striche und Wiederholungszeichen");
            Label instructions = new Label("Texte bei Bedarf korrigieren. Leere Felder werden ausgelassen.");
            instructions.setWrapText(true);
            VBox right = new VBox(8, counts, instructions, scroll);
            if (page.grips().customGrips() > 0) {
                Label custom = new Label(page.grips().customGrips() + " Griffe werden mit ihrem Lochmuster übernommen. "
                        + "Der Ton ließ sich nicht eindeutig zuordnen.");
                custom.setWrapText(true);
                right.getChildren().add(1, custom);
            }
            VBox.setVgrow(scroll, Priority.ALWAYS);
            HBox.setHgrow(right, Priority.ALWAYS);
            HBox content = new HBox(14, source, right);
            content.setPadding(new Insets(8));
            tabs.getTabs().add(new Tab("Seite " + (index + 1), content));
        }
        Label replace = new Label("Die Übernahme ersetzt die beiden Editorseiten. Sie lässt sich rückgängig machen.");
        replace.setWrapText(true);
        VBox content = new VBox(10, tabs, replace);
        if (!result.textWarning().isBlank()) {
            Label warning = new Label(result.textWarning());
            warning.setWrapText(true);
            content.getChildren().add(0, warning);
        }
        dialog.getDialogPane().setContent(content);
        dialog.setResultConverter(button -> {
            if (button != accept) return null;
            List<ScanImport.Page> pages = new ArrayList<>();
            for (int i = 0; i < result.pages().size(); i++) {
                ScanImport.Page page = result.pages().get(i);
                List<ScanImport.TextLine> texts = new ArrayList<>();
                for (int j = 0; j < page.texts().size(); j++) {
                    ScanImport.TextLine source = page.texts().get(j);
                    String text = edits.get(i).get(j).getText().strip();
                    if (!text.isEmpty()) texts.add(new ScanImport.TextLine(text, source.x(), source.baseline(), source.size()));
                }
                pages.add(new ScanImport.Page(page.grips(), texts));
            }
            return pages;
        });
        return dialog.showAndWait();
    }

    private static WritableImage toFxImage(BufferedImage source) {
        int width = source.getWidth();
        int height = source.getHeight();
        WritableImage image = new WritableImage(width, height);
        image.getPixelWriter().setPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(),
                source.getRGB(0, 0, width, height, null, 0, width), 0, width);
        return image;
    }
}
