package com.code.noteswriter;

import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.stage.Screen;
import javafx.stage.Window;

import java.util.Locale;
import java.util.Optional;

import com.code.noteswriter.FlutePitchMapping.Register;

final class FingeringTableDialog {
    private record Choice(Register register, FlutePitchMapping.Note note) {
        String label() {
            return note.pitchLabel();
        }

        String variant() {
            if (register == Register.NORMAL && note.base().equals("F")) return "einfach";
            if (note.base().equals("F_1")) return "Tabelle";
            return "";
        }

        String description() {
            return variant().isEmpty() ? label() : label() + " (" + variant() + ")";
        }
    }

    private FingeringTableDialog() { }

    static Optional<FlutePitchMapping.Note> choose(Window owner, Model model) {
        Dialog<FlutePitchMapping.Note> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Grifftabelle");
        dialog.setHeaderText("Grifftabelle für die Ces-Flöte");
        dialog.setResizable(true);
        var pane = dialog.getDialogPane();
        pane.getStyleClass().add("fingering-dialog");
        var stylesheet = AppResources.find("EditorControls.css");
        if (stylesheet != null) pane.getStylesheets().add(stylesheet.toExternalForm());

        ToggleGroup choices = new ToggleGroup();
        VBox registers = new VBox(8);
        for (Register register : Register.values()) {
            FlowPane tones = new FlowPane(5, 6);
            Label heading = new Label(register.label());
            heading.getStyleClass().add("section-title");
            VBox band = new VBox(6, heading, tones);
            band.getStyleClass().add("fingering-register");
            if (register == Register.OCTAVE) band.getStyleClass().add("octave-register");
            for (var note : register.notes()) {
                Choice choice = new Choice(register, note);
                ToggleButton tile = tile(model, choice);
                tile.setToggleGroup(choices);
                tones.getChildren().add(tile);
                if (register == Register.NORMAL && note.base().equals("F")) choices.selectToggle(tile);
            }
            registers.getChildren().add(band);
        }

        Label legend = new Label("●  geschlossen     ○  offen     ×  Oktavton");
        legend.getStyleClass().add("editor-hint");
        legend.setWrapText(true);
        ScrollPane scroll = new ScrollPane(registers);
        scroll.getStyleClass().add("fingering-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        Rectangle2D screen = Screen.getScreensForRectangle(owner.getX(), owner.getY(), owner.getWidth(), owner.getHeight())
                .stream().findFirst().orElse(Screen.getPrimary()).getVisualBounds();
        scroll.setPrefViewportWidth(Math.min(890, screen.getWidth() - 70));
        scroll.setPrefViewportHeight(Math.min(528, screen.getHeight() - 250));
        VBox.setVgrow(scroll, Priority.ALWAYS);

        HBox preview = new HBox(12);
        preview.setAlignment(Pos.CENTER_LEFT);
        preview.getStyleClass().add("fingering-preview");
        Label selected = new Label();
        selected.getStyleClass().add("section-title");
        Label previewLabel = new Label("Ausgewählter Griff");
        previewLabel.getStyleClass().add("editor-hint");
        VBox summary = new VBox(2, previewLabel, selected);

        ButtonType insert = new ButtonType("Einfügen", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Abbrechen", ButtonBar.ButtonData.CANCEL_CLOSE);
        pane.getButtonTypes().addAll(cancel, insert);
        pane.lookupButton(insert).getStyleClass().addAll("editor-button", "action-primary");
        pane.lookupButton(cancel).getStyleClass().add("editor-button");

        choices.selectedToggleProperty().addListener((observable, before, current) -> {
            if (current == null) {
                choices.selectToggle(before);
            } else {
                showPreview(model, (Choice) current.getUserData(), preview, selected, summary);
            }
        });
        showPreview(model, (Choice) choices.getSelectedToggle().getUserData(), preview, selected, summary);

        VBox content = new VBox(8, legend, scroll, preview);
        pane.setContent(content);
        dialog.setResultConverter(button -> button == insert
                ? ((Choice) choices.getSelectedToggle().getUserData()).note() : null);
        return dialog.showAndWait();
    }

    private static ToggleButton tile(Model model, Choice choice) {
        Label pitch = new Label(choice.label());
        pitch.getStyleClass().add("fingering-pitch");
        Label detail = new Label(choice.variant());
        detail.getStyleClass().add("fingering-variant");
        detail.setMinHeight(14);
        VBox face = new VBox(pitch, diagram(model, choice.note()), detail);
        face.setAlignment(Pos.CENTER);
        ToggleButton tile = new ToggleButton();
        tile.getStyleClass().addAll("editor-button", "fingering-tile");
        tile.setGraphic(face);
        tile.setAccessibleText(choice.description() + ", " + choice.register().label()
                + (choice.note().base().equals(Model.HIGH_F) ? ", mit f" : ""));
        tile.setId("grip-" + choice.register().name().toLowerCase(Locale.ROOT) + "-" + choice.note().base());
        tile.setUserData(choice);
        return tile;
    }

    private static void showPreview(Model model, Choice choice, HBox preview, Label title, VBox summary) {
        Pane drawing = diagram(model, choice.note());
        drawing.setScaleX(.63);
        drawing.setScaleY(.63);
        title.setText(choice.description() + " · " + choice.register().label());
        preview.getChildren().setAll(new Group(drawing), summary);
    }

    static Pane diagram(Model model, FlutePitchMapping.Note note) {
        Pane drawing = new Pane();
        drawing.setPrefSize(23, 86);
        drawing.setMinSize(23, 86);
        drawing.setMaxSize(23, 86);
        drawing.resize(23, 86);
        boolean octave = note.modifier().isOctave();
        boolean[] holes = model.getGriff(note.base() + (octave ? "_Oktav" : ""));
        Color ink = Color.web("#192A3D");
        double[] y = {16, 26, 36, 51, 61, 71, 81};
        for (int i = 0; i < holes.length; i++) {
            Circle hole = new Circle(11.5, y[i], 3.65, holes[i] ? ink : Color.WHITE);
            hole.setStroke(ink);
            hole.setStrokeWidth(1.35);
            drawing.getChildren().add(hole);
        }
        if (octave || note.base().equals(Model.HIGH_F)) {
            Text marker = new Text(octave ? "×" : "f");
            marker.setFont(Font.font("System", FontWeight.BOLD, 12));
            marker.setFill(octave ? Color.web("#185AA6") : ink);
            marker.setX((23 - marker.getLayoutBounds().getWidth()) / 2);
            marker.setY(octave ? 47 : 10);
            drawing.getChildren().add(marker);
        }
        return drawing;
    }
}
