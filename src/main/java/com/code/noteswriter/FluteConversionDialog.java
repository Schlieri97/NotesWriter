package com.code.noteswriter;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

final class FluteConversionDialog {
    record InsertionPoint(int index, int start, String label, Point2D pagePosition) { }
    record Result(List<String> tokens, InsertionPoint insertionPoint) { }

    private FluteConversionDialog() { }

    static Optional<Result> review(Window owner, List<String> converted, List<String> pitches,
                                   Predicate<String> hasOctave, Function<String, Node> fingering,
                                   Image score, Rectangle2D page, List<InsertionPoint> positions,
                                   Predicate<InsertionPoint> fits) {
        Dialog<Result> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Vorschau für die 3. Flöte");
        dialog.setHeaderText("Noten prüfen und Einfügestelle wählen");
        dialog.setResizable(true);
        ButtonType insert = new ButtonType("Noten einfügen", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Abbrechen", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().setAll(insert, cancel);

        List<String> edited = new ArrayList<>(converted);
        VBox notes = new VBox(8);
        notes.setPadding(new Insets(4));
        for (int i = 0; i < converted.size(); i++) {
            String[] parts = converted.get(i).split("\\|", 3);
            if (pitches.contains(parts[0]) || Model.isCustomGrip(parts[0])) {
                notes.getChildren().add(noteEditor(i, edited, parts, pitches, hasOctave, fingering));
            } else {
                notes.getChildren().add(new Label(elementName(parts[0])));
            }
        }
        ScrollPane noteScroll = new ScrollPane(notes);
        noteScroll.setFitToWidth(true);
        noteScroll.setPrefViewportWidth(330);
        noteScroll.setPrefViewportHeight(440);
        VBox.setVgrow(noteScroll, Priority.ALWAYS);
        VBox left = new VBox(8, new Label("Umgewandelte Noten"), noteScroll);

        ComboBox<InsertionPoint> position = new ComboBox<>();
        position.setId("fluteInsertionPoint");
        position.setAccessibleText("Einfügestelle auf der rechten Notenseite");
        position.setConverter(labels(InsertionPoint::label));
        position.getItems().setAll(positions);
        position.getSelectionModel().selectLast();
        position.setMaxWidth(Double.MAX_VALUE);
        Label capacity = new Label();
        capacity.setWrapText(true);
        Runnable updateCapacity = () -> {
            boolean available = fits.test(position.getValue());
            dialog.getDialogPane().lookupButton(insert).setDisable(!available);
            capacity.setText(available ? "" : "An dieser Stelle passt der Block nicht mehr auf die Seite.");
            capacity.setVisible(!available);
            capacity.setManaged(!available);
        };
        position.valueProperty().addListener((observable, oldValue, newValue) -> updateCapacity.run());
        updateCapacity.run();

        Pane targetPage = scorePicker(score, page, position);
        ScrollPane targetScroll = new ScrollPane(targetPage);
        targetScroll.setPrefViewportWidth(targetPage.getPrefWidth() + 16);
        targetScroll.setPrefViewportHeight(410);
        Runnable revealPosition = () -> {
            double height = targetPage.getPrefHeight();
            double viewport = targetScroll.getViewportBounds().getHeight();
            if (viewport <= 0 || viewport >= height) return;
            double markerY = (position.getValue().pagePosition().getY() - page.getMinY()) * height / page.getHeight();
            double offset = targetScroll.getVvalue() * (height - viewport);
            if (markerY < offset + 28 || markerY > offset + viewport - 28) {
                targetScroll.setVvalue(Math.clamp((markerY - viewport / 2) / (height - viewport), 0, 1));
            }
        };
        position.valueProperty().addListener((observable, oldValue, newValue) -> revealPosition.run());
        dialog.setOnShown(event -> Platform.runLater(revealPosition));
        VBox.setVgrow(targetScroll, Priority.ALWAYS);
        VBox right = new VBox(8, new Label("Vorhandene Noten auf der rechten Seite"),
                new Label("Klicke ins Notenbild oder wähle die Einfügestelle."), position, targetScroll, capacity);
        HBox.setHgrow(right, Priority.ALWAYS);
        HBox content = new HBox(16, left, right);
        content.setPadding(new Insets(8));
        dialog.getDialogPane().setContent(content);
        dialog.setResultConverter(button -> button == insert
                ? new Result(List.copyOf(edited), position.getValue()) : null);
        return dialog.showAndWait();
    }

    private static HBox noteEditor(int index, List<String> edited, String[] parts, List<String> pitches,
                                  Predicate<String> hasOctave, Function<String, Node> fingering) {
        ComboBox<String> pitch = new ComboBox<>();
        pitch.setId("flutePreviewPitch" + index);
        pitch.setAccessibleText("Ton");
        pitch.setConverter(labels(base -> Model.isCustomGrip(base) ? "Eigener Griff" : FlutePitchMapping.fingeringName(base)));
        pitch.getItems().setAll(pitches);
        if (Model.isCustomGrip(parts[0])) pitch.getItems().addFirst(parts[0]);
        pitch.setValue(parts[0]);
        pitch.setPrefWidth(113);

        ComboBox<NoteModifier> modifier = new ComboBox<>();
        modifier.setId("flutePreviewVariant" + index);
        modifier.setAccessibleText("Tonvariante");
        modifier.setConverter(labels(FluteConversionDialog::modifierName));
        NoteModifier original = NoteModifier.valueOf(parts[1]);
        modifier.getItems().setAll(variants(parts[0], hasOctave));
        if (!modifier.getItems().contains(original)) modifier.getItems().add(original);
        modifier.setValue(original);
        modifier.setPrefWidth(130);
        StackPane graphic = new StackPane(fingering.apply(edited.get(index)));
        graphic.setMinWidth(28);
        Runnable update = () -> {
            if (modifier.getValue() == null) return;
            String token = pitch.getValue() + "|" + modifier.getValue().name()
                    + (parts.length == 3 ? "|" + parts[2] : "");
            edited.set(index, token);
            graphic.getChildren().setAll(fingering.apply(token));
        };
        pitch.valueProperty().addListener((observable, oldValue, newValue) -> {
            NoteModifier previous = modifier.getValue();
            modifier.getItems().setAll(variants(newValue, hasOctave));
            modifier.setValue(hasOctave.test(newValue) ? previous : previous.withoutOctave());
            update.run();
        });
        modifier.valueProperty().addListener((observable, oldValue, newValue) -> update.run());
        HBox row = new HBox(8, graphic, pitch, modifier);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static List<NoteModifier> variants(String base, Predicate<String> hasOctave) {
        return Arrays.stream(NoteModifier.values())
                .filter(variant -> !variant.isOctave() || hasOctave.test(base)).toList();
    }

    private static Pane scorePicker(Image score, Rectangle2D page, ComboBox<InsertionPoint> position) {
        double width = 450;
        double scale = width / page.getWidth();
        double height = page.getHeight() * scale;
        ImageView image = new ImageView(score);
        image.setViewport(page);
        image.setFitWidth(width);
        image.setPreserveRatio(true);
        Line marker = new Line();
        marker.setStroke(Color.web("#1976D2"));
        marker.setStrokeWidth(3);
        marker.setMouseTransparent(true);
        Pane picker = new Pane(image, marker);
        picker.setId("fluteTargetPage");
        picker.setCursor(Cursor.CROSSHAIR);
        picker.setMinSize(width, height);
        picker.setPrefSize(width, height);
        picker.setMaxSize(width, height);
        Runnable paint = () -> {
            Point2D point = position.getValue().pagePosition();
            double x = (point.getX() - page.getMinX()) * scale;
            double y = (point.getY() - page.getMinY()) * scale;
            marker.setStartX(x);
            marker.setEndX(x);
            marker.setStartY(Math.max(0, y - 28));
            marker.setEndY(Math.min(height, y + 28));
        };
        position.valueProperty().addListener((observable, oldValue, newValue) -> paint.run());
        paint.run();
        picker.setOnMouseClicked(event -> {
            if (event.getButton() != MouseButton.PRIMARY) return;
            Point2D local = picker.sceneToLocal(event.getSceneX(), event.getSceneY());
            Point2D point = local.multiply(1 / scale).add(page.getMinX(), page.getMinY());
            position.getItems().stream()
                    .min(Comparator.comparingDouble(candidate -> candidate.pagePosition().distance(point)))
                    .ifPresent(position::setValue);
        });
        return picker;
    }

    private static String elementName(String base) {
        return switch (base) {
            case "PAUSENSTRICH" -> "Pausenstrich";
            case "LEERBLOCK" -> "Leerblock";
            default -> "Wiederholungszeichen";
        };
    }

    private static String modifierName(NoteModifier modifier) {
        return switch (modifier) {
            case NORMAL -> "Normal";
            case LANG -> "Lang";
            case KURZ -> "Kurz";
            case FESTE -> "Feste";
            case OKTAV -> "Oktav";
            case OKTAV_LANG -> "Oktav lang";
            case OKTAV_KURZ -> "Oktav kurz";
            case OKTAV_FESTE -> "Oktav feste";
        };
    }

    private static <T> StringConverter<T> labels(Function<T, String> label) {
        return new StringConverter<>() {
            @Override public String toString(T value) { return value == null ? "" : label.apply(value); }
            @Override public T fromString(String value) { throw new UnsupportedOperationException(); }
        };
    }
}
