package com.code.noteswriter;

import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.geometry.BoundingBox;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.WritableImage;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.scene.shape.CubicCurveTo;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Line;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedWriter;
import java.io.StringWriter;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class KeyboardAndExportTest {
    private Controller controller;
    private Parent root;

    @BeforeAll
    static void startJavaFx() throws Exception {
        FutureTask<Void> started = new FutureTask<>(() -> {
            Platform.setImplicitExit(false);
            return null;
        });
        Platform.startup(started);
        started.get(15, TimeUnit.SECONDS);
    }

    @BeforeEach
    void loadPage() throws Exception {
        onFx(() -> {
            FXMLLoader loader = new FXMLLoader(Controller.class.getResource("SzFenster.fxml"));
            root = loader.load();
            controller = loader.getController();
            controller.setModel(new Model());
            new Scene(root, 1400, 900);
            root.applyCss();
            root.layout();
        });
    }

    @Test
    void keyboardWritesAllSevenModifiers() throws Exception {
        onFx(() -> {
            tap(KeyCode.D, false, false, false);
            tap(KeyCode.D, false, true, false);
            tap(KeyCode.D, false, false, true);
            tap(KeyCode.D, true, false, false);
            tap(KeyCode.D, true, true, false);
            tap(KeyCode.D, true, false, true);
            tap(KeyCode.D, false, true, true);
            assertEquals(List.of("D|NORMAL", "D|LANG", "D|KURZ", "D|OKTAV",
                    "D|OKTAV_LANG", "D|OKTAV_KURZ", "D|FESTE"), tokens(controller.Gridpane1));
        });
    }

    @Test
    void fingeringTableShowsAllRegistersAndInsertsOnlyAfterConfirmation() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            stage.setScene(root.getScene());
            try {
                stage.show();
                controller.rightPageButton.fire();
                tap(KeyCode.E);
                Button table = (Button) root.lookup("#fingeringTableButton");
                reviewDialog(table, "Grifftabelle für die Ces-Flöte", "Abbrechen", pane -> {
                    assertEquals(33, pane.lookupAll(".fingering-tile").size());
                    assertTrue(((ToggleButton) pane.lookup("#grip-normal-F")).isSelected());
                    assertNotNull(pane.lookup("#grip-normal-F_1"));
                    ((ToggleButton) pane.lookup("#grip-octave-C1")).fire();
                    assertEquals(List.of("E|NORMAL"), tokens(controller.Gridpane2));
                });
                assertEquals(List.of("E|NORMAL"), tokens(controller.Gridpane2));

                reviewDialog(table, "Grifftabelle für die Ces-Flöte", "Einfügen", pane ->
                        ((ToggleButton) pane.lookup("#grip-high-" + Model.HIGH_F)).fire());
                assertTrue(tokens(controller.Gridpane1).isEmpty());
                String highF = Model.HIGH_F + "|NORMAL";
                assertEquals(List.of("E|NORMAL", highF), tokens(controller.Gridpane2));
                StackPane note = slot(controller.Gridpane2, highF);
                assertTrue(note.getChildren().stream().anyMatch(node -> node instanceof Text t && t.getText().equals("f")));
                ((Button) root.lookup("#undoButton")).fire();
                assertEquals(List.of("E|NORMAL"), tokens(controller.Gridpane2));
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void legacyF1StillLoadsAsHighFisGes() throws Exception {
        onFx(() -> {
            var data = new java.io.StringReader("Seite1;F1|NORMAL\n");
            call("loadDocument", new java.io.BufferedReader(data), false);
            assertEquals(List.of("Fis_Ges1|NORMAL"), tokens(controller.Gridpane1));
        });
    }

    @Test
    void highFisGesTileAndScoreCloseOnlyHolesOneFourAndSeven() throws Exception {
        onFx(() -> {
            TabPane palette = (TabPane) root.lookup("#notePalette");
            palette.getSelectionModel().selectLast();
            root.applyCss();
            root.layout();
            Button tile = (Button) root.lookup("#Fis_Ges1");
            var graphic = assertInstanceOf(javafx.scene.image.ImageView.class, tile.getGraphic());
            var image = graphic.getImage();
            var pixels = image.getPixelReader();
            int[] centers = {16, 26, 36, 51, 61, 71, 81};
            boolean[] closed = {true, false, false, true, false, false, true};

            tile.fire();
            String token = "Fis_Ges1|NORMAL";
            StackPane firstHole = slot(controller.Gridpane1, token);
            List<Ellipse> holes = new ArrayList<>();
            holes.add(assertInstanceOf(Ellipse.class, firstHole.getChildren().getFirst()));
            holes.addAll(controller.Gridpane1.getChildren().stream()
                    .filter(Ellipse.class::isInstance).map(Ellipse.class::cast).toList());
            assertEquals(closed.length, holes.size());
            for (int i = 0; i < closed.length; i++) {
                Color center = pixels.getColor((int) image.getWidth() / 2, centers[i]);
                assertEquals(1, center.getOpacity(), .01);
                assertEquals(closed[i], center.getBrightness() < .5, "Tastengrafik, Loch " + (i + 1));
                assertEquals(closed[i] ? Color.BLACK : Color.WHITE, holes.get(i).getFill(), "Notenblatt, Loch " + (i + 1));
            }
        });
    }

    @Test
    void everyFingeringCanBeInsertedFromTheEditorPalette() throws Exception {
        onFx(() -> {
            TabPane palette = (TabPane) root.lookup("#notePalette");
            assertEquals(List.of("× Oktav", "Normal", "Hoch"),
                    palette.getTabs().stream().map(tab -> tab.getText()).toList());
            assertEquals("Normal", palette.getSelectionModel().getSelectedItem().getText());
            controller.rightPageButton.fire();
            List<FlutePitchMapping.Register> registers = List.of(FlutePitchMapping.Register.OCTAVE,
                    FlutePitchMapping.Register.NORMAL, FlutePitchMapping.Register.HIGH);
            List<String> expected = new ArrayList<>();
            for (int i = 0; i < registers.size(); i++) {
                palette.getSelectionModel().select(i);
                Pane tiles = (Pane) palette.getSelectionModel().getSelectedItem().getContent();
                var notes = registers.get(i).notes();
                assertEquals(notes.size(), tiles.getChildren().size());
                for (int j = 0; j < notes.size(); j++) {
                    var note = notes.get(j);
                    Button tile = (Button) tiles.getChildren().get(j);
                    assertNotNull(tile.getOnDragDetected());
                    tile.fire();
                    expected.add(note.base() + "|" + note.modifier());
                }
            }
            assertEquals(expected, tokens(controller.Gridpane2));
            assertTrue(tokens(controller.Gridpane1).isEmpty());
            ((Button) root.lookup("#undoButton")).fire();
            assertEquals(expected.subList(0, expected.size() - 1), tokens(controller.Gridpane2));
        });
    }

    @Test
    void thirdFluteButtonPreviewsEditableNotesAndCopiesExactPositionsInOneUndoStep() throws Exception {
        onFx(() -> {
            String data = """
                    Seite1;POSITION|2|1
                    Seite1;D|LANG|ANFANG
                    Seite1;D1|KURZ
                    Seite1;PAUSENSTRICH
                    Seite1;Cis_Des|NORMAL
                    Seite1;A|OKTAV
                    Seite1;F_1|FESTE
                    Seite1;GRIFF_1001001|NORMAL
                    Seite1;LEERBLOCK|SIZE|2
                    Seite1;POSITION|4|35
                    Seite1;WIEDERHOLUNG|ENDE
                    Seite1;BOGEN|2,1;3,1
                    Seite1;PAUSE_FREI|100.0|195.0
                    """;
            call("loadDocument", new java.io.BufferedReader(new java.io.StringReader(data)), false);
            List<String> original = tokens(controller.Gridpane1);
            TextField rightHeading = (TextField) root.lookup("#rightMarchText");
            rightHeading.setText("3. Flöte");

            reviewThirdFlute((Button) root.lookup("#copyThirdFluteButton"), "Noten einfügen", preview -> {
                assertTrue(tokens(controller.Gridpane2).isEmpty());
                assertEquals("D", ((ComboBox<?>) preview.lookup("#flutePreviewPitch0")).getValue());
                assertEquals(NoteModifier.OKTAV_LANG, ((ComboBox<?>) preview.lookup("#flutePreviewVariant0")).getValue());
                @SuppressWarnings("unchecked")
                ComboBox<String> pitch = (ComboBox<String>) preview.lookup("#flutePreviewPitch1");
                pitch.setValue("G");
            });

            List<String> expected = List.of("D|OKTAV_LANG|ANFANG", "G|KURZ", "Cis_Des|NORMAL", "A|OKTAV",
                    "F_1|OKTAV_FESTE", "GRIFF_1001001|NORMAL", "LEERBLOCK", "WIEDERHOLUNG|ENDE");
            assertEquals(expected, tokens(controller.Gridpane2));
            assertEquals(original, tokens(controller.Gridpane1));
            assertEquals("3. Flöte", rightHeading.getText());
            assertPosition(slot(controller.Gridpane2, "D|OKTAV_LANG|ANFANG"), 2, 1);
            assertPosition(slot(controller.Gridpane2, "WIEDERHOLUNG|ENDE"), 4, 35);
            assertEquals(2, call("emptyBlockSize", slot(controller.Gridpane2, "LEERBLOCK")));
            StringWriter buffer = new StringWriter();
            BufferedWriter writer = new BufferedWriter(buffer);
            call("writePositionedGridTokens", writer, "Seite2", controller.Gridpane2);
            call("writeAnnotations", writer, "Seite2", controller.Gridpane2);
            writer.flush();
            assertTrue(buffer.toString().contains("Seite2;POSITION|4|1" + System.lineSeparator() + "Seite2;PAUSENSTRICH"));
            assertTrue(buffer.toString().contains("Seite2;PAUSE_FREI|731.0|195.0"));
            assertTrue(buffer.toString().contains("Seite2;BOGEN|2,1;3,1"));

            ((Button) root.lookup("#undoButton")).fire();
            assertTrue(tokens(controller.Gridpane2).isEmpty());
            assertEquals(original, tokens(controller.Gridpane1));
            assertEquals("3. Flöte", rightHeading.getText());
            ((Button) root.lookup("#redoButton")).fire();
            assertEquals(expected, tokens(controller.Gridpane2));
        });
    }

    @Test
    void thirdFluteButtonInsertsBetweenExistingNotesAndCancelKeepsTheScore() throws Exception {
        onFx(() -> {
            Button copy = (Button) root.lookup("#copyThirdFluteButton");
            controller.rightPageButton.fire();
            tap(KeyCode.E);
            copy.fire();
            assertEquals(List.of("E|NORMAL"), tokens(controller.Gridpane2));
            call("restoreSpecialToken", "POSITION|4|1");
            tap(KeyCode.G);
            call("restoreSpecialToken", "BOGEN|0,1;4,1");

            controller.leftPageButton.fire();
            tap(KeyCode.D);
            List<String> existing = List.of("E|NORMAL", "G|NORMAL");
            reviewThirdFlute(copy, "Abbrechen", preview -> {
                ((ComboBox<?>) preview.lookup("#fluteInsertionPoint")).getSelectionModel().select(0);
                assertEquals(existing, tokens(controller.Gridpane2));
            });
            assertEquals(existing, tokens(controller.Gridpane2));

            reviewThirdFlute(copy, "Noten einfügen", preview -> {
                Pane targetPage = (Pane) preview.lookup("#fluteTargetPage");
                var image = assertInstanceOf(javafx.scene.image.ImageView.class, targetPage.getChildren().getFirst());
                ComboBox<?> positions = (ComboBox<?>) preview.lookup("#fluteInsertionPoint");
                var beforeG = (FluteConversionDialog.InsertionPoint) positions.getItems().get(2);
                double scale = image.getFitWidth() / image.getViewport().getWidth();
                var point = beforeG.pagePosition().subtract(image.getViewport().getMinX(), image.getViewport().getMinY());
                var scene = targetPage.localToScene(point.multiply(scale));
                Event.fireEvent(targetPage, new MouseEvent(MouseEvent.MOUSE_CLICKED, scene.getX(), scene.getY(),
                        0, 0, MouseButton.PRIMARY, 1, false, false, false, false, false, false, false,
                        false, false, true, new PickResult(targetPage, scene.getX(), scene.getY())));
                assertEquals(beforeG, positions.getValue());
            });
            assertEquals(List.of("E|NORMAL", "D|OKTAV", "G|NORMAL"), tokens(controller.Gridpane2));
            assertPosition(slot(controller.Gridpane2, "E|NORMAL"), 0, 1);
            assertPosition(slot(controller.Gridpane2, "D|OKTAV"), 4, 1);
            assertPosition(slot(controller.Gridpane2, "G|NORMAL"), 5, 1);
            StringWriter buffer = new StringWriter();
            BufferedWriter writer = new BufferedWriter(buffer);
            call("writeAnnotations", writer, "Seite2", controller.Gridpane2);
            writer.flush();
            assertTrue(buffer.toString().contains("Seite2;BOGEN|0,1;5,1"));
            ((Button) root.lookup("#undoButton")).fire();
            assertEquals(existing, tokens(controller.Gridpane2));
            assertEquals(List.of("D|NORMAL"), tokens(controller.Gridpane1));

            reviewThirdFlute(copy, "Noten einfügen", preview ->
                    ((ComboBox<?>) preview.lookup("#fluteInsertionPoint")).getSelectionModel().select(1));
            assertPosition(slot(controller.Gridpane2, "D|OKTAV"), 1, 1);
            assertPosition(slot(controller.Gridpane2, "G|NORMAL"), 4, 1);
        });
    }

    @Test
    void thirdFlutePreviewDisablesInsertionWhenTheChosenPositionDoesNotFit() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            controller.rightPageButton.fire();
            call("restoreSpecialToken", "POSITION|40|103");
            tap(KeyCode.E);
            reviewThirdFlute((Button) root.lookup("#copyThirdFluteButton"), "Abbrechen", preview ->
                    assertTrue(fluteDialogButton(preview, "Noten einfügen").isDisabled()));
            assertEquals(List.of("E|NORMAL"), tokens(controller.Gridpane2));
            assertPosition(slot(controller.Gridpane2, "E|NORMAL"), 40, 103);
        });
    }

    @Test
    void importedGripsAndAttachedRepeatsSurviveUndoAndSzRoundTrip() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            String grip = "GRIFF_1001001|KURZ|ANFANG";
            var scan = new FingeringScan.Page(null, null, List.of(
                    new FingeringScan.Cell(0, 2, grip),
                    new FingeringScan.Cell(2, 1, "A|NORMAL"),
                    new FingeringScan.Cell(2, 2, "WIEDERHOLUNG|ENDE")),
                    List.of(new FingeringScan.Pause(2, 1)), List.of(), List.of(), 1);
            controller.importScanPages(List.of(new ScanImport.Page(scan,
                    List.of(new ScanImport.TextLine("Kurze Pause", 210, 405, 20)))));
            StackPane note = slot(controller.Gridpane1, grip);
            assertPosition(note, 2, 1);
            assertPosition(slot(controller.Gridpane1, "A|NORMAL"), 1, 35);
            List<Node> repeatLines = new ArrayList<>();
            call("collectRepeatLines", note, repeatLines);
            assertEquals(2, repeatLines.size());

            StringWriter buffer = new StringWriter();
            BufferedWriter writer = new BufferedWriter(buffer);
            call("writePositionedGridTokens", writer, "Seite1", controller.Gridpane1);
            call("writeAnnotations", writer, "Seite1", controller.Gridpane1);
            writer.flush();
            assertTrue(buffer.toString().contains(grip));
            assertTrue(buffer.toString().contains("PAUSENSTRICH"));

            call("handleUndoAction", (Object) null);
            assertEquals(List.of("D|NORMAL"), tokens(controller.Gridpane1));
            call("loadDocument", new java.io.BufferedReader(new java.io.StringReader(buffer.toString())), false);
            assertPosition(slot(controller.Gridpane1, grip), 2, 1);
            Pane annotations = (Pane) root.lookup("#annotationOverlay");
            assertTrue(annotations.getChildren().stream().anyMatch(node -> node instanceof Text text
                    && "Kurze Pause".equals(text.getText())));
        });
    }

    @Test
    void microphoneInsertsOnlyStableSupportedNotesOnActivePage() throws Exception {
        onFx(() -> {
            controller.acceptMicrophoneReading(new MicrophoneInput.Reading(1479.98, 79, false));
            assertTrue(tokens(controller.Gridpane1).isEmpty());
            controller.acceptMicrophoneReading(new MicrophoneInput.Reading(1479.98, 79, true));
            assertEquals(List.of("G|NORMAL"), tokens(controller.Gridpane1));
            controller.acceptMicrophoneReading(new MicrophoneInput.Reading(Double.NaN, -1, false));
            Label microphoneStatus = (Label) root.lookup("#microphoneStatus");
            assertTrue(microphoneStatus.getText().contains("1479,98 Hz"));
            assertTrue(microphoneStatus.getText().contains("Grifflage: G5"));
            controller.rightPageButton.fire();
            controller.acceptMicrophoneReading(new MicrophoneInput.Reading(1661.22, 81, true));
            controller.acceptMicrophoneReading(new MicrophoneInput.Reading(261.63, 60, true));
            assertEquals(List.of("A|NORMAL"), tokens(controller.Gridpane2));
            assertEquals(List.of("G|NORMAL"), tokens(controller.Gridpane1));
        });
    }

    @Test
    void microphoneDistinguishesBasicOctaveAndHighA() throws Exception {
        onFx(() -> {
            controller.acceptMicrophoneReading(new MicrophoneInput.Reading(830.609, 69, true));
            controller.acceptMicrophoneReading(new MicrophoneInput.Reading(1661.219, 81, true));
            controller.acceptMicrophoneReading(new MicrophoneInput.Reading(3322.438, 93, true));
            assertEquals(List.of("A|OKTAV", "A|NORMAL", "A1|NORMAL"), tokens(controller.Gridpane1));
        });
    }

    @Test
    void microphoneOnlyShowsFloatingStopControlDuringRecording() throws Exception {
        onFx(() -> {
            Button toggle = (Button) root.lookup("#microphoneOverlayButton");
            Button start = (Button) root.lookup("#microphoneButton");
            Pane microphoneTools = (Pane) root.lookup("#microphoneTools");
            assertFalse(toggle.isVisible());
            assertFalse(toggle.isManaged());
            assertTrue(microphoneTools.isVisible());
            assertTrue(microphoneTools.isManaged());
            assertNotNull(toggle.getOnAction());
            assertInstanceOf(Circle.class, start.getGraphic());
            assertEquals("Mikrofon starten", start.getText());

            call("setMicrophoneControls", true);
            assertTrue(toggle.isVisible());
            assertTrue(toggle.isManaged());
            assertFalse(microphoneTools.isVisible());
            assertFalse(microphoneTools.isManaged());
            Rectangle stop = assertInstanceOf(Rectangle.class, toggle.getGraphic());
            assertEquals(stop.getWidth(), stop.getHeight());
            assertEquals("Mikrofon stoppen", toggle.getAccessibleText());
            assertEquals("Mikrofon stoppen", toggle.getText());
            assertTrue(toggle.getPseudoClassStates().contains(PseudoClass.getPseudoClass("recording")));
            root.applyCss();
            root.layout();
            assertFalse(toggle.getBorder().getStrokes().isEmpty());
            assertSame(controller.printArea, toggle.getParent());
            assertEquals(controller.printArea.getWidth() - 14, toggle.getBoundsInParent().getMaxX(), 1);
            assertEquals(10, toggle.getBoundsInParent().getMinY(), 1);
            assertTrue(toggle.getWidth() < 250);
            var canvas = (StackPane) root.lookup("#pageCanvas");
            assertNull(canvas.lookup("#microphoneOverlayButton"));
            call("snapshotPageForPrint");
            assertTrue(toggle.isVisible());

            var microphone = Controller.class.getDeclaredField("microphone");
            microphone.setAccessible(true);
            microphone.set(controller, new MicrophoneInput());
            toggle.fire();
            assertNull(microphone.get(controller));
            assertFalse(toggle.isVisible());
            assertFalse(toggle.isManaged());
            assertTrue(microphoneTools.isVisible());
            assertTrue(microphoneTools.isManaged());
            assertFalse(start.isDisabled());
        });
    }

    @Test
    void everyAvailablePitchHasAKey() throws Exception {
        onFx(() -> {
            KeyCode[] keys = {KeyCode.S, KeyCode.D, KeyCode.R, KeyCode.E, KeyCode.F, KeyCode.V,
                    KeyCode.T, KeyCode.G, KeyCode.Z, KeyCode.A, KeyCode.B, KeyCode.H,
                    KeyCode.DIGIT1, KeyCode.DIGIT2, KeyCode.DIGIT3, KeyCode.DIGIT4, KeyCode.DIGIT5,
                    KeyCode.DIGIT6, KeyCode.DIGIT7, KeyCode.DIGIT8, KeyCode.DIGIT9, KeyCode.DIGIT0};
            for (KeyCode key : keys) tap(key);
            assertEquals(List.of("Cis_Des|NORMAL", "D|NORMAL", "Dis_Es|NORMAL", "E|NORMAL",
                    "F|NORMAL", "F_1|NORMAL", "Fis_Ges|NORMAL", "G|NORMAL", "Gis_As|NORMAL",
                    "A|NORMAL", "Ais_B|NORMAL", "H|NORMAL", "C1|NORMAL", "Cis_Des1|NORMAL",
                    "D1|NORMAL", "Dis_Es1|NORMAL", "E1|NORMAL", Model.HIGH_F + "|NORMAL", "Fis_Ges1|NORMAL",
                    "G1|NORMAL", "Gis_As1|NORMAL", "A1|NORMAL"), tokens(controller.Gridpane1));
        });
    }

    @Test
    void unsupportedOctavesAreRejectedWithoutConsumingASlot() throws Exception {
        onFx(() -> {
            tap(KeyCode.S, true, false, false);
            tap(KeyCode.DIGIT5, true, true, false);
            assertTrue(tokens(controller.Gridpane1).isEmpty());
            assertTrue(((Label) root.lookup("#keyboardStatus")).getText().contains("nicht verfügbar"));
            tap(KeyCode.D);
            assertPosition(slot(controller.Gridpane1, "D|NORMAL"), 0, 1);
        });
    }

    @Test
    void holdingAKeyDoesNotCreateRepeatedNotes() throws Exception {
        onFx(() -> {
            key(root, KeyEvent.KEY_PRESSED, KeyCode.D, false, false, false);
            key(root, KeyEvent.KEY_PRESSED, KeyCode.D, false, false, false);
            assertEquals(1, tokens(controller.Gridpane1).size());
            key(root, KeyEvent.KEY_RELEASED, KeyCode.D, false, false, false);
            tap(KeyCode.D);
            assertEquals(2, tokens(controller.Gridpane1).size());
        });
    }

    @Test
    void textFieldsKeepNormalTypingAndDeletion() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            for (String id : List.of("leftCircleText", "rightCircleText", "leftMarchText", "rightMarchText", "freeTextInput")) {
                TextField field = (TextField) root.lookup("#" + id);
                field.setText("Marsch");
                field.positionCaret(field.getLength());
                for (KeyCode code : List.of(KeyCode.D, KeyCode.BACK_SPACE, KeyCode.DELETE, KeyCode.ENTER)) {
                    key(field, KeyEvent.KEY_PRESSED, code, false, false, false);
                    key(field, KeyEvent.KEY_RELEASED, code, false, false, false);
                }
                assertEquals("Marsc", field.getText());
            }
            assertEquals(List.of("D|NORMAL"), tokens(controller.Gridpane1));
        });
    }

    @Test
    void selectedOlderNotesAreDeletedByBackspaceAndDelete() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            tap(KeyCode.E);
            call("selectNote", slot(controller.Gridpane1, "D|NORMAL"), controller.Gridpane1);
            tap(KeyCode.G);
            assertEquals(List.of("D|NORMAL", "E|NORMAL", "G|NORMAL"), tokens(controller.Gridpane1));
            call("selectNote", slot(controller.Gridpane1, "D|NORMAL"), controller.Gridpane1);
            tap(KeyCode.BACK_SPACE);
            assertEquals(List.of("E|NORMAL", "G|NORMAL"), tokens(controller.Gridpane1));
            assertPosition(slot(controller.Gridpane1, "E|NORMAL"), 0, 1);
            call("selectNote", slot(controller.Gridpane1, "E|NORMAL"), controller.Gridpane1);
            tap(KeyCode.DELETE);
            assertEquals(List.of("G|NORMAL"), tokens(controller.Gridpane1));
        });
    }

    @Test
    void holdingDeleteKeysRemovesSeveralNotes() throws Exception {
        onFx(() -> {
            for (int i = 0; i < 5; i++) tap(KeyCode.D);
            key(root, KeyEvent.KEY_PRESSED, KeyCode.BACK_SPACE, false, false, false);
            key(root, KeyEvent.KEY_PRESSED, KeyCode.BACK_SPACE, false, false, false);
            key(root, KeyEvent.KEY_PRESSED, KeyCode.BACK_SPACE, false, false, false);
            key(root, KeyEvent.KEY_RELEASED, KeyCode.BACK_SPACE, false, false, false);
            assertEquals(2, tokens(controller.Gridpane1).size());

            key(root, KeyEvent.KEY_PRESSED, KeyCode.DELETE, false, false, false);
            key(root, KeyEvent.KEY_PRESSED, KeyCode.DELETE, false, false, false);
            key(root, KeyEvent.KEY_RELEASED, KeyCode.DELETE, false, false, false);
            assertTrue(tokens(controller.Gridpane1).isEmpty());
        });
    }

    @Test
    void programVersionIsVisibleAndDoesNotChangeForNewImages() throws Exception {
        onFx(() -> {
            Label version = (Label) root.lookup("#versionLabel");
            assertEquals("Version " + AppInfo.VERSION, version.getText());
            tap(KeyCode.D);
            assertEquals("Version " + AppInfo.VERSION, version.getText());
            tap(KeyCode.E);
            assertEquals("Version " + AppInfo.VERSION, version.getText());
        });
    }

    @Test
    void pauseHitAreaSelectsOutsideStrokeAndFollowsItsPosition() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            controller.pauseStrokeButton.fire();
            Pane pauses = (Pane) root.lookup("#pauseOverlay");
            Pane hits = (Pane) root.lookup("#pauseHitOverlay");
            Line line = (Line) pauses.getChildren().get(0);
            Rectangle hit = (Rectangle) hits.getChildren().get(0);
            assertTrue(hit.contains(4, 8));
            assertFalse(line.contains(4, 8));
            assertTrue((Boolean) call("isElementSelectionTarget", hit));
            assertNotNull(hit.getOnMouseDragged());
            assertNotNull(hit.getOnMouseReleased());
            mouseClick(hit);
            assertNotNull(line.getEffect());
            line.setLayoutX(350);
            line.setLayoutY(225);
            assertEquals(350, hit.getLayoutX());
            assertEquals(225, hit.getLayoutY());
            tap(KeyCode.DELETE);
            assertTrue(pauses.getChildren().isEmpty());
            assertTrue(hits.getChildren().isEmpty());
        });
    }

    @Test
    void deleteAndBackspaceRemoveSelectedPauseAndRepeat() throws Exception {
        onFx(() -> {
            Pane pauseOverlay = (Pane) root.lookup("#pauseOverlay");
            tap(KeyCode.D);
            controller.pauseStrokeButton.fire();
            assertEquals(1, pauseOverlay.getChildren().size());
            mouseClick(pauseOverlay.getChildren().get(0));
            tap(KeyCode.BACK_SPACE);
            assertTrue(pauseOverlay.getChildren().isEmpty());
            assertEquals(List.of("D|NORMAL"), tokens(controller.Gridpane1));

            call("appendSerializedToken", "WIEDERHOLUNG|GESTRICHELT");
            tap(KeyCode.E);
            StackPane repeat = slot(controller.Gridpane1, "WIEDERHOLUNG|GESTRICHELT");
            Rectangle hit = (Rectangle) repeat.getChildren().stream().filter(Rectangle.class::isInstance)
                    .findFirst().orElseThrow();
            assertTrue(hit.getWidth() > 2);
            mouseClick(hit);
            assertNotNull(repeat.getEffect());
            tap(KeyCode.BACK_SPACE);
            assertEquals(List.of("D|NORMAL", "E|NORMAL"), tokens(controller.Gridpane1));

            tap(KeyCode.Z, false, true, false);
            assertEquals(List.of("D|NORMAL", "WIEDERHOLUNG|GESTRICHELT", "E|NORMAL"), tokens(controller.Gridpane1));
        });
    }

    @Test
    void deletingAnAttachedRepeatKeepsItsNoteAndTheFollowingNote() throws Exception {
        onFx(() -> {
            call("appendSerializedToken", "D|LANG|ANFANG");
            tap(KeyCode.E);
            for (KeyCode key : List.of(KeyCode.BACK_SPACE, KeyCode.DELETE)) {
                StackPane note = slot(controller.Gridpane1, "D|LANG|ANFANG");
                Node marker = note.getChildren().stream()
                        .filter(child -> Boolean.TRUE.equals(child.getProperties().get("attachedRepeat")))
                        .findFirst().orElseThrow();
                assertFalse(marker.isMouseTransparent());
                List<Node> strokes = new ArrayList<>();
                call("collectRepeatLines", marker, strokes);
                mouseClick(strokes.getLast());
                assertNotNull(marker.getEffect());
                assertNull(note.getEffect());
                tap(key);
                assertEquals(List.of("D|LANG", "E|NORMAL"), tokens(controller.Gridpane1));
                assertSame(note, slot(controller.Gridpane1, "D|LANG"));
                assertFalse(note.getChildren().contains(marker));
                tap(KeyCode.Z, false, true, false);
            }
        });
    }

    @Test
    void selectedFreeTextIsDeletedByBackspaceAndDeleteWithoutRemovingNotes() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            TextField input = (TextField) root.lookup("#freeTextInput");
            Pane overlay = (Pane) root.lookup("#annotationOverlay");
            for (KeyCode key : List.of(KeyCode.BACK_SPACE, KeyCode.DELETE)) {
                input.setText("Marschname");
                controller.addFreeTextButton.fire();
                Text text = (Text) overlay.getChildren().stream()
                        .filter(Text.class::isInstance).findFirst().orElseThrow();
                mouseClick(text);
                assertEquals(Color.web("#C62828"), text.getFill());
                tap(key);
                assertFalse(overlay.getChildren().contains(text));
                assertEquals(List.of("D|NORMAL"), tokens(controller.Gridpane1));
            }
        });
    }

    @Test
    void selectionRectangleAlsoSelectsFreeText() throws Exception {
        onFx(() -> {
            TextField input = (TextField) root.lookup("#freeTextInput");
            Pane overlay = (Pane) root.lookup("#annotationOverlay");
            Pane page = (Pane) root.lookup("#pageCanvas");
            for (String value : List.of("Erster Text", "Zweiter Text")) {
                input.setText(value);
                controller.addFreeTextButton.fire();
            }
            List<Text> texts = overlay.getChildren().stream().filter(Text.class::isInstance)
                    .map(Text.class::cast).toList();
            texts.get(0).setLayoutX(100);
            texts.get(0).setLayoutY(150);
            texts.get(1).setLayoutX(220);
            texts.get(1).setLayoutY(150);
            root.layout();
            Bounds first = page.sceneToLocal(texts.get(0).localToScene(texts.get(0).getBoundsInLocal()));
            Bounds second = page.sceneToLocal(texts.get(1).localToScene(texts.get(1).getBoundsInLocal()));
            double minX = Math.min(first.getMinX(), second.getMinX()) - 5;
            double minY = Math.min(first.getMinY(), second.getMinY()) - 5;
            double maxX = Math.max(first.getMaxX(), second.getMaxX()) + 5;
            double maxY = Math.max(first.getMaxY(), second.getMaxY()) + 5;
            var sceneStart = page.localToScene(minX, minY);
            var sceneEnd = page.localToScene(maxX, maxY);
            Event.fireEvent(page, new MouseEvent(MouseEvent.MOUSE_PRESSED,
                    sceneStart.getX(), sceneStart.getY(), sceneStart.getX(), sceneStart.getY(),
                    MouseButton.PRIMARY, 1, false, false, false, false,
                    true, false, false, false, false, true,
                    new PickResult(page, minX, minY)));
            var startField = Controller.class.getDeclaredField("selectionStart");
            startField.setAccessible(true);
            assertNotNull(startField.get(controller));
            Event.fireEvent(page, new MouseEvent(MouseEvent.MOUSE_DRAGGED,
                    sceneEnd.getX(), sceneEnd.getY(), sceneEnd.getX(), sceneEnd.getY(),
                    MouseButton.PRIMARY, 1, false, false, false, false,
                    true, false, false, false, false, true,
                    new PickResult(page, maxX, maxY)));
            var rectangleField = Controller.class.getDeclaredField("selectionRectangle");
            rectangleField.setAccessible(true);
            assertTrue(((javafx.scene.shape.Rectangle) rectangleField.get(controller)).isVisible());
            Event.fireEvent(page, new MouseEvent(MouseEvent.MOUSE_RELEASED,
                    sceneEnd.getX(), sceneEnd.getY(), sceneEnd.getX(), sceneEnd.getY(),
                    MouseButton.PRIMARY, 1, false, false, false, false,
                    false, false, false, false, false, true,
                    new PickResult(page, maxX, maxY)));
                assertEquals(Color.web("#C62828"), texts.get(0).getFill());
                assertEquals(Color.web("#C62828"), texts.get(1).getFill());
            tap(KeyCode.DELETE);
            assertTrue(overlay.getChildren().stream().noneMatch(Text.class::isInstance));
            tap(KeyCode.Z, false, true, false);
            assertEquals(2, overlay.getChildren().stream().filter(Text.class::isInstance).count());
        });
    }

    @Test
    void editedFreeTextKeepsSizeAndCanBeUndone() throws Exception {
        onFx(() -> {
            ((TextField) root.lookup("#freeTextInput")).setText("Alt");
            controller.addFreeTextButton.fire();
            Pane overlay = (Pane) root.lookup("#annotationOverlay");
            Text text = (Text) overlay.getChildren().stream()
                    .filter(Text.class::isInstance).findFirst().orElseThrow();
            assertNotNull(text.getOnMouseClicked());
            call("setTextAnnotationSize", text, 30);
            call("setTextAnnotationText", text, "Neu");
            assertEquals("Neu", text.getText());
            assertEquals(30, text.getFont().getSize());
            StringWriter data = new StringWriter();
            BufferedWriter writer = new BufferedWriter(data);
            call("writeAnnotations", writer, "Seite1", controller.Gridpane1);
            writer.flush();
            assertTrue(data.toString().contains("TEXT|TmV1|"));
            tap(KeyCode.Z, false, true, false);
            Text restored = (Text) overlay.getChildren().stream()
                    .filter(Text.class::isInstance).findFirst().orElseThrow();
            assertEquals("Alt", restored.getText());
            assertEquals(30, restored.getFont().getSize());
        });
    }

    @Test
    void textSizeSurvivesSerializationAndUndo() throws Exception {
        onFx(() -> {
            ((TextField) root.lookup("#freeTextInput")).setText("Marschname");
            controller.addFreeTextButton.fire();
            Pane overlay = (Pane) root.lookup("#annotationOverlay");
            Text text = (Text) overlay.getChildren().stream()
                    .filter(Text.class::isInstance).findFirst().orElseThrow();
            call("setTextAnnotationSize", text, 30);
            assertEquals(30, text.getFont().getSize());
            StringWriter data = new StringWriter();
            BufferedWriter writer = new BufferedWriter(data);
            call("writeAnnotations", writer, "Seite1", controller.Gridpane1);
            writer.flush();
            assertTrue(data.toString().trim().endsWith("|30"));
            tap(KeyCode.Z, false, true, false);
            Text restored = (Text) overlay.getChildren().stream()
                    .filter(Text.class::isInstance).findFirst().orElseThrow();
            assertEquals(18, restored.getFont().getSize());
            tap(KeyCode.Z, true, true, false);
            Text redone = (Text) overlay.getChildren().stream()
                    .filter(Text.class::isInstance).findFirst().orElseThrow();
            assertEquals(30, redone.getFont().getSize());
        });
    }

    @Test
    void oldTextFormatLoadsCorrectly() throws Exception {
        onFx(() -> {
            call("restoreSpecialToken", "TEXT|VGVzdA==|100|120");
            call("restoreSpecialToken", "TEXT|TmV1|160|120|30");
            Pane overlay = (Pane) root.lookup("#annotationOverlay");
            List<Text> texts = overlay.getChildren().stream()
                    .filter(Text.class::isInstance).map(Text.class::cast).toList();
            assertEquals(List.of(18.0, 30.0), texts.stream()
                    .map(text -> text.getFont().getSize()).toList());
        });
    }

    @Test
    void escapeClearsEverySelectionWithoutDeletingElements() throws Exception {
        onFx(() -> {
            Pane pauseOverlay = (Pane) root.lookup("#pauseOverlay");
            Pane annotationOverlay = (Pane) root.lookup("#annotationOverlay");
            tap(KeyCode.D);
            tap(KeyCode.E);
            StackPane note = slot(controller.Gridpane1, "D|NORMAL");
            mouseClick(note);
            tap(KeyCode.ESCAPE);
            assertNull(note.getEffect());

            controller.pauseStrokeButton.fire();
            Line pause = (Line) pauseOverlay.getChildren().get(0);
            mouseClick(pause);
            tap(KeyCode.ESCAPE);
            assertEquals(Color.BLACK, pause.getStroke());
            assertTrue(pauseOverlay.getChildren().contains(pause));

            call("appendSerializedToken", "WIEDERHOLUNG|EINZELSTRICH");
            StackPane repeat = slot(controller.Gridpane1, "WIEDERHOLUNG|EINZELSTRICH");
            mouseClick(repeat);
            tap(KeyCode.ESCAPE);
            assertNull(repeat.getEffect());

            ((TextField) root.lookup("#freeTextInput")).setText("Titel");
            controller.addFreeTextButton.fire();
            Text text = (Text) annotationOverlay.getChildren().stream()
                    .filter(Text.class::isInstance).findFirst().orElseThrow();
            mouseClick(text);
            tap(KeyCode.ESCAPE);
            assertEquals(Color.BLACK, text.getFill());
            assertTrue(annotationOverlay.getChildren().contains(text));

            call("setSelectedNotes", List.of(note, slot(controller.Gridpane1, "E|NORMAL")));
            call("handleAddSlurAction", (Object) null);
            Path slur = (Path) annotationOverlay.getChildren().stream()
                    .filter(Path.class::isInstance).findFirst().orElseThrow();
            mouseClick(slur);
            tap(KeyCode.ESCAPE);
            assertEquals(Color.BLACK, slur.getStroke());
            assertEquals(List.of("D|NORMAL", "E|NORMAL", "WIEDERHOLUNG|EINZELSTRICH"),
                    tokens(controller.Gridpane1));
        });
    }

    @Test
    void backspaceAndDeleteRemoveTheSelectedSlurWithoutDeletingNotes() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            tap(KeyCode.E);
            tap(KeyCode.F);
            call("restoreSpecialToken", "BOGEN|0,1;1,1");
            Pane annotations = (Pane) root.lookup("#annotationOverlay");
            Pane hitAreas = (Pane) root.lookup("#slurHitOverlay");
            for (KeyCode key : List.of(KeyCode.BACK_SPACE, KeyCode.DELETE)) {
                Path slur = assertInstanceOf(Path.class, annotations.getChildren().getFirst());
                mouseClick(hitAreas.getChildren().getFirst());
                assertNotNull(slur.getEffect());

                tap(key);
                assertTrue(annotations.getChildren().isEmpty());
                assertTrue(hitAreas.getChildren().isEmpty());
                assertEquals(List.of("D|NORMAL", "E|NORMAL", "F|NORMAL"), tokens(controller.Gridpane1));

                tap(KeyCode.Z, false, true, false);
                assertEquals(1, annotations.getChildren().size());
                assertEquals(1, hitAreas.getChildren().size());
            }
        });
    }

    @Test
    void slurContinuesFromTheLastNoteIntoTheNextRowAndItsHeightSurvivesUndoAndLoad() throws Exception {
        onFx(() -> {
            call("restoreSpecialToken", "POSITION|40|1");
            tap(KeyCode.D);
            tap(KeyCode.E);
            StackPane first = slot(controller.Gridpane1, "D|NORMAL");
            StackPane next = slot(controller.Gridpane1, "E|NORMAL");
            mouseClick(first);
            Event.fireEvent(next, new MouseEvent(MouseEvent.MOUSE_CLICKED, 1, 1, 1, 1,
                    MouseButton.PRIMARY, 1, false, true, false, false, false, false, false,
                    false, false, true, new PickResult(next, 1, 1)));
            call("handleAddSlurAction", (Object) null);

            Pane annotations = (Pane) root.lookup("#annotationOverlay");
            Path slur = assertInstanceOf(Path.class, annotations.getChildren().getFirst());
            assertEquals(4, slur.getElements().size());
            MoveTo start = (MoveTo) slur.getElements().get(0);
            CubicCurveTo outgoing = (CubicCurveTo) slur.getElements().get(1);
            MoveTo incoming = (MoveTo) slur.getElements().get(2);
            CubicCurveTo end = (CubicCurveTo) slur.getElements().get(3);
            assertTrue(outgoing.getX() - start.getX() >= 15);
            assertTrue(end.getX() - incoming.getX() >= 10);
            assertTrue(outgoing.getY() < start.getY());
            assertTrue(incoming.getY() < end.getY());

            Pane targets = (Pane) root.lookup("#slurHitOverlay");
            Path hit = assertInstanceOf(Path.class, targets.getChildren().getFirst());
            mouseClick(hit);
            double original = outgoing.getControlY1();
            tap(KeyCode.SUBTRACT);
            assertEquals(start.getY() + 1.5, ((MoveTo) slur.getElements().getFirst()).getY(), 0.001);
            tap(KeyCode.ADD);
            tap(KeyCode.ADD);
            double higher = ((CubicCurveTo) slur.getElements().get(1)).getControlY1();
            assertEquals(original - 4.5, higher, 0.001);
            assertEquals(higher, ((CubicCurveTo) hit.getElements().get(1)).getControlY1(), 0.001);
            double raisedStart = ((MoveTo) slur.getElements().getFirst()).getY();
            assertEquals(start.getY() - 1.5, raisedStart, 0.001);
            assertEquals(end.getY() - 1.5, ((CubicCurveTo) slur.getElements().get(3)).getY(), 0.001);
            assertEquals(raisedStart, ((MoveTo) hit.getElements().getFirst()).getY(), 0.001);
            tap(KeyCode.SUBTRACT);
            assertEquals(original, ((CubicCurveTo) slur.getElements().get(1)).getControlY1(), 0.001);
            assertEquals(start.getY(), ((MoveTo) slur.getElements().getFirst()).getY(), 0.001);
            tap(KeyCode.Z, false, true, false);

            StringWriter buffer = new StringWriter();
            BufferedWriter writer = new BufferedWriter(buffer);
            call("writePositionedGridTokens", writer, "Seite1", controller.Gridpane1);
            call("writeAnnotations", writer, "Seite1", controller.Gridpane1);
            writer.flush();
            assertTrue(buffer.toString().contains("Seite1;BOGEN|40,1;0,18|3"));
            call("loadDocument", new java.io.BufferedReader(new java.io.StringReader(buffer.toString())), false);
            Path reloaded = assertInstanceOf(Path.class, annotations.getChildren().getFirst());
            assertEquals(4, reloaded.getElements().size());
            assertEquals(higher, ((CubicCurveTo) reloaded.getElements().get(1)).getControlY1(), 0.001);
            assertEquals(raisedStart, ((MoveTo) reloaded.getElements().getFirst()).getY(), 0.001);

            call("restoreSpecialToken", "POSITION|0|35");
            tap(KeyCode.F);
            call("restoreSpecialToken", "BOGEN|40,1;0,35");
            Path acrossThreeRows = assertInstanceOf(Path.class, annotations.getChildren().getLast());
            assertEquals(6, acrossThreeRows.getElements().size());
        });
    }

    @Test
    void freePauseKeepsItsPositionAcrossCompactionAndSerialization() throws Exception {
        onFx(() -> {
            Pane pauseOverlay = (Pane) root.lookup("#pauseOverlay");
            tap(KeyCode.D);
            tap(KeyCode.E);
            controller.pauseStrokeButton.fire();
            Line pause = (Line) pauseOverlay.getChildren().get(0);
            pause.setLayoutX(350);
            pause.setLayoutY(210);
            var markersField = Controller.class.getDeclaredField("pauseMarkers");
            markersField.setAccessible(true);
            Object marker = ((List<?>) markersField.get(controller)).get(0);
            var freeField = marker.getClass().getDeclaredField("free");
            freeField.setAccessible(true);
            freeField.setBoolean(marker, true);

            call("selectNote", slot(controller.Gridpane1, "D|NORMAL"), controller.Gridpane1);
            tap(KeyCode.DELETE);
            assertEquals(1, pauseOverlay.getChildren().size());
            assertEquals(350, pause.getLayoutX());
            assertEquals(210, pause.getLayoutY());

            StringWriter data = new StringWriter();
            BufferedWriter writer = new BufferedWriter(data);
            call("writeAnnotations", writer, "Seite1", controller.Gridpane1);
            writer.flush();
            assertTrue(data.toString().contains("Seite1;PAUSE_FREI|350.0|210.0"));
            call("restoreSpecialToken", "PAUSE_FREI|350.0|210.0");
            assertEquals(2, pauseOverlay.getChildren().size());
            assertEquals(350, ((Line) pauseOverlay.getChildren().get(1)).getLayoutX());
        });
    }

    @Test
    void pauseSnapsAfterLastNoteAndSerializesAtTheEnd() throws Exception {
        onFx(() -> {
            Pane overlay = (Pane) root.lookup("#pauseOverlay");
            controller.pauseStrokeButton.fire();
            tap(KeyCode.D);
            tap(KeyCode.E);
            root.layout();
            Line line = (Line) overlay.getChildren().get(0);
            StackPane last = slot(controller.Gridpane1, "E|NORMAL");
            Bounds bounds = overlay.sceneToLocal(last.localToScene(last.getBoundsInLocal()));
            double endX = bounds.getMaxX() + controller.Gridpane1.getHgap() / 2.0;
            line.setLayoutX(endX + 2);
            line.setLayoutY(bounds.getMinY() - 6);
            var markersField = Controller.class.getDeclaredField("pauseMarkers");
            markersField.setAccessible(true);
            Object marker = ((List<?>) markersField.get(controller)).get(0);
            assertTrue((boolean) call("snapPauseMarkerToNearestNote", marker));
            assertEquals(endX, line.getLayoutX(), 0.01);
            StringWriter data = new StringWriter();
            BufferedWriter writer = new BufferedWriter(data);
            call("writeGridTokens", writer, "Seite1", controller.Gridpane1);
            writer.flush();
            assertEquals(List.of("Seite1;D|NORMAL", "Seite1;E|NORMAL", "Seite1;PAUSENSTRICH"),
                    data.toString().lines().toList());
        });
    }

    @Test
    void pauseSnapsToAnExistingNoteAndSerializesAtThatSlot() throws Exception {
        onFx(() -> {
            Pane overlay = (Pane) root.lookup("#pauseOverlay");
            tap(KeyCode.D);
            tap(KeyCode.E);
            controller.pauseStrokeButton.fire();
            Line line = (Line) overlay.getChildren().get(0);
            StackPane first = slot(controller.Gridpane1, "D|NORMAL");
            var bounds = overlay.sceneToLocal(first.localToScene(first.getBoundsInLocal()));
            line.setLayoutX(bounds.getMinX() - controller.Gridpane1.getHgap() / 2.0);
            line.setLayoutY(bounds.getMinY() - 6);
            var markersField = Controller.class.getDeclaredField("pauseMarkers");
            markersField.setAccessible(true);
            Object marker = ((List<?>) markersField.get(controller)).get(0);
            assertTrue((boolean) call("snapPauseMarkerToNearestNote", marker));
            var column = marker.getClass().getDeclaredField("column");
            column.setAccessible(true);
            assertEquals(0, column.getInt(marker));
            StringWriter data = new StringWriter();
            BufferedWriter writer = new BufferedWriter(data);
            call("writeGridTokens", writer, "Seite1", controller.Gridpane1);
            writer.flush();
            assertEquals(List.of("Seite1;PAUSENSTRICH", "Seite1;D|NORMAL", "Seite1;E|NORMAL"),
                    data.toString().lines().toList());
        });
    }

    @Test
    void selectionMenuClosesOnOutsideClickAndPauseMenuOffersFreePlacement() throws Exception {
        onFx(() -> {
            Stage stage = new Stage();
            stage.setScene(root.getScene());
            stage.show();
            try {
                tap(KeyCode.D);
                call("selectNote", slot(controller.Gridpane1, "D|NORMAL"), controller.Gridpane1);
                call("showSelectionContextMenu", 100.0, 100.0);
                var menuField = Controller.class.getDeclaredField("activeContextMenu");
                menuField.setAccessible(true);
                ContextMenu menu = (ContextMenu) menuField.get(controller);
                assertTrue(menu.isShowing());
                mouseClick(root);
                assertFalse(menu.isShowing());

                StackPane selected = slot(controller.Gridpane1, "D|NORMAL");
                call("selectNote", selected, controller.Gridpane1);
                call("showSelectionContextMenu", 100.0, 100.0);
                ContextMenu escapeMenu = (ContextMenu) menuField.get(controller);
                assertTrue(escapeMenu.isShowing());
                Event.fireEvent(escapeMenu, new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                        KeyCode.ESCAPE, false, false, false, false));
                assertFalse(escapeMenu.isShowing());
                assertNull(selected.getEffect());

                controller.pauseStrokeButton.fire();
                Line line = (Line) ((Pane) root.lookup("#pauseOverlay")).getChildren().get(0);
                mouseClick(line, MouseButton.SECONDARY);
                ContextMenu pauseMenu = (ContextMenu) menuField.get(controller);
                assertEquals("Pausenstrich frei platzieren", pauseMenu.getItems().get(0).getText());
                pauseMenu.getItems().get(0).fire();
                var markersField = Controller.class.getDeclaredField("pauseMarkers");
                markersField.setAccessible(true);
                Object marker = ((List<?>) markersField.get(controller)).get(0);
                var freeField = marker.getClass().getDeclaredField("free");
                freeField.setAccessible(true);
                assertTrue(freeField.getBoolean(marker));
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void typingAndDeletionOnlyAffectTheActivePage() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            controller.rightPageButton.fire();
            tap(KeyCode.E);
            tap(KeyCode.DELETE);
            assertTrue(tokens(controller.Gridpane2).isEmpty());
            assertEquals(List.of("D|NORMAL"), tokens(controller.Gridpane1));
            tap(KeyCode.F);
            controller.leftPageButton.fire();
            tap(KeyCode.G);
            assertPosition(slot(controller.Gridpane1, "G|NORMAL"), 1, 1);
            assertPosition(slot(controller.Gridpane2, "F|NORMAL"), 0, 1);
        });
    }

    @Test
    void deletionOnAnEmptyPageKeepsTheFirstRowAndCrossesRowBoundaries() throws Exception {
        onFx(() -> {
            tap(KeyCode.BACK_SPACE);
            tap(KeyCode.DELETE);
            for (int i = 0; i < 41; i++) tap(KeyCode.D);
            tap(KeyCode.E);
            assertPosition(slot(controller.Gridpane1, "E|NORMAL"), 0, 18);
            tap(KeyCode.BACK_SPACE);
            tap(KeyCode.DELETE);
            tap(KeyCode.F);
            assertPosition(slot(controller.Gridpane1, "F|NORMAL"), 40, 1);
        });
    }

    @Test
    void blankBlockClosesCurrentRowAndLeavesOneWholeRowEmpty() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            tap(KeyCode.ENTER);
            tap(KeyCode.E);
            assertEquals(List.of("D|NORMAL", "LEERBLOCK", "E|NORMAL"), tokens(controller.Gridpane1));
            assertPosition(slot(controller.Gridpane1, "E|NORMAL"), 0, 35);
            assertEquals(41, controller.Gridpane1.getChildren().stream()
                    .filter(node -> Integer.valueOf(18).equals(GridPane.getRowIndex(node))).count());
            root.layout();
            assertTrue(slot(controller.Gridpane1, "E|NORMAL").getBoundsInParent().getMinY()
                    > slot(controller.Gridpane1, "D|NORMAL").getBoundsInParent().getMinY() + 174);
        });
    }

    @Test
    void blankBlockAtRowStartSkipsExactlyOneRowAndCanBeUndone() throws Exception {
        onFx(() -> {
            controller.emptyBlockButton.fire();
            tap(KeyCode.E);
            assertPosition(slot(controller.Gridpane1, "E|NORMAL"), 0, 18);
            tap(KeyCode.BACK_SPACE);
            tap(KeyCode.BACK_SPACE);
            assertTrue(controller.Gridpane1.getChildren().isEmpty());
            tap(KeyCode.D);
            assertPosition(slot(controller.Gridpane1, "D|NORMAL"), 0, 1);
            tap(KeyCode.ENTER);
            tap(KeyCode.DELETE);
            tap(KeyCode.F);
            assertPosition(slot(controller.Gridpane1, "F|NORMAL"), 1, 1);
        });
    }

    @Test
    void blankBlocksSurviveSerializationAndAppendingOnBothPages() throws Exception {
        onFx(() -> {
            for (GridPane grid : List.of(controller.Gridpane1, controller.Gridpane2)) {
                call("selectPage", grid);
                tap(KeyCode.D);
                tap(KeyCode.ENTER);
                tap(KeyCode.E);
                StringWriter data = new StringWriter();
                BufferedWriter writer = new BufferedWriter(data);
                call("writeGridTokens", writer, "Seite1", grid);
                writer.flush();
                assertEquals(List.of("Seite1;D|NORMAL", "Seite1;LEERBLOCK", "Seite1;E|NORMAL"), data.toString().lines().toList());
                for (String line : data.toString().lines().toList()) {
                    call("appendSerializedToken", line.split(";", 2)[1]);
                }
                assertEquals(List.of("D|NORMAL", "LEERBLOCK", "E|NORMAL", "D|NORMAL", "LEERBLOCK", "E|NORMAL"), tokens(grid));
                assertPosition(grid.getChildren().stream().filter(node -> node instanceof StackPane && "E|NORMAL".equals(node.getUserData()))
                        .reduce((first, second) -> second).orElseThrow(), 0, 69);
            }
        });
    }

    @Test
    void deletingEarlierNotesStillPreservesAWholeBlankBlock() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            tap(KeyCode.ENTER);
            tap(KeyCode.E);
            call("selectNote", slot(controller.Gridpane1, "D|NORMAL"), controller.Gridpane1);
            call("deleteSelectedNotesAndCompact");
            assertEquals(List.of("LEERBLOCK", "E|NORMAL"), tokens(controller.Gridpane1));
            assertPosition(slot(controller.Gridpane1, "E|NORMAL"), 0, 18);
            assertEquals(1, ((Pane) root.lookup("#emptyBlockOverlay")).getChildren().size());
        });
    }

    @Test
    void clickedBlankBlocksCanBeDeletedBetweenNotesOnEitherPageAndRestored() throws Exception {
        onFx(() -> {
            Pane guides = (Pane) root.lookup("#emptyBlockOverlay");
            for (KeyCode key : List.of(KeyCode.BACK_SPACE, KeyCode.DELETE)) {
                for (GridPane grid : List.of(controller.Gridpane1, controller.Gridpane2)) {
                    call("clearAllPagesBeforeOverwrite");
                    call("selectPage", grid);
                    tap(KeyCode.D);
                    for (int i = 0; i < 3; i++) tap(KeyCode.ENTER);
                    tap(KeyCode.E);
                    GridPane otherGrid = grid == controller.Gridpane1 ? controller.Gridpane2 : controller.Gridpane1;
                    call("selectPage", otherGrid);
                    tap(KeyCode.F);

                    Node middleGuide = guides.getChildren().get(1);
                    assertFalse(middleGuide.isMouseTransparent());
                    mouseClick(middleGuide);
                    assertNotNull(middleGuide.getEffect());
                    tap(key);
                    assertEquals(List.of("D|NORMAL", "LEERBLOCK", "LEERBLOCK", "E|NORMAL"), tokens(grid));
                    assertPosition(slot(grid, "E|NORMAL"), 0, 52);
                    assertEquals(List.of("F|NORMAL"), tokens(otherGrid));
                    assertEquals(2, guides.getChildren().size());

                    tap(KeyCode.Z, false, true, false);
                    assertEquals(List.of("D|NORMAL", "LEERBLOCK", "LEERBLOCK", "LEERBLOCK", "E|NORMAL"), tokens(grid));
                    assertPosition(slot(grid, "E|NORMAL"), 0, 69);
                    tap(KeyCode.Z, true, true, false);
                    assertEquals(2, guides.getChildren().size());

                    mouseClick(guides.getChildren().get(0));
                    tap(key);
                    mouseClick(guides.getChildren().get(0));
                    tap(key);
                    assertEquals(List.of("D|NORMAL", "E|NORMAL"), tokens(grid));
                    assertPosition(slot(grid, "E|NORMAL"), 1, 1);
                    assertEquals(List.of("F|NORMAL"), tokens(otherGrid));
                    assertTrue(guides.getChildren().isEmpty());
                    call("selectPage", grid);
                    tap(KeyCode.G);
                    assertPosition(slot(grid, "G|NORMAL"), 2, 1);
                }
            }
        });
    }

    @Test
    void selectionRectangleCanDeleteTwoOrThreeBlankBlocksTogether() throws Exception {
        onFx(() -> {
            Pane guides = (Pane) root.lookup("#emptyBlockOverlay");
            Pane page = (Pane) root.lookup("#pageCanvas");
            for (int count : List.of(2, 3)) {
                call("clearAllPagesBeforeOverwrite");
                call("selectPage", controller.Gridpane1);
                for (int i = 0; i < count; i++) tap(KeyCode.ENTER);
                tap(KeyCode.E);
                root.layout();
                Node firstGuide = guides.getChildren().get(0);
                Node lastGuide = guides.getChildren().get(count - 1);
                Bounds first = page.sceneToLocal(firstGuide.localToScene(firstGuide.getBoundsInLocal()));
                Bounds last = page.sceneToLocal(lastGuide.localToScene(lastGuide.getBoundsInLocal()));
                call("selectNotesInRectangle", new BoundingBox(first.getMinX() - 1, first.getMinY() - 1,
                        first.getWidth() + 2, last.getMaxY() - first.getMinY() + 2));
                assertTrue(guides.getChildren().stream().allMatch(guide -> guide.getEffect() != null));
                tap(count == 2 ? KeyCode.BACK_SPACE : KeyCode.DELETE);
                assertEquals(List.of("E|NORMAL"), tokens(controller.Gridpane1));
                assertPosition(slot(controller.Gridpane1, "E|NORMAL"), 0, 1);
                assertTrue(guides.getChildren().isEmpty());
                tap(KeyCode.Z, false, true, false);
                assertEquals(count, guides.getChildren().size());
                assertPosition(slot(controller.Gridpane1, "E|NORMAL"), 0, 1 + count * 17);
            }
        });
    }

    @Test
    void blankBlockSelectionCanBeClearedOrReplacedByANoteSelection() throws Exception {
        onFx(() -> {
            tap(KeyCode.ENTER);
            tap(KeyCode.D);
            tap(KeyCode.E);
            Pane guides = (Pane) root.lookup("#emptyBlockOverlay");
            Node guide = guides.getChildren().get(0);
            mouseClick(guide);
            mouseClick(guide);
            assertNull(guide.getEffect());
            mouseClick(guide);
            tap(KeyCode.ESCAPE);
            assertNull(guide.getEffect());
            mouseClick(guide);
            mouseClick(root);
            assertNull(guide.getEffect());
            mouseClick(guide);
            mouseClick(slot(controller.Gridpane1, "D|NORMAL"));
            assertNull(guide.getEffect());
            tap(KeyCode.DELETE);
            assertEquals(List.of("LEERBLOCK", "E|NORMAL"), tokens(controller.Gridpane1));
        });
    }

    @Test
    void deletingBlankBlockKeepsFollowingNotesPausesRepeatMarkersAndSlurs() throws Exception {
        onFx(() -> {
            tap(KeyCode.ENTER);
            call("appendSerializedToken", "PAUSENSTRICH");
            tap(KeyCode.D);
            tap(KeyCode.E);
            call("appendSerializedToken", "WIEDERHOLUNG|EINZELSTRICH");
            call("setSelectedNotes", List.of(slot(controller.Gridpane1, "D|NORMAL"),
                    slot(controller.Gridpane1, "E|NORMAL")));
            call("handleAddSlurAction", (Object) null);

            Pane guides = (Pane) root.lookup("#emptyBlockOverlay");
            mouseClick(guides.getChildren().get(0));
            tap(KeyCode.DELETE);

            assertEquals(List.of("D|NORMAL", "E|NORMAL", "WIEDERHOLUNG|EINZELSTRICH"), tokens(controller.Gridpane1));
            assertEquals(1, ((Pane) root.lookup("#pauseOverlay")).getChildren().size());
            assertEquals(1, ((Pane) root.lookup("#annotationOverlay")).getChildren().stream()
                    .filter(Path.class::isInstance).count());
            StringWriter data = new StringWriter();
            BufferedWriter writer = new BufferedWriter(data);
            call("writeGridTokens", writer, "Seite1", controller.Gridpane1);
            call("writeAnnotations", writer, "Seite1", controller.Gridpane1);
            writer.flush();
            assertEquals(List.of("Seite1;PAUSENSTRICH", "Seite1;D|NORMAL", "Seite1;E|NORMAL",
                    "Seite1;WIEDERHOLUNG|EINZELSTRICH", "Seite1;BOGEN|0,1;1,1"), data.toString().lines().toList());
        });
    }

    @Test
    void blankBlockDefaultsTo41SlotsCanBeResizedAndKeepsSizeWhenSavedAndLoaded() throws Exception {
        onFx(() -> {
            tap(KeyCode.ENTER);
            Pane guides = (Pane) root.lookup("#emptyBlockOverlay");
            Node guide = guides.getChildren().get(0);
            StackPane owner = (StackPane) guide.getProperties().get("emptyBlockOwner");
            assertEquals(41, controller.Gridpane1.getChildren().stream()
                    .filter(node -> node instanceof StackPane
                            && node.getProperties().get("emptyBlockOwner") == owner).count());

            call("resizeEmptyBlock", owner, 7);
            tap(KeyCode.D);
            assertPosition(slot(controller.Gridpane1, "D|NORMAL"), 7, 1);
            StringWriter data = new StringWriter();
            BufferedWriter writer = new BufferedWriter(data);
            call("writeGridTokens", writer, "Seite1", controller.Gridpane1);
            writer.flush();
            assertTrue(data.toString().lines().anyMatch(line -> line.equals("Seite1;LEERBLOCK|SIZE|7")));

            call("clearAllPagesBeforeOverwrite");
            call("appendSerializedToken", "LEERBLOCK|SIZE|7");
            tap(KeyCode.E);
            assertPosition(slot(controller.Gridpane1, "E|NORMAL"), 7, 1);
        });
    }

    @Test
    void blankBlockCanBeMovedAsAWholeElementAndSnapsBeforeANote() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            tap(KeyCode.E);
            controller.emptyBlockButton.fire();
            StackPane owner = (StackPane) ((Pane) root.lookup("#emptyBlockOverlay")).getChildren().get(0)
                    .getProperties().get("emptyBlockOwner");
            StackPane firstNote = slot(controller.Gridpane1, "D|NORMAL");
            Bounds target = firstNote.localToScene(firstNote.getBoundsInLocal());
            assertTrue((Boolean) call("moveNoteTo", controller.Gridpane1,
                    GridPane.getColumnIndex(owner), GridPane.getRowIndex(owner),
                    target.getMinX() - 10, target.getMinY() + target.getHeight() / 2));
            assertEquals(List.of("LEERBLOCK", "D|NORMAL", "E|NORMAL"), tokens(controller.Gridpane1));
            tap(KeyCode.DELETE);
            assertEquals(List.of("D|NORMAL", "E|NORMAL"), tokens(controller.Gridpane1));
        });
    }

    @Test
    void resizedBlankBlockKeepsItsGuideWidthWhenItCrossesARow() throws Exception {
        onFx(() -> {
            for (int i = 0; i < 12; i++) tap(KeyCode.D);
            controller.emptyBlockButton.fire();
            controller.emptyBlockButton.fire();
            Pane guides = (Pane) root.lookup("#emptyBlockOverlay");
            StackPane owner = (StackPane) guides.getChildren().get(0).getProperties().get("emptyBlockOwner");
            call("resizeEmptyBlock", owner, 40);
            guides = (Pane) root.lookup("#emptyBlockOverlay");
            Label resizedGuide = (Label) guides.getChildren().stream()
                    .filter(node -> ((Label) node).getText().equals("40 Plätze"))
                    .findFirst().orElseThrow();
            StackPane resizedOwner = (StackPane) resizedGuide.getProperties().get("emptyBlockOwner");
            assertEquals(40, resizedOwner.getProperties().get("emptyBlockSize"));
            assertTrue(resizedGuide.getWidth() > 500,
                    "the guide must show the complete 40-place block, not only the first row remainder");
            double width40 = resizedGuide.getWidth();
            call("resizeEmptyBlock", resizedOwner, 39);
            Label smallerGuide = (Label) ((Pane) root.lookup("#emptyBlockOverlay")).getChildren().stream()
                    .filter(node -> ((Label) node).getText().equals("39 Plätze"))
                    .findFirst().orElseThrow();
            assertTrue(smallerGuide.getWidth() < width40,
                    "the guide must shrink when the block is reduced further");
        });
    }

    @Test
    void emptyBlockGuidesUseActualGridWidthAfterFollowingNotes() throws Exception {
        onFx(() -> {
            controller.emptyBlockButton.fire();
            controller.emptyBlockButton.fire();
            controller.emptyBlockButton.fire();
            Pane guides = (Pane) root.lookup("#emptyBlockOverlay");
            Label second = (Label) guides.getChildren().get(1);
            StackPane secondOwner = (StackPane) second.getProperties().get("emptyBlockOwner");
            call("resizeEmptyBlock", secondOwner, 37);
            guides = (Pane) root.lookup("#emptyBlockOverlay");
            Label third = (Label) guides.getChildren().get(2);
            StackPane thirdOwner = (StackPane) third.getProperties().get("emptyBlockOwner");
            call("resizeEmptyBlock", thirdOwner, 38);
            tap(KeyCode.D);
            guides = (Pane) root.lookup("#emptyBlockOverlay");
            Label firstGuide = (Label) guides.getChildren().get(0);
            Label secondGuide = (Label) guides.getChildren().get(1);
            Label thirdGuide = (Label) guides.getChildren().get(2);
            assertEquals(609.0, firstGuide.getWidth(), 0.01);
            assertEquals(549.0, secondGuide.getWidth(), 0.01);
            assertEquals(564.0, thirdGuide.getWidth(), 0.01);
            assertPosition(slot(controller.Gridpane1, "D|NORMAL"), 38, 35);
        });
    }

    @Test
    void emptyBlockPlusAndMinusButtonsChangeSize() throws Exception {
        onFx(() -> {
            controller.emptyBlockButton.fire();
            Label guide = (Label) ((Pane) root.lookup("#emptyBlockOverlay")).getChildren().get(0);
            StackPane owner = (StackPane) guide.getProperties().get("emptyBlockOwner");
            call("resizeEmptyBlock", owner, 40);
            guide = (Label) ((Pane) root.lookup("#emptyBlockOverlay")).getChildren().get(0);
            HBox controls = (HBox) guide.getGraphic();
            Button plus = (Button) controls.getChildren().get(1);
            mouseClick(plus);
            Label after = (Label) ((Pane) root.lookup("#emptyBlockOverlay")).getChildren().get(0);
            assertEquals(41, ((StackPane) after.getProperties().get("emptyBlockOwner"))
                    .getProperties().get("emptyBlockSize"));
            assertTrue(after.getTooltip().getText().contains("nicht gedruckt"));
            Button minus = (Button) ((HBox) after.getGraphic()).getChildren().get(0);
            mouseClick(minus);
            after = (Label) ((Pane) root.lookup("#emptyBlockOverlay")).getChildren().get(0);
            assertEquals(40, ((StackPane) after.getProperties().get("emptyBlockOwner"))
                    .getProperties().get("emptyBlockSize"));
        });
    }

    @Test
    void printOptionsPreserveBlankBlocksAndDoNotChangeTheDocument() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            tap(KeyCode.ENTER);
            tap(KeyCode.E);
            for (GridPane grid : List.of(controller.Gridpane1, controller.Gridpane2)) {
                List<Node> original = new ArrayList<>(grid.getChildren());
                List<?> unchanged = (List<?>) call("prepareGridForPrint", grid, false);
                assertTrue(unchanged.isEmpty());
                assertEquals(original, grid.getChildren());
                List<?> filled = (List<?>) call("prepareGridForPrint", grid, true);
                int expectedSlots = grid == controller.Gridpane1 ? 287 - 1 - 40 - 41 - 1 : 287;
                assertEquals(expectedSlots * 7, filled.size());
                if (grid == controller.Gridpane1) {
                    assertTrue(filled.stream().map(node -> (Node) node)
                            .allMatch(node -> GridPane.getRowIndex(node) >= 35));
                }
                grid.getChildren().removeAll(filled);
                assertEquals(original, grid.getChildren());
            }
            tap(KeyCode.F);
            assertPosition(slot(controller.Gridpane1, "F|NORMAL"), 1, 35);
        });
    }

    @Test
    void fullPageRejectsExtraNotesAndBlocksWithoutMovingCursor() throws Exception {
        onFx(() -> {
            for (int i = 0; i < 247; i++) tap(KeyCode.D);
            tap(KeyCode.ENTER);
            assertEquals(247, tokens(controller.Gridpane1).size());
            for (int i = 0; i < 40; i++) tap(KeyCode.D);
            tap(KeyCode.E);
            assertEquals(287, tokens(controller.Gridpane1).size());
            tap(KeyCode.BACK_SPACE);
            tap(KeyCode.F);
            assertPosition(slot(controller.Gridpane1, "F|NORMAL"), 40, 103);
        });
    }

    private void tap(KeyCode code) {
        tap(code, false, false, false);
    }

    @Test
    void deleteButtonsAreGoneWhileKeyboardDeletionRemainsAvailable() throws Exception {
        onFx(() -> {
            assertNull(root.lookup("#deleteLastNoteButton"));
            assertNull(root.lookup("#deleteAllNotesButton"));
            Pane guides = (Pane) root.lookup("#emptyBlockOverlay");
            assertFalse(guides.isMouseTransparent());
            assertFalse(guides.isPickOnBounds());
            tap(KeyCode.D);
            tap(KeyCode.BACK_SPACE);
            assertTrue(tokens(controller.Gridpane1).isEmpty());
        });
    }

    @Test
    void pageButtonsShowSelectionWithoutSeparateIndicator() throws Exception {
        onFx(() -> {
            assertNull(root.lookup("#pageIndicator"));
            var activePage = PseudoClass.getPseudoClass("active-page");
            assertTrue(controller.leftPageButton.getPseudoClassStates().contains(activePage));
            controller.rightPageButton.fire();
            assertTrue(controller.rightPageButton.getPseudoClassStates().contains(activePage));
            assertFalse(controller.leftPageButton.getPseudoClassStates().contains(activePage));
        });
    }

    @Test
    void activePageIndicatorFollowsSelectedPageAndIsHiddenForPrinting() throws Exception {
        onFx(() -> {
            Rectangle indicator = (Rectangle) root.lookup("#activePageIndicator");
            StackPane pageCanvas = (StackPane) root.lookup("#pageCanvas");

            assertTrue(indicator.isVisible());
            assertEquals(10.0, indicator.getX(), 0.01);
            assertEquals(630.0, indicator.getWidth(), 0.01);

            controller.rightPageButton.fire();
            assertTrue(indicator.isVisible());
            assertEquals(650.0, indicator.getX(), 0.01);

            WritableImage editor = pageCanvas.snapshot(null, null);
            WritableImage printed = (WritableImage) call("snapshotPageForPrint");
            assertTrue(indicator.isVisible());
            assertNotEquals(editor.getPixelReader().getColor(650, 100),
                    printed.getPixelReader().getColor(650, 100));
        });
    }

    @Test
    void formerVariableBlankTokenLoadsAsFixedBlankBlock() throws Exception {
        onFx(() -> {
            call("appendSerializedToken", "LEERBLOCK|5");
            tap(KeyCode.E);
            assertEquals(List.of("LEERBLOCK", "E|NORMAL"), tokens(controller.Gridpane1));
            assertPosition(slot(controller.Gridpane1, "E|NORMAL"), 0, 18);
        });
    }

    @Test
    void emptyBlockGuideAppearsOnBothPagesButNotInPrintSnapshot() throws Exception {
        onFx(() -> {
            Pane guides = (Pane) root.lookup("#emptyBlockOverlay");
            StackPane pageCanvas = (StackPane) root.lookup("#pageCanvas");

            tap(KeyCode.D);
            tap(KeyCode.ENTER);
            tap(KeyCode.E);
            controller.rightPageButton.fire();
            tap(KeyCode.ENTER);
            root.layout();

            assertEquals(2, guides.getChildren().size());
            Label leftGuide = (Label) guides.getChildren().get(0);
            Label rightGuide = (Label) guides.getChildren().get(1);
            assertTrue(leftGuide.getText().contains("LEERER NOTENBLOCK"));
            assertTrue(leftGuide.getText().contains("NICHT GEDRUCKT"));
            assertEquals(controller.Gridpane1.getLayoutX(), leftGuide.getLayoutX(), 0.01);
            assertEquals(controller.Gridpane2.getLayoutX(), rightGuide.getLayoutX(), 0.01);
            assertTrue(leftGuide.getLayoutY() > rightGuide.getLayoutY());

            WritableImage editor = pageCanvas.snapshot(null, null);
            WritableImage printed = (WritableImage) call("snapshotPageForPrint");
            assertTrue(guides.isVisible());
            int x = (int) leftGuide.getLayoutX() + 8;
            int y = (int) leftGuide.getLayoutY() + 8;
            assertNotEquals(editor.getPixelReader().getColor(x, y),
                    printed.getPixelReader().getColor(x, y));

            tap(KeyCode.BACK_SPACE);
            assertEquals(1, guides.getChildren().size());
            controller.leftPageButton.fire();
            tap(KeyCode.BACK_SPACE);
            tap(KeyCode.BACK_SPACE);
            assertTrue(guides.getChildren().isEmpty());
        });
    }

    @Test
    void lastRowCanBeLeftEmptyAndUndone() throws Exception {
        onFx(() -> {
            for (int i = 0; i < 246; i++) tap(KeyCode.D);
            tap(KeyCode.ENTER);
            assertEquals(247, tokens(controller.Gridpane1).size());
            assertPosition(slot(controller.Gridpane1, "LEERBLOCK"), 0, 103);
            assertEquals(41, controller.Gridpane1.getChildren().stream()
                    .filter(node -> Integer.valueOf(103).equals(GridPane.getRowIndex(node))).count());
            assertEquals(1, ((Pane) root.lookup("#emptyBlockOverlay")).getChildren().size());
            tap(KeyCode.E);
            assertEquals(247, tokens(controller.Gridpane1).size());
            tap(KeyCode.Z, false, true, false);
            assertEquals(246, tokens(controller.Gridpane1).size());
            tap(KeyCode.E);
            assertPosition(slot(controller.Gridpane1, "E|NORMAL"), 0, 103);
        });
    }

    @Test
    void blockCanFillLastRowAfterPartlyWrittenPreviousRow() throws Exception {
        onFx(() -> {
            for (int i = 0; i < 206; i++) tap(KeyCode.D);
            tap(KeyCode.ENTER);
            assertPosition(slot(controller.Gridpane1, "LEERBLOCK"), 1, 86);
            assertEquals(41, controller.Gridpane1.getChildren().stream()
                    .filter(node -> Integer.valueOf(103).equals(GridPane.getRowIndex(node))).count());
            assertEquals(1, ((Pane) root.lookup("#emptyBlockOverlay")).getChildren().size());
        });
    }

    @Test
    void undoRedoShortcutsAndButtonsRestoreNotesAndInvalidateRedoAfterNewEdit() throws Exception {
        onFx(() -> {
            var undo = (javafx.scene.control.Button) root.lookup("#undoButton");
            var redo = (javafx.scene.control.Button) root.lookup("#redoButton");
            assertTrue(undo.isDisabled());
            assertTrue(redo.isDisabled());

            tap(KeyCode.D);
            tap(KeyCode.E);
            assertFalse(undo.isDisabled());
            tap(KeyCode.Z, false, true, false);
            assertEquals(List.of("D|NORMAL"), tokens(controller.Gridpane1));
            assertFalse(redo.isDisabled());
            tap(KeyCode.Z, true, true, false);
            assertEquals(List.of("D|NORMAL", "E|NORMAL"), tokens(controller.Gridpane1));

            mouseClick(slot(controller.Gridpane1, "D|NORMAL"));
            mouseClick(controller.F);
            assertPosition(slot(controller.Gridpane1, "F|NORMAL"), 0, 1);
            assertPosition(slot(controller.Gridpane1, "E|NORMAL"), 1, 1);
            undo.fire();
            assertEquals(List.of("D|NORMAL", "E|NORMAL"), tokens(controller.Gridpane1));
            redo.fire();
            assertPosition(slot(controller.Gridpane1, "F|NORMAL"), 0, 1);
            assertPosition(slot(controller.Gridpane1, "E|NORMAL"), 1, 1);

            undo.fire();
            tap(KeyCode.G);
            assertEquals(List.of("D|NORMAL", "E|NORMAL", "G|NORMAL"), tokens(controller.Gridpane1));
            assertTrue(redo.isDisabled());
        });
    }

    @Test
    void undoRedoRestoresBlankBlockPauseRepeatAndFreeText() throws Exception {
        onFx(() -> {
            Pane guides = (Pane) root.lookup("#emptyBlockOverlay");
            Pane pauses = (Pane) root.lookup("#pauseOverlay");
            Pane annotations = (Pane) root.lookup("#annotationOverlay");
            controller.emptyBlockButton.fire();
            controller.pauseStrokeButton.fire();
            call("appendSerializedToken", "WIEDERHOLUNG|EINZELSTRICH");
            ((TextField) root.lookup("#freeTextInput")).setText("Marsch");
            controller.addFreeTextButton.fire();

            assertEquals(1, annotations.getChildren().stream().filter(Text.class::isInstance).count());
            call("handleUndoAction", (Object) null);
            assertTrue(annotations.getChildren().stream().noneMatch(Text.class::isInstance));
            call("handleUndoAction", (Object) null);
            assertEquals(List.of("LEERBLOCK"), tokens(controller.Gridpane1));
            call("handleUndoAction", (Object) null);
            assertTrue(pauses.getChildren().isEmpty());
            call("handleUndoAction", (Object) null);
            assertTrue(tokens(controller.Gridpane1).isEmpty());
            assertTrue(guides.getChildren().isEmpty());

            for (int i = 0; i < 4; i++) call("handleRedoAction", (Object) null);
            assertEquals(List.of("LEERBLOCK", "WIEDERHOLUNG|EINZELSTRICH"), tokens(controller.Gridpane1));
            assertEquals(1, pauses.getChildren().size());
            assertEquals(1, guides.getChildren().size());
            assertEquals(1, annotations.getChildren().stream().filter(Text.class::isInstance).count());
        });
    }

    @Test
    void undoButtonRestoresPageHeadingText() throws Exception {
        onFx(() -> {
            TextField heading = (TextField) root.lookup("#leftMarchText");
            heading.setText("Marsch A");
            ((javafx.scene.control.Button) root.lookup("#undoButton")).fire();
            assertEquals("", heading.getText());
            ((javafx.scene.control.Button) root.lookup("#redoButton")).fire();
            assertEquals("Marsch A", heading.getText());
        });
    }

    @Test
    void pageHeadingFontSizesCanBeChangedUndoneAndSaved() throws Exception {
        onFx(() -> {
            String[] ids = {"leftCircleText", "leftMarchText", "rightCircleText", "rightMarchText"};
            int[] defaults = {18, 22, 18, 22};
            for (int i = 0; i < ids.length; i++) {
                TextField field = (TextField) root.lookup("#" + ids[i]);
                assertNotNull(field.getContextMenu());
                Menu sizeMenu = (Menu) field.getContextMenu().getItems().getFirst();
                assertEquals("Schriftgröße", sizeMenu.getText());
                sizeMenu.getItems().stream()
                        .filter(item -> Integer.valueOf(30).equals(item.getUserData()))
                        .findFirst().orElseThrow().fire();
                assertTrue(field.getStyle().contains("-fx-font-size: 30px"));
                assertTrue(field.getPrefHeight() >= 53);
                call("handleUndoAction", (Object) null);
                assertTrue(field.getStyle().contains("-fx-font-size: " + defaults[i] + "px"));
                call("handleRedoAction", (Object) null);
                assertTrue(field.getStyle().contains("-fx-font-size: 30px"));
            }

            StringWriter output = new StringWriter();
            BufferedWriter writer = new BufferedWriter(output);
            call("writePageHeadings", writer);
            writer.flush();
            assertTrue(output.toString().contains("Kreis1Groesse;30"));
            assertTrue(output.toString().contains("Marsch1Groesse;30"));
            assertTrue(output.toString().contains("Kreis2Groesse;30"));
            assertTrue(output.toString().contains("Marsch2Groesse;30"));

            call("clearPageTexts");
            assertTrue(((TextField) root.lookup("#leftMarchText")).getStyle().contains("22px"));
            for (String line : output.toString().lines().toList()) {
                int separator = line.indexOf(';');
                assertTrue((Boolean) call("restorePageText", line.substring(0, separator), line.substring(separator + 1)));
            }
            for (String id : ids) {
                assertTrue(((TextField) root.lookup("#" + id)).getStyle().contains("30px"));
            }
            call("clearPageTexts");
            call("restorePageText", "Marsch1", "TWFyc2NoIEE=");
            assertEquals("Marsch A", ((TextField) root.lookup("#leftMarchText")).getText());
            assertTrue(((TextField) root.lookup("#leftMarchText")).getStyle().contains("22px"));
        });
    }

    @Test
    void undoBackToSavedStateClearsUnsavedChangesFlag() throws Exception {
        onFx(() -> {
            var dirtyField = Controller.class.getDeclaredField("documentDirty");
            dirtyField.setAccessible(true);
            tap(KeyCode.D);
            assertTrue(dirtyField.getBoolean(controller));
            tap(KeyCode.Z, false, true, false);
            assertFalse(dirtyField.getBoolean(controller));
            tap(KeyCode.Z, true, true, false);
            assertTrue(dirtyField.getBoolean(controller));
        });
    }

    @Test
    void undoRedoKeepsBothPagesAndRestoresSlurAfterDeletingSelectedNote() throws Exception {
        onFx(() -> {
            Pane annotations = (Pane) root.lookup("#annotationOverlay");
            tap(KeyCode.D);
            tap(KeyCode.E);
            call("setSelectedNotes", List.of(slot(controller.Gridpane1, "D|NORMAL"),
                    slot(controller.Gridpane1, "E|NORMAL")));
            call("handleAddSlurAction", (Object) null);
            assertEquals(1, annotations.getChildren().stream().filter(Path.class::isInstance).count());

            controller.rightPageButton.fire();
            tap(KeyCode.G);
            controller.leftPageButton.fire();
            call("selectNote", slot(controller.Gridpane1, "D|NORMAL"), controller.Gridpane1);
            tap(KeyCode.DELETE);
            assertEquals(List.of("E|NORMAL"), tokens(controller.Gridpane1));
            assertTrue(annotations.getChildren().stream().noneMatch(Path.class::isInstance));

            tap(KeyCode.Z, false, true, false);
            assertEquals(List.of("D|NORMAL", "E|NORMAL"), tokens(controller.Gridpane1));
            assertEquals(List.of("G|NORMAL"), tokens(controller.Gridpane2));
            assertEquals(1, annotations.getChildren().stream().filter(Path.class::isInstance).count());
            tap(KeyCode.Z, true, true, false);
            assertEquals(List.of("E|NORMAL"), tokens(controller.Gridpane1));
            assertTrue(annotations.getChildren().stream().noneMatch(Path.class::isInstance));
        });
    }

    @Test
    void clickingNoteButtonReplacesSelectedMiddleNoteAndKeepsAppendPosition() throws Exception {
        onFx(() -> {
            for (GridPane grid : List.of(controller.Gridpane1, controller.Gridpane2)) {
                call("selectPage", grid);
                tap(KeyCode.D);
                tap(KeyCode.E);
                tap(KeyCode.F);
                StackPane middle = slot(grid, "E|NORMAL");
                mouseClick(middle);
                assertNotNull(middle.getEffect());
                Node buttonTarget = controller.G.getGraphic() == null ? controller.G : controller.G.getGraphic();
                mouseClick(buttonTarget);
                assertEquals(3, tokens(grid).size());
                assertFalse(tokens(grid).contains("E|NORMAL"));
                assertPosition(slot(grid, "D|NORMAL"), 0, 1);
                assertPosition(slot(grid, "G|NORMAL"), 1, 1);
                assertPosition(slot(grid, "F|NORMAL"), 2, 1);
                mouseClick(controller.A);
                assertEquals(4, tokens(grid).size());
                assertPosition(slot(grid, "A|NORMAL"), 3, 1);
            }
        });
    }

    @Test
    void droppedNoteInsertsAtPointerOnEitherPageAndSupportsUndo() throws Exception {
        onFx(() -> {
            TitledPane shortcuts = (TitledPane) root.lookup(".titled-pane");
            assertNotNull(shortcuts);
            assertFalse(shortcuts.isExpanded());
            for (GridPane grid : List.of(controller.Gridpane1, controller.Gridpane2)) {
                call("selectPage", grid);
                tap(KeyCode.D);
                tap(KeyCode.E);
                tap(KeyCode.F);
                root.layout();
                var bounds = slot(grid, "E|NORMAL").localToScene(
                        slot(grid, "E|NORMAL").getBoundsInLocal());
                assertTrue((Boolean) call("insertDroppedNote", grid, "G|OKTAV",
                        bounds.getMinX() + 1, bounds.getMinY() + bounds.getHeight() / 2));
                assertEquals(List.of("D|NORMAL", "G|OKTAV", "E|NORMAL", "F|NORMAL"), tokens(grid));
                assertPosition(slot(grid, "G|OKTAV"), 1, 1);
                tap(KeyCode.Z, false, true, false);
                assertEquals(List.of("D|NORMAL", "E|NORMAL", "F|NORMAL"), tokens(grid));
            }
        });
    }

    @Test
    void droppedNoteKeepsExistingSlurAttachedToOriginalNotes() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            tap(KeyCode.E);
            call("setSelectedNotes", List.of(slot(controller.Gridpane1, "D|NORMAL"),
                    slot(controller.Gridpane1, "E|NORMAL")));
            call("handleAddSlurAction", (Object) null);
            root.layout();
            var bounds = slot(controller.Gridpane1, "E|NORMAL").localToScene(
                    slot(controller.Gridpane1, "E|NORMAL").getBoundsInLocal());
            assertTrue((Boolean) call("insertDroppedNote", controller.Gridpane1, "F|NORMAL",
                    bounds.getMinX() + 1, bounds.getMinY() + bounds.getHeight() / 2));
            assertEquals(List.of("D|NORMAL", "F|NORMAL", "E|NORMAL"), tokens(controller.Gridpane1));
            Pane annotations = (Pane) root.lookup("#annotationOverlay");
            assertEquals(1, annotations.getChildren().stream().filter(Path.class::isInstance).count());
        });
    }

    @Test
    void selectedNoteCanBeMovedToAnotherSlot() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            tap(KeyCode.E);
            tap(KeyCode.F);
            call("selectNote", slot(controller.Gridpane1, "E|NORMAL"), controller.Gridpane1);
            root.layout();

            StackPane lastNote = slot(controller.Gridpane1, "F|NORMAL");
            Bounds bounds = lastNote.localToScene(lastNote.getBoundsInLocal());
            assertTrue((Boolean) call("moveNoteTo", controller.Gridpane1, 1, 1,
                    bounds.getMaxX() + 20, bounds.getMinY() + bounds.getHeight() / 2));

            assertEquals(List.of("D|NORMAL", "F|NORMAL", "E|NORMAL"), tokens(controller.Gridpane1));
            assertPosition(slot(controller.Gridpane1, "E|NORMAL"), 2, 1);
            assertNotNull(slot(controller.Gridpane1, "E|NORMAL").getEffect());
        });
    }

    @Test
    void selectedNotesCanBeMovedAsOneBlockToCursorPosition() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            tap(KeyCode.E);
            tap(KeyCode.F);
            tap(KeyCode.G);
            call("setSelectedNotes", List.of(
                    slot(controller.Gridpane1, "D|NORMAL"),
                    slot(controller.Gridpane1, "E|NORMAL")));
            root.layout();

            StackPane lastNote = slot(controller.Gridpane1, "G|NORMAL");
            Bounds bounds = lastNote.localToScene(lastNote.getBoundsInLocal());
            assertTrue((Boolean) call("moveSelectedNotesTo", controller.Gridpane1,
                    bounds.getMaxX() + 20, bounds.getMinY() + bounds.getHeight() / 2));

            assertEquals(List.of("F|NORMAL", "G|NORMAL", "D|NORMAL", "E|NORMAL"),
                    tokens(controller.Gridpane1));
            assertNotNull(slot(controller.Gridpane1, "D|NORMAL").getEffect());
            assertNotNull(slot(controller.Gridpane1, "E|NORMAL").getEffect());
        });
    }

    @Test
    void selectedNoteCanBeMovedToTheOtherPage() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            call("selectNote", slot(controller.Gridpane1, "D|NORMAL"), controller.Gridpane1);
            controller.rightPageButton.fire();
            tap(KeyCode.G);
            root.layout();

            StackPane target = slot(controller.Gridpane2, "G|NORMAL");
            Bounds bounds = target.localToScene(target.getBoundsInLocal());
            assertTrue((Boolean) call("moveNoteTo", controller.Gridpane1, 0, 1,
                    bounds.getMaxX() + 20, bounds.getMinY() + bounds.getHeight() / 2));

            assertTrue(tokens(controller.Gridpane1).isEmpty());
            assertEquals(List.of("G|NORMAL", "D|NORMAL"), tokens(controller.Gridpane2));
            assertNotNull(slot(controller.Gridpane2, "D|NORMAL").getEffect());
        });
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "noteswriter.desktopTests", matches = "true")
    void repeatCapCanBeDraggedWithoutSelectingItFirst() throws Exception {
        Stage[] window = new Stage[1];
        javafx.geometry.Point2D[] points = new javafx.geometry.Point2D[2];
        org.testfx.api.FxRobot robot = new org.testfx.api.FxRobot();
        try {
            onFx(() -> {
                tap(KeyCode.D);
                call("appendSerializedToken", "WIEDERHOLUNG|ANFANG");
                tap(KeyCode.E);
                window[0] = new Stage();
                window[0].setScene(root.getScene());
                window[0].show();
                window[0].toFront();
                root.applyCss();
                root.layout();
            });
            robot.sleep(500);
            onFx(() -> {
                StackPane marker = slot(controller.Gridpane1, "WIEDERHOLUNG|ANFANG");
                Pane cap = marker.getChildren().stream().filter(Pane.class::isInstance)
                        .map(Pane.class::cast).filter(pane -> pane.getChildren().stream()
                                .anyMatch(Line.class::isInstance)).findFirst().orElseThrow();
                Line line = (Line) cap.getChildren().getFirst();
                points[0] = line.localToScreen(line.getEndX() - 2, line.getEndY());
                StackPane target = slot(controller.Gridpane1, "E|NORMAL");
                Bounds bounds = target.localToScreen(target.getBoundsInLocal());
                points[1] = new javafx.geometry.Point2D(bounds.getMaxX() + 15,
                        bounds.getMinY() + bounds.getHeight() / 2);
                assertNull(marker.getEffect());
            });
            robot.drag(points[0], MouseButton.PRIMARY).dropTo(points[1]);
            org.testfx.util.WaitForAsyncUtils.waitForFxEvents();
            onFx(() -> {
                assertEquals(List.of("D|NORMAL", "E|NORMAL", "WIEDERHOLUNG|ANFANG"),
                        tokens(controller.Gridpane1));
                assertPosition(slot(controller.Gridpane1, "WIEDERHOLUNG|ANFANG"), 2, 1);
            });
        } finally {
            robot.release(MouseButton.PRIMARY);
            onFx(() -> { if (window[0] != null) window[0].close(); });
        }
    }

    @Test
    void allRepeatVariantsMoveAcrossPagesAndSupportUndoRedo() throws Exception {
        onFx(() -> {
            for (String art : List.of("EINZELSTRICH", "DOPPELSTRICH", "GESTRICHELT", "ANFANG", "MITTE", "ENDE")) {
                call("clearAllPagesBeforeOverwrite");
                tap(KeyCode.D);
                call("appendSerializedToken", "WIEDERHOLUNG|" + art);
                tap(KeyCode.E);
                controller.rightPageButton.fire();
                tap(KeyCode.F);
                tap(KeyCode.G);
                root.layout();
                Bounds target = slot(controller.Gridpane2, "G|NORMAL")
                        .localToScene(slot(controller.Gridpane2, "G|NORMAL").getBoundsInLocal());
                assertTrue((Boolean) call("moveNoteTo", controller.Gridpane1, 1, 1,
                        target.getMinX() + 1, target.getCenterY()));
                assertEquals(List.of("D|NORMAL", "E|NORMAL"), tokens(controller.Gridpane1));
                assertEquals(List.of("F|NORMAL", "WIEDERHOLUNG|" + art, "G|NORMAL"),
                        tokens(controller.Gridpane2));
                assertPosition(slot(controller.Gridpane2, "WIEDERHOLUNG|" + art), 1, 1);
                call("handleUndoAction", (Object) null);
                assertEquals(List.of("D|NORMAL", "WIEDERHOLUNG|" + art, "E|NORMAL"),
                        tokens(controller.Gridpane1));
                call("handleRedoAction", (Object) null);
                assertPosition(slot(controller.Gridpane2, "WIEDERHOLUNG|" + art), 1, 1);
                StringWriter data = new StringWriter();
                BufferedWriter writer = new BufferedWriter(data);
                call("writeGridTokens", writer, "Seite2", controller.Gridpane2);
                writer.flush();
                assertEquals(List.of("Seite2;F|NORMAL", "Seite2;WIEDERHOLUNG|" + art, "Seite2;G|NORMAL"),
                        data.toString().lines().toList());
            }
        });
    }

    @Test
    void multipleRepeatMarkersCanMoveTogetherWithNotes() throws Exception {
        onFx(() -> {
            call("appendSerializedToken", "WIEDERHOLUNG|ANFANG");
            tap(KeyCode.D);
            call("appendSerializedToken", "WIEDERHOLUNG|ENDE");
            tap(KeyCode.E);
            call("setSelectedNotes", List.of(slot(controller.Gridpane1, "WIEDERHOLUNG|ANFANG"),
                    slot(controller.Gridpane1, "D|NORMAL"), slot(controller.Gridpane1, "WIEDERHOLUNG|ENDE")));
            root.layout();
            Bounds target = slot(controller.Gridpane1, "E|NORMAL")
                    .localToScene(slot(controller.Gridpane1, "E|NORMAL").getBoundsInLocal());
            assertTrue((Boolean) call("moveSelectedNotesTo", controller.Gridpane1,
                    target.getMaxX() + 15, target.getCenterY()));
            assertEquals(List.of("E|NORMAL", "WIEDERHOLUNG|ANFANG", "D|NORMAL", "WIEDERHOLUNG|ENDE"),
                    tokens(controller.Gridpane1));
        });
    }

    @Test
    void droppedRepeatInsertsAtPointerAndKeepsSlurAttachedToItsNotes() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            tap(KeyCode.E);
            call("setSelectedNotes", List.of(slot(controller.Gridpane1, "D|NORMAL"),
                    slot(controller.Gridpane1, "E|NORMAL")));
            call("handleAddSlurAction", (Object) null);
            root.layout();
            Bounds target = slot(controller.Gridpane1, "D|NORMAL")
                    .localToScene(slot(controller.Gridpane1, "D|NORMAL").getBoundsInLocal());
            assertTrue((Boolean) call("insertDroppedToken", controller.Gridpane1, "WIEDERHOLUNG|ANFANG",
                    target.getMinX() + 1, target.getCenterY()));
            assertEquals(List.of("WIEDERHOLUNG|ANFANG", "D|NORMAL", "E|NORMAL"), tokens(controller.Gridpane1));
            StringWriter data = new StringWriter();
            BufferedWriter writer = new BufferedWriter(data);
            call("writeAnnotations", writer, "Seite1", controller.Gridpane1);
            writer.flush();
            assertEquals("Seite1;BOGEN|1,1;2,1", data.toString().strip());
        });
    }

    @Test
    void repeatFingeringCannotSelectTheRepeatAndItsBarsRemainSelectable() throws Exception {
        onFx(() -> {
            for (String art : List.of("ANFANG", "MITTE", "ENDE")) {
                call("clearAllPagesBeforeOverwrite");
                call("appendSerializedToken", "WIEDERHOLUNG|" + art);
                tap(KeyCode.E);
                root.layout();
                StackPane repeat = slot(controller.Gridpane1, "WIEDERHOLUNG|" + art);
                Pane fingering = repeat.getChildren().stream().filter(Pane.class::isInstance)
                        .map(Pane.class::cast)
                        .filter(pane -> pane.getChildren().stream().anyMatch(javafx.scene.shape.Ellipse.class::isInstance))
                        .findFirst().orElseThrow();
                assertTrue(fingering.isMouseTransparent(), "The decorative fingering must not intercept clicks");
                mouseClick(fingering.getChildren().getFirst());
                assertNull(repeat.getEffect());
                Line bar = repeat.getChildren().stream().filter(Line.class::isInstance)
                        .map(Line.class::cast).findFirst().orElseThrow();
                mouseClick(bar);
                assertNotNull(repeat.getEffect());
                StackPane note = slot(controller.Gridpane1, "E|NORMAL");
                mouseClick(note);
                assertNull(repeat.getEffect());
                assertNotNull(note.getEffect());
                var hole = note.getChildren().stream().filter(javafx.scene.shape.Ellipse.class::isInstance)
                        .map(javafx.scene.shape.Ellipse.class::cast).findFirst().orElseThrow();
                var center = hole.localToScene(hole.getCenterX(), hole.getCenterY());
                assertTrue((Boolean) call("noteFingeringContains", note, controller.Gridpane1,
                        center.getX(), center.getY()));
                var outside = note.localToScene(-3, 40);
                assertFalse((Boolean) call("noteFingeringContains", note, controller.Gridpane1,
                        outside.getX(), outside.getY()), "Selection frames must not enlarge the note hit area");
            }
        });
    }

    @Test
    void clickingNoteNextToRepeatSelectsOnlyTheNote() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            call("appendSerializedToken", "WIEDERHOLUNG|ANFANG");
            tap(KeyCode.E);
            root.layout();
            StackPane repeat = slot(controller.Gridpane1, "WIEDERHOLUNG|ANFANG");
            StackPane note = slot(controller.Gridpane1, "E|NORMAL");
            mouseClick(note);
            assertNotNull(note.getEffect());
            assertNull(repeat.getEffect());
        });
    }

    @Test
    void selectedRepeatMarkerCanBeMovedToAnotherSlot() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            call("appendSerializedToken", "WIEDERHOLUNG|EINZELSTRICH");
            tap(KeyCode.E);
            call("selectNote", slot(controller.Gridpane1, "WIEDERHOLUNG|EINZELSTRICH"), controller.Gridpane1);
            root.layout();

            StackPane lastNote = slot(controller.Gridpane1, "E|NORMAL");
            Bounds bounds = lastNote.localToScene(lastNote.getBoundsInLocal());
            assertTrue((Boolean) call("moveNoteTo", controller.Gridpane1, 1, 1,
                    bounds.getMaxX() + 20, bounds.getMinY() + bounds.getHeight() / 2));

            assertEquals(List.of("D|NORMAL", "E|NORMAL", "WIEDERHOLUNG|EINZELSTRICH"),
                    tokens(controller.Gridpane1));
            assertPosition(slot(controller.Gridpane1, "WIEDERHOLUNG|EINZELSTRICH"), 2, 1);
            assertNotNull(slot(controller.Gridpane1, "WIEDERHOLUNG|EINZELSTRICH").getEffect());
        });
    }

    @Test
    void rectangleEnclosingWholeRepeatSelectsItTogetherWithNotes() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            call("appendSerializedToken", "WIEDERHOLUNG|ANFANG");
            tap(KeyCode.E);
            root.layout();

            StackPane repeat = slot(controller.Gridpane1, "WIEDERHOLUNG|ANFANG");
            StackPane note = slot(controller.Gridpane1, "E|NORMAL");
            Line repeatBar = repeat.getChildren().stream()
                    .filter(Line.class::isInstance)
                    .map(Line.class::cast)
                    .findFirst().orElseThrow();
            Pane page = (Pane) root.lookup("#pageCanvas");
            Bounds noteBounds = page.sceneToLocal(note.localToScene(note.getBoundsInLocal()));
            Bounds barBounds = (Bounds) call("repeatMarkerLineBoundsInPage", repeat);
            double minX = Math.min(noteBounds.getMinX(), barBounds.getMinX()) - 2;
            double minY = Math.min(noteBounds.getMinY(), barBounds.getMinY()) - 2;
            double maxX = Math.max(noteBounds.getMaxX(), barBounds.getMaxX()) + 2;
            double maxY = Math.max(noteBounds.getMaxY(), barBounds.getMaxY()) + 2;

            call("selectNotesInRectangle", new BoundingBox(minX, minY,
                    maxX - minX, maxY - minY));
            assertNotNull(note.getEffect());
            assertNotNull(repeat.getEffect());

            mouseClick(repeatBar);
            assertNull(note.getEffect());
            assertNotNull(repeat.getEffect());
        });
    }

    @Test
    void rectangleOverFingeringsDoesNotSelectRepeatOverhang() throws Exception {
        onFx(() -> {
            for (String art : List.of("ANFANG", "MITTE", "ENDE")) {
                call("clearAllPagesBeforeOverwrite");
                if (!art.equals("ENDE")) {
                    call("appendSerializedToken", "WIEDERHOLUNG|" + art);
                }
                tap(KeyCode.D);
                tap(KeyCode.E);
                if (art.equals("ENDE")) {
                    call("appendSerializedToken", "WIEDERHOLUNG|" + art);
                }
                root.layout();
                StackPane first = slot(controller.Gridpane1, "D|NORMAL");
                StackPane last = slot(controller.Gridpane1, "E|NORMAL");
                StackPane repeat = slot(controller.Gridpane1, "WIEDERHOLUNG|" + art);
                Bounds firstBounds = (Bounds) call("noteBoundsInPage", first, controller.Gridpane1);
                Bounds lastBounds = (Bounds) call("noteBoundsInPage", last, controller.Gridpane1);
                call("selectNotesInRectangle", new BoundingBox(firstBounds.getMinX() - 1,
                        firstBounds.getMinY(), lastBounds.getMaxX() - firstBounds.getMinX() + 2,
                        Math.max(firstBounds.getHeight(), lastBounds.getHeight())));
                assertNotNull(first.getEffect());
                assertNotNull(last.getEffect());
                assertNull(repeat.getEffect(), art + " must not be selected through the fingerings below");
            }
        });
    }

    @Test
    void partiallyCoveredRepeatStrokesAreSelected() throws Exception {
        onFx(() -> {
            for (String art : List.of("ANFANG", "MITTE", "ENDE", "EINZELSTRICH", "DOPPELSTRICH", "GESTRICHELT")) {
                call("clearAllPagesBeforeOverwrite");
                call("appendSerializedToken", "WIEDERHOLUNG|" + art);
                root.layout();
                StackPane repeat = slot(controller.Gridpane1, "WIEDERHOLUNG|" + art);
                List<Node> lines = new ArrayList<>();
                call("collectRepeatLines", repeat, lines);
                assertFalse(lines.isEmpty(), art);
                Pane page = (Pane) root.lookup("#pageCanvas");
                for (Node line : lines) {
                    call("clearAllSelection");
                    Bounds bounds = page.sceneToLocal(line.localToScene(line.getBoundsInLocal()));
                    Bounds partial = new BoundingBox(bounds.getCenterX() - 1,
                            bounds.getCenterY() - 1, 2, 2);
                    assertFalse(partial.contains((Bounds) call("repeatMarkerLineBoundsInPage", repeat)));
                    call("selectNotesInRectangle", partial);
                    assertNotNull(repeat.getEffect(), art + " must allow partial stroke selection");
                }
            }
        });
    }

    @Test
    void selectionBoxesProvideFullDragAreaWithoutChangingLayout() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            tap(KeyCode.E);
            root.applyCss();
            root.layout();
            StackPane first = slot(controller.Gridpane1, "D|NORMAL");
            StackPane last = slot(controller.Gridpane1, "E|NORMAL");
            double firstX = first.getLayoutX(), lastX = last.getLayoutX();
            double firstWidth = first.getWidth(), lastWidth = last.getWidth();
            for (List<StackPane> selected : List.of(List.of(first), List.of(first, last))) {
                call("setSelectedNotes", selected);
                root.applyCss();
                root.layout();
                for (StackPane note : selected) {
                    Rectangle box = (Rectangle) note.getProperties().get("selectionBox");
                    assertFalse(box.isMouseTransparent());
                    assertFalse(box.isManaged());
                    assertTrue(box.contains(box.getWidth() / 2, box.getHeight() / 2));
                    assertNotNull(box.getOnDragDetected());
                    assertTrue((Boolean) call("isElementSelectionTarget", box));
                }
                assertEquals(firstX, first.getLayoutX(), 0.001);
                assertEquals(lastX, last.getLayoutX(), 0.001);
                assertEquals(firstWidth, first.getWidth(), 0.001);
                assertEquals(lastWidth, last.getWidth(), 0.001);
            }
            call("clearAllSelection");
            assertNull(first.getProperties().get("selectionBox"));
            assertNull(last.getProperties().get("selectionBox"));
        });
    }

    @Test
    void clickingBlankPageStillClearsSelectionBeforeNextNoteClick() throws Exception {
        onFx(() -> {
            tap(KeyCode.D);
            mouseClick(slot(controller.Gridpane1, "D|NORMAL"));
            mouseClick(root);
            mouseClick(controller.G);
            assertEquals(List.of("D|NORMAL", "G|NORMAL"), tokens(controller.Gridpane1));
        });
    }

    @Test
    void freeTextKeepsGrabPointDuringRepeatedScaledDrags() throws Exception {
        onFx(() -> {
            call("addTextAnnotation", "Verschieben", new javafx.geometry.Point2D(100, 160));
            Pane overlay = (Pane) root.lookup("#annotationOverlay");
            Text text = (Text) overlay.getChildren().stream().filter(Text.class::isInstance).findFirst().orElseThrow();
            for (int attempt = 0; attempt < 2; attempt++) {
                double x = text.getLayoutX();
                double y = text.getLayoutY();
                var start = overlay.localToScene(x + 24, y - 5);
                var end = overlay.localToScene(x + 74, y + 25);
                text.getOnMousePressed().handle(dragEvent(text, MouseEvent.MOUSE_PRESSED, start));
                assertEquals(x, text.getLayoutX());
                assertEquals(0, text.getTranslateX());
                text.getOnMouseDragged().handle(dragEvent(text, MouseEvent.MOUSE_DRAGGED, end));
                assertEquals(x + 50, text.getLayoutX(), 0.001);
                assertEquals(y + 30, text.getLayoutY(), 0.001);
                text.getOnMouseReleased().handle(dragEvent(text, MouseEvent.MOUSE_RELEASED, end));
                assertEquals(x + 50, text.getLayoutX(), 0.001);
                assertEquals(0, text.getTranslateX());
            }
            tap(KeyCode.Z, false, true, false);
            Text restored = (Text) overlay.getChildren().stream().filter(Text.class::isInstance).findFirst().orElseThrow();
            assertEquals(150, restored.getLayoutX(), 0.001);
        });
    }

    private static MouseEvent dragEvent(Node target, javafx.event.EventType<MouseEvent> type, javafx.geometry.Point2D point) {
        return new MouseEvent(type, point.getX(), point.getY(), point.getX(), point.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, false, false, true,
                new PickResult(target, 1, 1));
    }

    @Test
    void positionedFilesKeepGapsPagesSlursAndLegacyFilesStillLoad() throws Exception {
        onFx(() -> {
            String positioned = "Seite1;POSITION|7|35\nSeite1;D|LANG\nSeite1;POSITION|8|35\nSeite1;E|NORMAL\n"
                    + "Seite1;BOGEN|7,35;8,35\nSeite2;POSITION|4|69\nSeite2;F|KURZ\nAktiveSeite;Seite2\n";
            assertEquals(true, call("loadDocument", new java.io.BufferedReader(new java.io.StringReader(positioned)), false));
            assertPosition(slot(controller.Gridpane1, "D|LANG"), 7, 35);
            assertPosition(slot(controller.Gridpane2, "F|KURZ"), 4, 69);
            StringWriter buffer = new StringWriter();
            BufferedWriter writer = new BufferedWriter(buffer);
            call("writePositionedGridTokens", writer, "Seite1", controller.Gridpane1);
            call("writePositionedGridTokens", writer, "Seite2", controller.Gridpane2);
            call("writeAnnotations", writer, "Seite1", controller.Gridpane1);
            writer.flush();
            call("loadDocument", new java.io.BufferedReader(new java.io.StringReader(buffer.toString())), false);
            assertPosition(slot(controller.Gridpane1, "E|NORMAL"), 8, 35);
            assertPosition(slot(controller.Gridpane2, "F|KURZ"), 4, 69);
            StringWriter annotations = new StringWriter();
            BufferedWriter annotationsWriter = new BufferedWriter(annotations);
            call("writeAnnotations", annotationsWriter, "Seite1", controller.Gridpane1);
            annotationsWriter.flush();
            assertTrue(annotations.toString().contains("BOGEN|7,35;8,35"));
            call("loadDocument", new java.io.BufferedReader(new java.io.StringReader("Seite1;D\nSeite2;E|LANG\n")), false);
            assertPosition(slot(controller.Gridpane1, "D|NORMAL"), 0, 1);
            assertPosition(slot(controller.Gridpane2, "E|LANG"), 0, 1);
        });
    }

    @Test
    void appendRemapsPositionedSlursAndRejectsOverflowAtomically() throws Exception {
        onFx(() -> {
            tap(KeyCode.G, false, false, false);
            String data = "Seite1;POSITION|10|35\nSeite1;D|NORMAL\nSeite1;POSITION|11|35\nSeite1;E|NORMAL\nSeite1;BOGEN|10,35;11,35|6\n";
            assertEquals(true, call("loadDocument", new java.io.BufferedReader(new java.io.StringReader(data)), true));
            assertPosition(slot(controller.Gridpane1, "D|NORMAL"), 1, 1);
            StringWriter buffer = new StringWriter();
            BufferedWriter writer = new BufferedWriter(buffer);
            call("writeAnnotations", writer, "Seite1", controller.Gridpane1);
            writer.flush();
            assertTrue(buffer.toString().contains("BOGEN|1,1;2,1|6"));
            call("restoreSpecialToken", "POSITION|40|103");
            var before = tokens(controller.Gridpane1);
            assertEquals(false, call("loadDocument", new java.io.BufferedReader(new java.io.StringReader(data)), true));
            assertEquals(before, tokens(controller.Gridpane1));
            assertTrue(((Label) root.lookup("#keyboardStatus")).getText().contains("nichts hinzugefügt"));
        });
    }

    @Test
    void selectedBlockCopiesNotesRepeatsEmptySpaceAndSlursAcrossWindowsAsOneUndoStep() throws Exception {
        onFx(() -> {
            Clipboard clipboard = Clipboard.getSystemClipboard();
            ClipboardContent previousClipboard = new ClipboardContent();
            for (var type : clipboard.getContentTypes()) {
                Object value = clipboard.getContent(type);
                if (value != null) previousClipboard.put(type, value);
            }
            Stage window = new Stage();
            window.setScene(root.getScene());
            window.show();
            FXMLLoader loader = new FXMLLoader(Controller.class.getResource("SzFenster.fxml"));
            Parent destination = loader.load();
            Controller other = loader.getController();
            other.setModel(new Model());
            Stage otherWindow = new Stage();
            otherWindow.setScene(new Scene(destination, 1400, 900));
            otherWindow.show();
            try {
                ClipboardContent text = new ClipboardContent();
                text.putString("Marschname");
                assertTrue(clipboard.setContent(text));
                tap(KeyCode.C, false, true, false);
                tap(KeyCode.V, false, true, false);
                assertTrue(tokens(controller.Gridpane1).isEmpty());
                assertEquals("Marschname", clipboard.getString());

                TextField heading = (TextField) destination.lookup("#rightMarchText");
                boolean mac = System.getProperty("os.name").startsWith("Mac");
                Event.fireEvent(heading, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.V,
                        false, !mac, false, mac));
                assertEquals("Marschname", heading.getText());

                tap(KeyCode.D, false, false, false);
                tap(KeyCode.E, false, false, false);
                call("addEmptyBlock", 3);
                call("restoreSpecialToken", "WIEDERHOLUNG|ANFANG");
                call("restoreSpecialToken", "BOGEN|0,1;1,1|6");
                call("setSelectedNotes", List.of(slot(controller.Gridpane1, "D|NORMAL"),
                        slot(controller.Gridpane1, "E|NORMAL"), slot(controller.Gridpane1, "WIEDERHOLUNG|ANFANG")));
                Pane guides = (Pane) root.lookup("#emptyBlockOverlay");
                call("addEmptyBlockToSelection", guides.getChildren().getFirst());
                tap(KeyCode.C, false, true, false);
                assertEquals(4, tokens(controller.Gridpane1).size());
                assertEquals(true, call("hasCopiedBlock"), "Clipboard formats: " + clipboard.getContentTypes()
                        + " / " + ((Label) root.lookup("#keyboardStatus")).getText());
                assertTrue(tokens(other.Gridpane1).isEmpty());
                other.rightPageButton.fire();
                tap(destination, KeyCode.V, false, true, false);
                assertEquals(tokens(controller.Gridpane1), tokens(other.Gridpane2));
                StringWriter buffer = new StringWriter();
                BufferedWriter writer = new BufferedWriter(buffer);
                call(other, "writeAnnotations", writer, "Seite2", other.Gridpane2);
                writer.flush();
                assertTrue(buffer.toString().contains("BOGEN|0,1;1,1|6"));
                tap(destination, KeyCode.Z, false, true, false);
                assertTrue(tokens(other.Gridpane2).isEmpty());
                assertEquals(4, tokens(controller.Gridpane1).size());
                call(other, "restoreSpecialToken", "POSITION|40|103");
                tap(destination, KeyCode.V, false, true, false);
                assertTrue(tokens(other.Gridpane2).isEmpty());
                assertTrue(((Label) destination.lookup("#keyboardStatus")).getText().contains("reicht der Platz"));
                for (Window dialog : List.copyOf(Window.getWindows())) {
                    if (dialog != window && dialog != otherWindow) dialog.hide();
                }
            } finally {
                clipboard.setContent(previousClipboard);
                otherWindow.close();
                window.close();
            }
        });
    }

    @Test
    void alternateKeysStillWriteLongC1AndFingeringF1() throws Exception {
        onFx(() -> {
            tap(KeyCode.DIGIT1, false, true, false);
            tap(KeyCode.W, false, true, false);
            assertEquals(List.of("C1|LANG", "F_1|LANG"), tokens(controller.Gridpane1));
        });
    }

    @Test
    void numpadCanRepeatedlyResizeHoveredEmptyBlock() throws Exception {
        onFx(() -> {
            call("addEmptyBlock", 5);
            Pane guides = (Pane) root.lookup("#emptyBlockOverlay");
            Label guide = (Label) guides.getChildren().getFirst();
            guide.getOnMouseEntered().handle(new MouseEvent(MouseEvent.MOUSE_ENTERED, 1, 1, 1, 1,
                    MouseButton.NONE, 0, false, false, false, false, false, false, false, false, false, true,
                    new PickResult(guide, 1, 1)));
            tap(KeyCode.ADD, false, false, false);
            tap(KeyCode.ADD, false, false, false);
            assertEquals(7, call("emptyBlockSize", slot(controller.Gridpane1, "LEERBLOCK")));
            tap(KeyCode.SUBTRACT, false, false, false);
            assertEquals(6, call("emptyBlockSize", slot(controller.Gridpane1, "LEERBLOCK")));
            tap(KeyCode.PLUS, false, false, false);
            assertEquals(7, call("emptyBlockSize", slot(controller.Gridpane1, "LEERBLOCK")));
            tap(KeyCode.MINUS, false, false, false);
            assertEquals(6, call("emptyBlockSize", slot(controller.Gridpane1, "LEERBLOCK")));
            guide = (Label) guides.getChildren().getFirst();
            assertTrue(guide.getTooltip().getText().contains("Tastatur + / −"));
        });
    }

    @Test
    void microphoneSettingsAreCollapsedAndPrintPageHasSquareCorners() throws Exception {
        onFx(() -> {
            TitledPane settings = (TitledPane) root.lookupAll(".titled-pane").stream()
                    .filter(node -> node instanceof TitledPane pane && pane.getText().equals("Mikrofoneinstellungen"))
                    .findFirst().orElseThrow();
            assertFalse(settings.isExpanded());
            Pane microphone = (Pane) root.lookup("#microphoneTools");
            assertSame(root.lookup("#microphoneButton"), microphone.getChildren().get(1));
            assertTrue(microphone.getChildren().indexOf(settings) > 1);
            WritableImage image = (WritableImage) call("snapshotPageForPrint");
            Color corner = image.getPixelReader().getColor(1, 1);
            assertEquals(1, corner.getRed(), 0.01);
            assertEquals(1, corner.getGreen(), 0.01);
            assertEquals(1, corner.getBlue(), 0.01);
        });
    }

    @Test
    void saveAddsSzExtensionWithoutDuplicatingExistingSuffix() throws Exception {
        onFx(() -> {
            assertEquals("Marsch.sz", ((java.io.File) call("withSzExtension", new java.io.File("Marsch"))).getName());
            assertEquals("Marsch.SZ", ((java.io.File) call("withSzExtension", new java.io.File("Marsch.SZ"))).getName());
        });
    }

    @Test
    void fullPageInsertionReportsFailureAndDoesNotMutateDocument() throws Exception {
        onFx(() -> {
            call("restoreSpecialToken", "POSITION|40|103");
            tap(KeyCode.D, false, false, false);
            assertEquals(1, tokens(controller.Gridpane1).size());
            mouseClick(controller.E);
            assertEquals(1, tokens(controller.Gridpane1).size());
            assertTrue(((Label) root.lookup("#keyboardStatus")).getText().contains("voll"));
        });
    }

    @Test
    void leftMarchHeadingSuppliesSafeSaveAndPrintName() throws Exception {
        onFx(() -> {
            TextField left = (TextField) root.lookup("#leftMarchText");
            ((TextField) root.lookup("#rightMarchText")).setText("Anderer Marsch");
            left.setText("  Schützenmarsch 2026  ");
            assertEquals("Schützenmarsch 2026", call("documentFileBaseName"));
            TextField letter = (TextField) root.lookup("#leftCircleText");
            ((TextField) root.lookup("#rightCircleText")).setText("B");
            letter.setText(" A ");
            assertEquals("Schützenmarsch 2026 - A", call("documentFileBaseName"));
            assertEquals("Schützenmarsch 2026 - A.sz", ((java.io.File) call("withSzExtension",
                    new java.io.File((String) call("documentFileBaseName")))).getName());
            letter.setText(" ");
            assertEquals("Schützenmarsch 2026", call("documentFileBaseName"));
            letter.clear();
            left.setText("Marsch: A/B\\C? *\"<>|. ");
            String result = (String) call("documentFileBaseName");
            assertEquals("Marsch_ A_B_C_ _____", result);
            assertEquals("Marsch: A/B\\C? *\"<>|. ", left.getText());
            left.setText("   ... ");
            assertEquals("Notenschrift", call("documentFileBaseName"));
            left.setText("CON");
            assertEquals("_CON", call("documentFileBaseName"));
        });
    }

    @Test
    void repeatPaletteShowsReferenceShapesAndInsertsEachSignDirectly() throws Exception {
        onFx(() -> {
            GridPane palette = (GridPane) root.lookup("#repeatPalette");
            Pane signs = (Pane) palette.getParent();
            Pane sidebar = (Pane) signs.getParent();
            assertSame(signs, controller.pauseStrokeButton.getParent());
            assertEquals(sidebar.getChildren().indexOf(root.lookup("#notePalette").getParent()) + 1,
                    sidebar.getChildren().indexOf(signs));
            assertSame(root.lookup("#pageLayoutTools"), controller.emptyBlockButton.getParent());
            List<String> kinds = List.of("ANFANG", "MITTE", "ENDE", "EINZELSTRICH", "DOPPELSTRICH", "GESTRICHELT");
            assertEquals(kinds.size(), palette.getChildren().size());
            var sheet = new java.awt.image.BufferedImage(420, 108, java.awt.image.BufferedImage.TYPE_INT_RGB);
            var graphics = sheet.createGraphics();
            graphics.setColor(java.awt.Color.WHITE);
            graphics.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
            graphics.setColor(java.awt.Color.BLACK);
            int x = 0;
            for (int i = 0; i < kinds.size(); i++) {
                String kind = kinds.get(i);
                Button button = (Button) palette.getChildren().get(i);
                assertNotNull(button.getOnDragDetected());
                button.fire();
                assertPosition(slot(controller.Gridpane1, "WIEDERHOLUNG|" + kind), i, 1);
                var graphic = assertInstanceOf(javafx.scene.image.ImageView.class, button.getGraphic());
                assertTrue(graphic.getBoundsInLocal().getHeight() >= 55, kind);
                assertTrue(button.getHeight() >= graphic.getBoundsInLocal().getHeight() + 18, kind);
                var image = graphic.getImage();
                var pixels = image.getPixelReader();
                boolean leftCap = pixels.getColor(12, 8).getOpacity() > 0.5;
                boolean rightCap = pixels.getColor(44, 8).getOpacity() > 0.5;
                assertEquals(kind.equals("MITTE") || kind.equals("ENDE"), leftCap, kind);
                assertEquals(kind.equals("MITTE") || kind.equals("ANFANG"), rightCap, kind);
                var picture = new java.awt.image.BufferedImage((int) image.getWidth(), (int) image.getHeight(),
                        java.awt.image.BufferedImage.TYPE_INT_RGB);
                for (int row = 0; row < image.getHeight(); row++) {
                    for (int col = 0; col < image.getWidth(); col++) picture.setRGB(col, row, pixels.getArgb(col, row));
                }
                graphics.drawImage(picture, x + 7, 0, null);
                graphics.drawString(kind, x + 2, 94);
                x += 70;
            }
            graphics.dispose();
            javax.imageio.ImageIO.write(sheet, "png", new java.io.File("target/repeat-previews.png"));
            StackPane middle = slot(controller.Gridpane1, "WIEDERHOLUNG|MITTE");
            List<Node> lines = new ArrayList<>();
            call("collectRepeatLines", middle, lines);
            assertEquals(3, lines.size());
            StackPane dashed = slot(controller.Gridpane1, "WIEDERHOLUNG|GESTRICHELT");
            Line bar = (Line) dashed.getChildren().stream().filter(Line.class::isInstance).findFirst().orElseThrow();
            assertEquals(List.of(6.0, 6.0), bar.getStrokeDashArray());
            assertEquals(javafx.scene.shape.StrokeLineCap.BUTT, bar.getStrokeLineCap());
            assertEquals(2, bar.getStrokeWidth());
        });
    }

    @Test
    void plainDoubleAndDashedBarsAlignWithCirclesAndExtendAboveThem() throws Exception {
        onFx(() -> {
            for (String kind : List.of("EINZELSTRICH", "DOPPELSTRICH", "GESTRICHELT")) {
                call("appendSerializedToken", "WIEDERHOLUNG|" + kind);
            }
            root.applyCss();
            root.layout();
            for (String kind : List.of("EINZELSTRICH", "DOPPELSTRICH", "GESTRICHELT")) {
                StackPane marker = slot(controller.Gridpane1, "WIEDERHOLUNG|" + kind);
                Pane fingering = (Pane) marker.getChildren().getFirst();
                var circle = (javafx.scene.shape.Ellipse) fingering.getChildren().getFirst();
                double center = marker.sceneToLocal(circle.localToScene(circle.getCenterX(), circle.getCenterY())).getX();
                var bars = marker.getChildren().stream().filter(Line.class::isInstance).map(Line.class::cast).toList();
                assertEquals(kind.equals("DOPPELSTRICH") ? 2 : 1, bars.size());
                for (int i = 0; i < bars.size(); i++) {
                    Line bar = bars.get(i);
                    var start = marker.sceneToLocal(bar.localToScene(bar.getStartX(), bar.getStartY()));
                    var end = marker.sceneToLocal(bar.localToScene(bar.getEndX(), bar.getEndY()));
                    assertEquals(center + (bars.size() == 1 ? 0 : (i == 0 ? -3 : 3)), start.getX(), 0.001, kind);
                    assertEquals(-8, start.getY(), 0.001, kind);
                    assertEquals(85, end.getY(), 0.001, kind);
                }
            }
        });
    }

    @Test
    void allNoteButtonsDisplayLoadedPictures() throws Exception {
        onFx(() -> {
            TabPane palette = (TabPane) root.lookup("#notePalette");
            for (var tab : palette.getTabs()) {
                palette.getSelectionModel().select(tab);
                root.applyCss();
                root.layout();
                for (Node node : ((Pane) tab.getContent()).getChildren()) {
                    Button button = assertInstanceOf(Button.class, node);
                    String id = button.getId();
                    var graphic = assertInstanceOf(javafx.scene.image.ImageView.class, button.getGraphic(), id);
                    assertTrue(graphic.getBoundsInLocal().getHeight() >= 80, id);
                    assertTrue(button.getHeight() >= graphic.getBoundsInLocal().getHeight() + 18, id);
                    var picture = graphic.getImage();
                    assertFalse(picture.isError(), id);
                    assertTrue(picture.getWidth() > 0 && picture.getHeight() > 0, id);
                }
            }
        });
    }

    private static void mouseClick(Node target) {
        mouseClick(target, MouseButton.PRIMARY);
    }

    private static void reviewThirdFlute(Button copy, String choice, Consumer<DialogPane> edit) throws Exception {
        reviewDialog(copy, "Noten prüfen und Einfügestelle wählen", choice, edit);
    }

    private static void reviewDialog(Button trigger, String title, String choice, Consumer<DialogPane> edit) throws Exception {
        FutureTask<Boolean> respond = new FutureTask<>(() -> {
            DialogPane pane = Window.getWindows().stream().filter(Window::isShowing)
                    .map(window -> window.getScene().getRoot())
                    .filter(DialogPane.class::isInstance).map(DialogPane.class::cast)
                    .filter(dialog -> title.equals(dialog.getHeaderText()))
                    .findFirst().orElseThrow();
            Window window = pane.getScene().getWindow();
            try {
                edit.accept(pane);
                Button button = fluteDialogButton(pane, choice);
                assertFalse(button.isDisabled());
                button.fire();
            } finally {
                if (window.isShowing()) fluteDialogButton(pane, "Abbrechen").fire();
            }
            return true;
        });
        Platform.runLater(respond);
        trigger.fire();
        assertTrue(respond.isDone() && respond.get());
    }

    private static Button fluteDialogButton(DialogPane pane, String name) {
        var type = pane.getButtonTypes().stream().filter(button -> name.equals(button.getText())).findFirst().orElseThrow();
        return (Button) pane.lookupButton(type);
    }

    private static void mouseClick(Node target, MouseButton button) {
        for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED)) {
            Event.fireEvent(target, new MouseEvent(type, 1, 1, 1, 1, button, 1,
                    false, false, false, false, button == MouseButton.PRIMARY && type == MouseEvent.MOUSE_PRESSED,
                    false, button == MouseButton.SECONDARY && type == MouseEvent.MOUSE_PRESSED,
                    false, false, true, new PickResult(target, 1, 1)));
        }
    }


    private void tap(KeyCode code, boolean shift, boolean control, boolean alt) {
        tap(root, code, shift, control, alt);
    }

    private static void tap(Node target, KeyCode code, boolean shift, boolean control, boolean alt) {
        key(target, KeyEvent.KEY_PRESSED, code, shift, control, alt);
        key(target, KeyEvent.KEY_RELEASED, code, shift, control, alt);
    }

    private static void key(Node target, javafx.event.EventType<KeyEvent> type, KeyCode code,
                            boolean shift, boolean control, boolean alt) {
        Event.fireEvent(target, new KeyEvent(type, "", "", code, shift, control, alt, false));
    }

    private static List<String> tokens(GridPane grid) {
        return grid.getChildren().stream().filter(node -> node instanceof StackPane)
                .map(Node::getUserData).filter(data -> data instanceof String).map(Object::toString).toList();
    }

    private static StackPane slot(GridPane grid, String token) {
        return (StackPane) grid.getChildren().stream().filter(node -> token.equals(node.getUserData()))
                .findFirst().orElseThrow();
    }

    private static void assertPosition(Node node, int column, int row) {
        assertEquals(column, GridPane.getColumnIndex(node));
        assertEquals(row, GridPane.getRowIndex(node));
    }

    private Object call(String name, Object... arguments) throws Exception {
        return call(controller, name, arguments);
    }

    private static Object call(Controller target, String name, Object... arguments) throws Exception {
        for (Method method : Controller.class.getDeclaredMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == arguments.length) {
                boolean compatible = true;
                Class<?>[] types = method.getParameterTypes();
                for (int i = 0; i < arguments.length; i++) {
                    if (!types[i].isPrimitive() && arguments[i] != null && !types[i].isInstance(arguments[i])) {
                        compatible = false;
                        break;
                    }
                }
                if (!compatible) continue;
                method.setAccessible(true);
                return method.invoke(target, arguments);
            }
        }
        throw new NoSuchMethodException(name);
    }

    private static void onFx(FxAction action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> { action.run(); return null; });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    @FunctionalInterface
    private interface FxAction {
        void run() throws Exception;
    }
}
