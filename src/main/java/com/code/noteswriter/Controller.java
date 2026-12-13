package com.code.noteswriter;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.beans.binding.Bindings;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.print.PageLayout;
import javafx.print.PageOrientation;
import javafx.print.Paper;
import javafx.print.Printer;
import javafx.scene.Node;
import javafx.scene.Group;
import javafx.scene.Parent;
import javafx.scene.Cursor;
import javafx.scene.control.*;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.CubicCurveTo;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Line;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class Controller {
    @FXML private ComboBox<MicrophoneInput.Device> microphoneDevice;
    @FXML private ComboBox<FluteInstrument> microphoneInstrument;
    @FXML private Slider microphoneThreshold;
    @FXML private Spinner<Integer> concertPitch;
    @FXML private Spinner<Integer> microphoneOctave;
    @FXML private Button microphoneButton;
    @FXML private Label microphoneStatus;
    @FXML private HBox microphoneOverlay;
    @FXML private Button microphoneOverlayButton;
    @FXML private Label microphoneOverlayError;
    private MicrophoneInput microphone;
    private String lastMicrophoneDetection;
    private boolean reviewingThirdFlute;

    private void setupMicrophone() {
        if (microphoneDevice == null) return;
        microphoneDevice.getItems().setAll(MicrophoneInput.devices());
        microphoneDevice.getSelectionModel().selectFirst();
        microphoneInstrument.getItems().setAll(FluteInstrument.values());
        microphoneInstrument.getSelectionModel().select(FluteInstrument.CES_FLUTE);
        concertPitch.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(430, 450, 440));
        // Measured Ces registers: ~550 Hz = D_Oktav, ~1124 Hz = D, ~2207 Hz = D1.
        microphoneOctave.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(-2, 2, -1));
        microphoneInstrument.valueProperty().addListener((observable, previous, instrument) -> {
            microphoneOctave.getValueFactory().setValue(instrument == FluteInstrument.CES_FLUTE ? -1 : 0);
        });
        microphoneOverlayButton.textProperty().bind(microphoneButton.textProperty());
        microphoneOverlayButton.accessibleTextProperty().bind(microphoneOverlayButton.textProperty());
        microphoneOverlayError.managedProperty().bind(microphoneOverlayError.visibleProperty());
        setMicrophoneControls(false);
    }

    @FXML private void handleMicrophoneAction() {
        if (microphone != null) {
            stopMicrophone();
            return;
        }
        MicrophoneInput input = new MicrophoneInput();
        lastMicrophoneDetection = null;
        microphone = input;
        setMicrophoneControls(true);
        microphoneStatus.setText("Mikrofon wird geöffnet …");
        input.start(microphoneDevice.getValue(), microphoneInstrument.getValue(),
                concertPitch.getValue(), microphoneOctave.getValue(), Math.pow(10, microphoneThreshold.getValue() / 20),
                reading -> javafx.application.Platform.runLater(() -> {
                    if (microphone != input) return;
                    acceptMicrophoneReading(reading);
                }), message -> javafx.application.Platform.runLater(() -> {
                    if (microphone != input) return;
                    stopMicrophone();
                    microphoneStatus.setText(message);
                    microphoneOverlayError.setVisible(true);
                    microphoneOverlayButton.getTooltip().setText(message);
                }));
    }

    void acceptMicrophoneReading(MicrophoneInput.Reading reading) {
        if (reviewingThirdFlute) return;
        if (reading.midi() < 0) {
            microphoneStatus.setText(lastMicrophoneDetection == null
                    ? "Bereit – bitte einen einzelnen Ton spielen."
                    : lastMicrophoneDetection + " · Pause");
            return;
        }
        FlutePitchMapping.Note note = FlutePitchMapping.forMidi(reading.midi());
        String detected = String.format(Locale.GERMAN, "Gemessen: %.2f Hz · Grifflage: %s",
                reading.frequency(), FlutePitchMapping.name(reading.midi()));
        if (note == null) {
            lastMicrophoneDetection = detected + ": kein Griffbild vorhanden (Grifflage D4–A6).";
            microphoneStatus.setText(lastMicrophoneDetection);
            return;
        }
        if (reading.insert() && model != null) {
            if (rowOffset >= 119) {
                stopMicrophone();
                microphoneStatus.setText("Seite voll. Andere Seite wählen und Mikrofon erneut starten.");
                return;
            }
            clearAllSelection();
            addNote(note.base(), note.modifier());
        }
        lastMicrophoneDetection = detected + " → " + note;
        microphoneStatus.setText(lastMicrophoneDetection + (reading.insert() ? " · übernommen" : " · erkannt"));
    }

    public void stopMicrophone() {
        MicrophoneInput previous = microphone;
        microphone = null;
        if (previous != null) previous.close();
        if (microphoneButton != null) {
            setMicrophoneControls(false);
            microphoneStatus.setText("Mikrofon aus. Es werden keine Tondateien gespeichert.");
        }
    }

    private void setMicrophoneControls(boolean running) {
        String action = running ? "Mikrofon stoppen" : "Mikrofon starten";
        microphoneButton.setText(action);
        microphoneDevice.setDisable(running);
        microphoneInstrument.setDisable(running);
        microphoneThreshold.setDisable(running);
        concertPitch.setDisable(running);
        microphoneOctave.setDisable(running);
        Color red = Color.web("#C62828");
        microphoneOverlayButton.setGraphic(running ? new Rectangle(15, 15, red) : new Circle(8, red));
        microphoneOverlayButton.setTooltip(new Tooltip(action));
        microphoneOverlayError.setVisible(false);
    }
    @FXML
    public StackPane printArea;
    @FXML
    private Group pageContent;
    @FXML
    private StackPane pageCanvas;
    @FXML
    private Pane emptyBlockOverlay;
    @FXML
    private Pane pauseOverlay;
    @FXML
    private Pane pauseHitOverlay;
    @FXML
    private Pane slurHitOverlay;
    @FXML
    private Pane annotationOverlay;
    @FXML
    private Label versionLabel;
    @FXML
    private Rectangle activePageIndicator;
    @FXML
    private Label slurSelectionLabel;
    @FXML
    private Button clearNoteSelectionButton;
    @FXML
    private Button deleteSelectedNotesButton;
    @FXML
    private Button undoButton;
    @FXML
    private Button redoButton;
    @FXML
    private Button copyThirdFluteButton;
    @FXML
    private Button newWindowButton;
    @FXML
    private Button scanImportButton;
    @FXML
    private TextField leftCircleText, rightCircleText, leftMarchText, rightMarchText, freeTextInput;

    // DIN-A4-Landschaftsfläche des bisherigen Hintergrunds (1290 x 910 px).
    // Bild und Noten werden nicht mehr gestreckt, sondern gemeinsam skaliert.
    private static final double PAGE_WIDTH = 1290.0;
    private static final double PAGE_HEIGHT = 910.0;
    private static final double ACTIVE_PAGE_INDICATOR_INSET = 10.0;
    private static final double ACTIVE_PAGE_INDICATOR_GAP = 10.0;
    private static final double NOTE_SLOT_WIDTH = 8.4;
    private static final int GRID_COLUMNS = 41;
    private static final int GRID_ROW_STRIDE = 17;
    private static final int GRID_CAPACITY = GRID_COLUMNS * 7;
    private static final double NOTE_GAP = 5.5;
    private static final int SLUR_HEIGHT_STEP = 3;
    private static final int MIN_SLUR_HEIGHT_OFFSET = -8;
    private static final int MAX_SLUR_HEIGHT_OFFSET = 36;
    private static final double SLUR_CONTINUATION = 20;
    private static final String EMPTY_BLOCK = "LEERBLOCK";
    private static final String EMPTY_BLOCK_OWNER = "emptyBlockOwner";
    private static final String EMPTY_BLOCK_SIZE = "emptyBlockSize";
    private static final String EMPTY_BLOCK_CONTROL_ACTION = "emptyBlockControlAction";
    private static final String EMPTY_BLOCK_GUIDE = "LEERER NOTENBLOCK – WIRD NICHT GEDRUCKT";
    private static final int DEFAULT_EMPTY_BLOCK_SIZE = 41;
    private static final int MIN_EMPTY_BLOCK_SIZE = 1;
    private static final int MAX_EMPTY_BLOCK_SIZE = 41;
    private static final double EMPTY_BLOCK_SLOT_PITCH = NOTE_SLOT_WIDTH + NOTE_GAP;
    private static final int DEFAULT_CIRCLE_FONT_SIZE = 18;
    private static final int DEFAULT_MARCH_FONT_SIZE = 22;
    private static final Map<KeyCode, String> NOTE_KEYS = Map.ofEntries(
            Map.entry(KeyCode.C, "C1"), Map.entry(KeyCode.D, "D"),
            Map.entry(KeyCode.E, "E"), Map.entry(KeyCode.F, "F"),
            Map.entry(KeyCode.G, "G"), Map.entry(KeyCode.A, "A"),
            Map.entry(KeyCode.H, "H"), Map.entry(KeyCode.B, "Ais_B"),
            Map.entry(KeyCode.S, "Cis_Des"), Map.entry(KeyCode.R, "Dis_Es"),
            Map.entry(KeyCode.T, "Fis_Ges"), Map.entry(KeyCode.Z, "Gis_As"),
            Map.entry(KeyCode.V, "F_1"), Map.entry(KeyCode.W, "F_1"),
            Map.entry(KeyCode.DIGIT1, "C1"), Map.entry(KeyCode.DIGIT2, "Cis_Des1"),
            Map.entry(KeyCode.DIGIT3, "D1"), Map.entry(KeyCode.DIGIT4, "Dis_Es1"),
            Map.entry(KeyCode.DIGIT5, "E1"), Map.entry(KeyCode.DIGIT6, "F1"),
            Map.entry(KeyCode.DIGIT7, "Fis_Ges1"), Map.entry(KeyCode.DIGIT8, "G1"),
            Map.entry(KeyCode.DIGIT9, "Gis_As1"), Map.entry(KeyCode.DIGIT0, "A1"));
    private final Set<KeyCode> pressedKeys = EnumSet.noneOf(KeyCode.class);
    private final Set<Button> noteInputButtons = new HashSet<>();
    private final EventHandler<KeyEvent> keyPressedHandler = this::handleNoteKeyPressed;
    private final EventHandler<KeyEvent> keyReleasedHandler = event -> pressedKeys.remove(event.getCode());
    private final EventHandler<MouseEvent> selectionMouseHandler = this::clearSelectionWhenClickedOutsideNotes;

    private Model model;
    private int rowOffset = 1;
    private int columnOffset = 0;
    private final List<Node> selectedNotes = new ArrayList<>();
    private final List<String> notesSeite1 = new ArrayList<>();
    private final List<String> notesSeite2 = new ArrayList<>();
    private final List<PauseMarker> pauseMarkers = new ArrayList<>();
    private final List<PageTextAnnotation> textAnnotations = new ArrayList<>();
    private final List<SlurAnnotation> slurAnnotations = new ArrayList<>();
    private final Map<Path, Path> slurHitTargets = new IdentityHashMap<>();
    private final Map<TextField, Integer> pageHeadingSizes = new IdentityHashMap<>();
    private boolean documentDirty;
    private static final int HISTORY_LIMIT = 100;
    private final Deque<DocumentSnapshot> undoHistory = new ArrayDeque<>();
    private final Deque<DocumentSnapshot> redoHistory = new ArrayDeque<>();
    private DocumentSnapshot savedDocumentSnapshot;
    private boolean historySuspended;
    private boolean draggingTextHistoryRecorded;
    private StackPane hoveredEmptyBlock;
    private Alert insertionAlert;
    private static final DataFormat BLOCK_CLIPBOARD = new DataFormat("application/x-noteswriter-block-v1");
    private record CopiedText(String value, double x, double y, int size) { }
    private record CopiedBlock(List<String> tokens, List<IndexedSlur> slurs, List<CopiedText> texts) { }

    private record DocumentSnapshot(String leftCircle, String leftMarch, String rightCircle,
                                    String rightMarch, int leftCircleSize, int leftMarchSize,
                                    int rightCircleSize, int rightMarchSize,
                                    String body, boolean rightPage, boolean dirty) {
    }

    private static final class PauseMarker {
        private GridPane grid;
        private final Line line;
        private final Rectangle hitArea = new Rectangle(-5, -4, 10, 24);
        private int column;
        private int row;
        private boolean free;
        private boolean dragging;

        private PauseMarker(GridPane grid, Line line, int column, int row) {
            this.grid = grid;
            this.line = line;
            this.column = column;
            this.row = row;
        }
    }

    private static final class PageTextAnnotation {
        private GridPane grid;
        private final Text text;

        private PageTextAnnotation(GridPane grid, Text text) {
            this.grid = grid;
            this.text = text;
        }
    }

    private static final class SlurAnnotation {
        private final GridPane grid;
        private final Path path;
        private final List<NoteSlot> slots;
        private int heightOffset;

        private SlurAnnotation(GridPane grid, Path path, List<NoteSlot> slots, int heightOffset) {
            this.grid = grid;
            this.path = path;
            this.slots = slots;
            this.heightOffset = heightOffset;
        }
    }

    private record NoteSlot(int column, int row) {
    }
    @FXML
    public Button Cis_Des, D, Dis_Es, E,
            F, F_1, Fis_Ges, G, Gis_As, A, Ais_B, H, C1, Cis_Des1, D1, Dis_Es1, E1, Fis_Ges1, F1, G1, Gis_As1, A1,
            Speichern, Laden, printGridPaneButton, Wiederholungszeichen, leftPageButton, rightPageButton,
            pauseStrokeButton, repeatStartButton, repeatEndButton,
            addFreeTextButton, helpButton, emptyBlockButton;
    @FXML
    private Label keyboardStatus;

    @FXML
    public GridPane Gridpane1;
    @FXML
    public GridPane Gridpane2;
    private GridPane activeGridPane;
    private int rowOffset1 = 1;
    private int columnOffset1 = 0;
    private int rowOffset2 = 1;
    private int columnOffset2 = 0;
    private ContextMenu activeContextMenu;
    private StackPane selectedNoteContainer;
    private GridPane selectedNoteGrid;
    private final List<StackPane> selectedNoteContainers = new ArrayList<>();
    private final Set<StackPane> selectedEmptyBlocks = new LinkedHashSet<>();
    private final Set<Text> selectedTextAnnotations = new LinkedHashSet<>();
    private Path selectedSlurPath;
    private StackPane selectedAttachedRepeat;
    private final List<PauseMarker> selectedPauseMarkers = new ArrayList<>();
    private Rectangle selectionRectangle;
    private Point2D selectionStart;
    private boolean draggingSelection;
    private StackPane emptyBlockDragOwner;
    private double emptyBlockDragStartX;
    private double emptyBlockDragStartY;
    private double emptyBlockDragStartPageX;
    private int emptyBlockDragStartSize;
    private boolean emptyBlockDragMoved;
    private boolean emptyBlockDragWasSelected;
    private boolean emptyBlockResizeLeft;
    private boolean emptyBlockResizeRight;
    public void setModel(Model model) {
        this.model = model;
        selectPage(Gridpane1);
        savedDocumentSnapshot = captureDocumentSnapshot();
    }

    private void markDocumentDirty() {
        recordUndoCheckpoint();
        documentDirty = true;
    }

    private DocumentSnapshot captureDocumentSnapshot() {
        StringWriter buffer = new StringWriter();
        try {
            BufferedWriter writer = new BufferedWriter(buffer);
            writePositionedGridTokens(writer, "Seite1", Gridpane1);
            writePositionedGridTokens(writer, "Seite2", Gridpane2);
            writeAnnotations(writer, "Seite1", Gridpane1);
            writeAnnotations(writer, "Seite2", Gridpane2);
            writer.flush();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return new DocumentSnapshot(leftCircleText.getText(), leftMarchText.getText(),
                rightCircleText.getText(), rightMarchText.getText(),
                pageHeadingSize(leftCircleText), pageHeadingSize(leftMarchText),
                pageHeadingSize(rightCircleText), pageHeadingSize(rightMarchText), buffer.toString(),
                activeGridPane == Gridpane2, documentDirty);
    }

    private void recordUndoCheckpoint() {
        if (historySuspended || model == null) return;
        pushUndoSnapshot(captureDocumentSnapshot());
    }

    private void pushUndoSnapshot(DocumentSnapshot snapshot) {
        if (!sameDocumentContent(snapshot, undoHistory.peekLast())) {
            undoHistory.addLast(snapshot);
            if (undoHistory.size() > HISTORY_LIMIT) undoHistory.removeFirst();
        }
        redoHistory.clear();
        updateHistoryButtons();
    }

    private void recordPageTextEdit(TextField field, String previousValue) {
        if (!historySuspended && model != null) {
            DocumentSnapshot current = captureDocumentSnapshot();
            pushUndoSnapshot(new DocumentSnapshot(
                    field == leftCircleText ? previousValue : current.leftCircle(),
                    field == leftMarchText ? previousValue : current.leftMarch(),
                    field == rightCircleText ? previousValue : current.rightCircle(),
                    field == rightMarchText ? previousValue : current.rightMarch(),
                    current.leftCircleSize(), current.leftMarchSize(),
                    current.rightCircleSize(), current.rightMarchSize(),
                    current.body(), current.rightPage(), current.dirty()));
        }
        documentDirty = true;
    }

    private boolean sameDocumentContent(DocumentSnapshot first, DocumentSnapshot second) {
        return sameDocumentData(first, second) && first.rightPage() == second.rightPage();
    }

    private boolean sameDocumentData(DocumentSnapshot first, DocumentSnapshot second) {
        return second != null && Objects.equals(first.leftCircle(), second.leftCircle())
                && Objects.equals(first.leftMarch(), second.leftMarch())
                && Objects.equals(first.rightCircle(), second.rightCircle())
                && Objects.equals(first.rightMarch(), second.rightMarch())
                && first.leftCircleSize() == second.leftCircleSize()
                && first.leftMarchSize() == second.leftMarchSize()
                && first.rightCircleSize() == second.rightCircleSize()
                && first.rightMarchSize() == second.rightMarchSize()
                && Objects.equals(first.body(), second.body());
    }

    private void updateHistoryButtons() {
        if (undoButton != null) undoButton.setDisable(undoHistory.isEmpty());
        if (redoButton != null) redoButton.setDisable(redoHistory.isEmpty());
    }

    @FXML
    private void handleUndoAction(ActionEvent event) {
        if (undoHistory.isEmpty()) return;
        DocumentSnapshot current = captureDocumentSnapshot();
        DocumentSnapshot previous = undoHistory.removeLast();
        redoHistory.addLast(current);
        restoreDocumentSnapshot(previous);
        updateHistoryButtons();
    }

    @FXML
    private void handleRedoAction(ActionEvent event) {
        if (redoHistory.isEmpty()) return;
        DocumentSnapshot current = captureDocumentSnapshot();
        DocumentSnapshot next = redoHistory.removeLast();
        undoHistory.addLast(current);
        restoreDocumentSnapshot(next);
        updateHistoryButtons();
    }

    private void restoreDocumentSnapshot(DocumentSnapshot snapshot) {
        historySuspended = true;
        try {
            if (activeContextMenu != null) activeContextMenu.hide();
            clearAllPagesBeforeOverwrite();
            leftCircleText.setText(snapshot.leftCircle());
            leftMarchText.setText(snapshot.leftMarch());
            rightCircleText.setText(snapshot.rightCircle());
            rightMarchText.setText(snapshot.rightMarch());
            applyPageHeadingSize(leftCircleText, snapshot.leftCircleSize());
            applyPageHeadingSize(leftMarchText, snapshot.leftMarchSize());
            applyPageHeadingSize(rightCircleText, snapshot.rightCircleSize());
            applyPageHeadingSize(rightMarchText, snapshot.rightMarchSize());
            List<PendingSlur> pendingSlurs = new ArrayList<>();
            for (String line : snapshot.body().lines().toList()) {
                String[] parts = splitSerializedLine(line);
                if (parts == null || !selectPageForSerializedToken(parts[0])) continue;
                if (parts[1].startsWith("BOGEN|")) {
                    pendingSlurs.add(new PendingSlur(parts[0], parts[1]));
                } else {
                    appendSerializedToken(parts[1]);
                }
            }
            restorePendingSlurs(pendingSlurs);
            selectPage(snapshot.rightPage() ? Gridpane2 : Gridpane1);
            documentDirty = savedDocumentSnapshot == null ? snapshot.dirty()
                    : !sameDocumentData(snapshot, savedDocumentSnapshot);
        } finally {
            historySuspended = false;
        }
    }

    /**
     * Wird vom Hauptfenster vor dem Schließen aufgerufen.
     * Bei Abbrechen oder einem abgebrochenen/fehlgeschlagenen Speichern bleibt
     * das Fenster geöffnet.
     */
    public void handleCloseRequest(WindowEvent event) {
        stopMicrophone();
        if (!documentDirty) {
            return;
        }

        Window owner = event.getSource() instanceof Window window ? window : null;
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Ungespeicherte Änderungen");
        alert.setHeaderText("Möchtest du die Änderungen vor dem Schließen speichern?");
        alert.setContentText("Nicht gespeicherte Noten und Texte gehen sonst verloren.");
        if (owner != null) {
            alert.initOwner(owner);
        }

        ButtonType save = new ButtonType("Speichern", ButtonBar.ButtonData.YES);
        ButtonType discard = new ButtonType("Nicht speichern", ButtonBar.ButtonData.NO);
        ButtonType cancel = new ButtonType("Abbrechen", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(save, discard, cancel);

        Optional<ButtonType> result = alert.showAndWait();
        if (result.isEmpty() || result.get() == cancel) {
            event.consume();
        } else if (result.get() == save && !saveToFile(owner)) {
            event.consume();
        }
    }

    private static final Set<String> NO_OKTAV_NOTES = Set.of(
            "Cis_Des",
            "Dis_Es1",
            "E1",
            "Fis_Ges1",
            "F1",
            "G1",
            "Gis_As1",
            "A1"
    );

    @FXML
    public void initialize() {
        versionLabel.setText("Version " + AppInfo.VERSION);
        setupMicrophone();
        setupResponsivePage();
        setupAllNoteButtons();
        styleButtonsNotes(Cis_Des);
        styleButtonsNotes(D);
        styleButtonsNotes(Dis_Es);
        styleButtonsNotes(E);
        styleButtonsNotes(F);
        styleButtonsNotes(F_1);
        styleButtonsNotes(Fis_Ges);
        styleButtonsNotes(G);
        styleButtonsNotes(Gis_As);
        styleButtonsNotes(A);
        styleButtonsNotes(Ais_B);
        styleButtonsNotes(H);
        styleButtonsNotes(C1);
        styleButtonsNotes(Cis_Des1);
        styleButtonsNotes(D1);
        styleButtonsNotes(Dis_Es1);
        styleButtonsNotes(E1);
        styleButtonsNotes(Fis_Ges1);
        styleButtonsNotes(F1);
        styleButtonsNotes(G1);
        styleButtonsNotes(Gis_As1);
        styleButtonsNotes(A1);
        styleButtonsOtherButtons(Speichern);
        styleButtonsOtherButtons(Laden);
        styleButtonsOtherButtons(printGridPaneButton);
        styleButtonsOtherButtons(undoButton);
        styleButtonsOtherButtons(redoButton);
        styleButtonsOtherButtons(newWindowButton);
        newWindowButton.setPrefWidth(185);
        styleButtonsOtherButtons(copyThirdFluteButton);
        copyThirdFluteButton.setPrefWidth(245);
        styleButtonsOtherButtons(Wiederholungszeichen);
        styleButtonsOtherButtons(scanImportButton);
        scanImportButton.setTooltip(new Tooltip("Griffnoten, Wiederholungen und Text aus einem Scan übernehmen"));
        styleButtonsOtherButtons(pauseStrokeButton);
        styleButtonsOtherButtons(addFreeTextButton);
        styleButtonsOtherButtons(emptyBlockButton);
        styleHelpButton(helpButton);
        stylePageButton(leftPageButton);
        stylePageButton(rightPageButton);
        setupPageTextFields();
        addIconsToNoteButtons();
        setupTooltips();
        setupDragAndDrop();
        setupMouseSelection();
        updateHistoryButtons();
    }

    private void setupTooltips() {
        helpButton.setTooltip(new Tooltip("Kurzanleitung und Kontaktinformationen öffnen"));
        leftPageButton.setTooltip(new Tooltip("Linke Notenseite aktivieren"));
        rightPageButton.setTooltip(new Tooltip("Rechte Notenseite aktivieren"));
        copyThirdFluteButton.setTooltip(new Tooltip(
                "Oktavierte Noten prüfen und an einer Stelle auf der rechten Seite einfügen"));
        newWindowButton.setTooltip(new Tooltip("Eine unabhängige NotesWriter-Instanz mit leerer Notenschrift öffnen"));
        undoButton.setTooltip(new Tooltip("Letzte Änderung rückgängig machen (Strg+Z)"));
        redoButton.setTooltip(new Tooltip("Rückgängig gemachte Änderung wiederherstellen (Strg+Umschalt+Z)"));
        emptyBlockButton.setTooltip(new Tooltip("41 Notenplätze frei lassen · an den Kanten in ganzen Plätzen anpassen · Enter"));
        Wiederholungszeichen.setTooltip(new Tooltip("Normalen Strich oder Wiederholungszeichen auswählen"));
        pauseStrokeButton.setTooltip(new Tooltip("Pausenstrich an der aktuellen Position einfügen"));
        addFreeTextButton.setTooltip(new Tooltip("Den Text aus dem Eingabefeld auf der Seite platzieren"));
        Speichern.setTooltip(new Tooltip("Die aktuelle Notenschrift als Datei speichern"));
        Laden.setTooltip(new Tooltip("Eine gespeicherte Notenschrift öffnen"));
        printGridPaneButton.setTooltip(new Tooltip("Drucken oder als PDF ausgeben – mit oder ohne Cis/Des-Auffüllung"));
        freeTextInput.setTooltip(new Tooltip("Text eingeben, der auf der Seite erscheinen soll"));

        for (Button noteButton : List.of(
                Cis_Des, D, Dis_Es, E, F, F_1, Fis_Ges, G, Gis_As,
                A, Ais_B, H, C1, Cis_Des1, D1, Dis_Es1, E1,
                Fis_Ges1, F1, G1, Gis_As1, A1)) {
            String keys = NOTE_KEYS.entrySet().stream()
                    .filter(entry -> entry.getValue().equals(noteButton.getText()))
                    .map(entry -> entry.getKey().getName()).sorted()
                    .collect(java.util.stream.Collectors.joining(" / "));
            String longShortcut = noteButton == C1 ? "Strg+1" : noteButton == F_1 ? "Strg+W" : "Strg";
            noteButton.setTooltip(new Tooltip("Taste: " + keys +
                    "\n" + longShortcut + ": lang · Alt: kurz · Umschalt: Oktav · Strg+Alt: feste" +
                    "\nLinksklick: einfügen · Rechtsklick: Varianten"));
        }
    }

    @FXML
    private void handleHelpAction(ActionEvent event) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Hilfe und Kontakt – " + AppInfo.NAME);
        dialog.setHeaderText("Bedienung und Kontakt – Version " + AppInfo.VERSION);
        if (helpButton.getScene() != null) {
            dialog.initOwner(helpButton.getScene().getWindow());
        }

        TextArea helpText = new TextArea("""
                %s
                Version: %s

                Bedienung – Schritt für Schritt

                Seite auswählen
                • Oben mit „Linke Seite“ oder „Rechte Seite“ die aktive Notenseite auswählen.
                • Neue Noten, Pausen, Wiederholungszeichen und Texte werden auf der aktiven Seite eingefügt.
                • Das aktuelle Element wird automatisch an der nächsten freien Position platziert.

                Noten einfügen
                • Einen Noten-Button mit der linken Maustaste anklicken, um die normale Note einzufügen.
                • Einen Noten-Button mit der rechten Maustaste anklicken, um eine Variante auszuwählen:
                  Lang (-), Kurz (•), Feste (f), Oktav (x) sowie Oktav + Lang oder Oktav + Kurz.
                • Nicht bei jeder Note stehen Oktav-Varianten zur Verfügung.
                • Noten-Buttons können auch mit gedrückter linker Maustaste auf die Seite gezogen werden.
                  Beim Ablegen auf der linken oder rechten Seitenhälfte wird diese Seite aktiv.
                • Wenn eine Note oder ein Wiederholungszeichen markiert ist, ersetzt ein Klick auf einen
                  Noten-Button das markierte Element beziehungsweise alle markierten Elemente.

                Noten mit der Tastatur schreiben
                • C = C1, D = D, E = E, F = F, G = G, A = A, H = H und B = Ais/B.
                • S = Cis/Des, R = Dis/Es, T = Fis/Ges, Z = Gis/As, V oder W = alternativer F-Griff (F_1).
                • Hohe Töne auf der Zahlenreihe:
                  1 = C1, 2 = Cis/Des1, 3 = D1, 4 = Dis/Es1, 5 = E1,
                  6 = F1, 7 = Fis/Ges1, 8 = G1, 9 = Gis/As1, 0 = A1.
                • Strg + Tontaste = lang; Alt + Tontaste = kurz; Umschalt + Tontaste = Oktav.
                • Für langes C1 gilt Strg+1, für langes F_1 gilt Strg+W. Strg+C und Strg+V kopieren und fügen ein.
                • Strg + Umschalt + Tontaste = Oktav lang; Alt + Umschalt + Tontaste = Oktav kurz.
                • Strg + Alt + Tontaste = feste. Nicht verfügbare Oktav-Varianten werden nicht eingefügt.
                • Beispiel: D schreibt D, Strg+D schreibt ein langes D, Alt+Umschalt+D ein kurzes Oktav-D.
                • Tastatureingaben hängen neue Noten an, auch wenn eine ältere Note markiert ist.
                • Pro Tastendruck entsteht eine Note. In Textfeldern gelten die normalen Texteingaben.

                Einen neuen Marsch beginnen
                • „Leerer Notenblock“ oder Enter fügt standardmäßig einen Leerblock mit 41 Notenplätzen ein.
                  Der nächste Marsch beginnt danach im folgenden Block.
                • Am Anfang eines Blocks wird direkt dieser Block frei gelassen.
                • Der Abstand bleibt beim Speichern, Laden und beim Auffüllen mit Cis/Des erhalten.
                • Die Größe lässt sich direkt am Leerblock mit − und + in einzelnen Notenplätzen ändern.
                  Rechtsklick bietet Schnellgrößen (1, 10, 20, 30, 41) und eine freie Eingabe.
                • An der linken oder rechten Kante ziehen ändert die Größe ebenfalls in ganzen Notenplätzen.
                  Wenn die Größe nicht mehr in die aktuelle Zeile passt, beginnt der Block geschlossen
                  in der nächsten Zeile. In der Mitte ziehen verschiebt den Block am Notenraster.
                • Leerblock anklicken und mit Backspace / Entf vollständig löschen. Mehrere Leerblöcke
                  lassen sich mit einem Auswahlrahmen markieren. Ohne Auswahl wird die letzte Eingabe gelöscht.

                Elemente markieren
                • Eine Note oder ein Wiederholungszeichen mit einem einfachen Linksklick markieren.
                • Ein erneuter Linksklick auf das bereits markierte Element hebt die Auswahl wieder auf.
                • Mehrere Elemente markieren: In einem freien Bereich der Notenseite die linke Maustaste
                  drücken, gedrückt halten und ein Auswahlrechteck über die gewünschten Elemente ziehen.
                  Erst beim Loslassen der linken Maustaste wird die Auswahl übernommen.
                • Ein Linksklick außerhalb der markierten Noten hebt die Auswahl auf und schließt das
                  Auswahlmenü. Ein Klick auf eine andere Note wählt diese Note aus.
                • Eine einzelne markierte Note kann mit gedrückter linker
                  Maustaste an eine andere Position auf derselben oder der anderen Seite verschoben werden.
                • Alle Wiederholungszeichen lassen sich direkt am Zeichen oder Querstrich greifen und
                  an eine beliebige Position in der Notenfolge ziehen. Sie rasten am Notenraster ein.
                • Mehrere markierte Noten und Wiederholungszeichen können gemeinsam an die
                  Cursorposition auf derselben oder der anderen Seite verschoben werden.
                • Mit einem Rechtsklick auf ein markiertes Element öffnet sich das Auswahlmenü.
                  Dort stehen „Auswahl aufheben“ und „Ausgewählte Elemente löschen“ zur Verfügung.

                Bögen einfügen
                • Mindestens zwei Noten auf derselben Seite markieren. Mit Strg+Klick kannst du einzelne
                  Noten aus verschiedenen Zeilen auswählen. Auf dem Mac geht das auch mit ⌘+Klick.
                • Mit der rechten Maustaste auf eine markierte Note klicken und „Bogen über Auswahl“ wählen.
                • Am Zeilenende wird der Bogen in der nächsten Notenzeile fortgesetzt.
                • Einen Bogen anklicken und mit + oder − seine Wölbung und den Abstand zu den Noten ändern.
                  Das geht auch am Ziffernblock.
                • Einen Bogen anklicken und mit Backspace oder Entf löschen. Im Rechtsklick-Menü geht das mit „Bogen löschen“.

                Notenmikrofon
                • Oben rechts auf dem Blatt startet der rote Kreis das Mikrofon. Zum Stoppen auf das Quadrat klicken.
                • Mikrofon und Instrument lassen sich in der Seitenleiste einstellen.

                Wiederholungszeichen und Pausenstrich
                • „Wiederholungszeichen“ anklicken und eine Variante auswählen:
                  Normaler Strich |, Doppelstrich ||, Gestrichelter Strich ⋮,
                  Wiederholungsanfang (┌), zweiter Wiederholungsteil (T) oder Wiederholungsende (┐).
                • Das Menü zeigt zu jedem Zeichen ein Vorschaubild.
                • Ohne Auswahl wird das Zeichen an der nächsten freien Position eingefügt.
                  Bei einer Auswahl ersetzt es die markierten Noten oder Zeichen.
                • „Pausenstrich“ fügt einen Pausenstrich an der aktuellen Einfügeposition ein.
                • Einen markierten Pausenstrich mit gedrückter linker Maustaste zu einer Note ziehen:
                  In ihrer Nähe rastet er ein.
                • Rechtsklick auf den Pausenstrich und „Pausenstrich frei platzieren“ wählen,
                  dann mit der linken Maustaste an eine beliebige Stelle der Seite ziehen.
                • Ein Pausenstrich kann mit der rechten Maustaste und „Pausenstrich löschen“ entfernt werden.
                • Den Button „Wiederholungszeichen“ auf die Seite ziehen, um einen Wiederholungsanfang
                  an der Zeigerposition im Notenraster einzufügen. Der Pausenstrich kann ebenfalls auf die Seite gezogen werden.

                Freien Text verwenden
                • Text in „Freien Text eingeben“ schreiben und „Text auf Seite einfügen“ anklicken.
                • Der Text wird auf der aktiven Seite platziert.
                • Einen Text mit gedrückter linker Maustaste an eine andere Stelle ziehen und dort loslassen.
                • Mit der rechten Maustaste auf einen Text klicken, um die Schriftgröße zu ändern
                  oder „Text löschen“ auszuwählen.

                Kopfzeilen ausfüllen
                • In den beiden Kreisen können Buchstaben eingetragen werden.
                • In den beiden langen Feldern können zum Beispiel Marschnamen eingetragen werden.
                • Die Eingaben werden zusammen mit der Notenschrift gespeichert und gedruckt.

                Löschen
                • Markierte Elemente lassen sich über das Rechtsklick-Menü löschen.
                • Backspace und Entf löschen markierte Noten, Bögen, Pausenstriche, Wiederholungszeichen oder Freitext.
                • Ein Wiederholungszeichen am Griff direkt anklicken. Backspace und Entf entfernen dann das Zeichen.
                  Ohne Auswahl löschen sie die letzte Eingabe der aktiven Seite,
                  auch einen Pausenstrich an der aktuellen Position.
                  In Textfeldern löschen diese Tasten nur Text.
                • Escape hebt eine Auswahl auf, ohne Elemente zu löschen.

                Blöcke kopieren
                • Unter „Weitere Aktionen“ öffnet „1. Flöte → 3. Flöte (Oktave tiefer)“ eine Vorschau.
                  Dort kannst du Töne ändern und die Einfügestelle auf der rechten Seite auswählen.
                • Einen Auswahlrahmen mit gedrückter linker Maustaste um die gewünschten Elemente ziehen.
                • Rechtsklick → „Block kopieren“ oder Strg+C kopiert die Auswahl.
                • Strg+V fügt sie am Ende der aktiven Seite ein, auch in einem anderen NotesWriter-Fenster.
                  Vollständig ausgewählte Bögen werden mit eingefügt.
                • Leerblock anvisieren oder markieren und mit Tastatur +/− (auch Numpad) vergrößern oder verkleinern.

                Speichern, Laden und Drucken
                • „Neues Fenster öffnen“ unter „Weitere Aktionen“ startet eine eigene Instanz mit leerem Dokument.
                • „Speichern“ ergänzt die Endung .sz und bewahrt Seiten und genaue Rasterpositionen.
                • Ältere Dateien ohne Endung können über „Laden“ → „Alle Dateien“ geöffnet werden.
                • „Laden“ bietet „Alle Noten überschreiben“ oder „Noten hinzufügen“ an.
                • Beim Überschreiben werden beide Seiten geleert und anschließend die Datei geladen.
                • Beim Hinzufügen werden die Inhalte der Datei zu den vorhandenen Noten ergänzt.
                • „Drucken / PDF exportieren“ bietet „Leerstellen beibehalten“ und „Mit Cis/Des auffüllen“.
                • Eingefügte Leerblöcke bleiben immer frei. Die gespeicherte Notenfolge wird nicht verändert.
                • Im anschließenden Druckdialog kann ein PDF-Drucker gewählt werden. Ausgabe: A4 quer.

                Kontakt
                Erstellt und gebaut von Schlieri97.
                """.formatted(AppInfo.NAME, AppInfo.VERSION));
        helpText.setEditable(false);
        helpText.setWrapText(true);
        helpText.setPrefRowCount(36);
        helpText.setPrefColumnCount(76);
        helpText.setStyle("-fx-font-size: 14px;");

        dialog.getDialogPane().setContent(helpText);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.showAndWait();
    }

    /**
     * Seite und Noten liegen in einer gemeinsamen, festen Seitenfläche.
     * Nur diese Fläche wird an den verfügbaren Platz angepasst; dadurch
     * behalten die Noten ihre Position relativ zur Seite.
     */
    private void setupResponsivePage() {
        pageCanvas.resize(PAGE_WIDTH, PAGE_HEIGHT);

        var pageScale = Bindings.createDoubleBinding(() -> {
            double availableWidth = printArea.getWidth();
            double availableHeight = printArea.getHeight();

            if (availableWidth <= 0 || availableHeight <= 0) {
                return 1.0;
            }

            return Math.min(availableWidth / PAGE_WIDTH, availableHeight / PAGE_HEIGHT);
        }, printArea.widthProperty(), printArea.heightProperty());

        pageContent.scaleXProperty().bind(pageScale);
        pageContent.scaleYProperty().bind(pageScale);
    }

    private void setupPageTextFields() {
        pageCanvas.setOnContextMenuRequested(event -> {
            if (hasBlockSelection() || hasCopiedBlock()) {
                showSelectionContextMenu(event.getScreenX(), event.getScreenY());
                event.consume();
            }
        });
        leftCircleText.setPromptText("Buchstabe");
        rightCircleText.setPromptText("Buchstabe");
        leftMarchText.setPromptText("Marschname");
        rightMarchText.setPromptText("Marschname");

        for (TextField field : List.of(leftCircleText, rightCircleText, leftMarchText, rightMarchText)) {
            // Die Kopfzeilenfelder müssen vor den vollflächigen Zeichenebenen liegen.
            field.toFront();
            field.setFocusTraversable(true);
            field.textProperty().addListener((observable, oldValue, newValue) -> recordPageTextEdit(field, oldValue));
            field.setOnMousePressed(event -> field.requestFocus());
            field.setOnAction(event -> field.getParent().requestFocus());
            applyPageHeadingSize(field, defaultPageHeadingSize(field));
            installPageHeadingContextMenu(field);
        }

        // Die leere Overlay-Fläche darf keine Klicks auf darunterliegende Felder abfangen.
        annotationOverlay.setPickOnBounds(false);
    }

    private int defaultPageHeadingSize(TextField field) {
        return field == leftCircleText || field == rightCircleText
                ? DEFAULT_CIRCLE_FONT_SIZE : DEFAULT_MARCH_FONT_SIZE;
    }

    private int pageHeadingSize(TextField field) {
        return pageHeadingSizes.getOrDefault(field, defaultPageHeadingSize(field));
    }

    private void installPageHeadingContextMenu(TextField field) {
        ContextMenu menu = new ContextMenu();
        registerContextMenuEscape(menu);
        Menu sizeMenu = new Menu("Schriftgröße");
        for (int size : List.of(12, 14, 18, 22, 24, 30, 36, 48)) {
            MenuItem option = new MenuItem();
            option.setUserData(size);
            option.setOnAction(event -> setPageHeadingSize(field, size));
            sizeMenu.getItems().add(option);
        }
        MenuItem customSize = new MenuItem("Andere Größe …");
        customSize.setOnAction(event -> {
            TextInputDialog dialog = new TextInputDialog(String.valueOf(pageHeadingSize(field)));
            dialog.setTitle("Schriftgröße ändern");
            dialog.setHeaderText("Schriftgröße für diesen Seitentitel (8–72 pt)");
            dialog.setContentText("Größe:");
            dialog.showAndWait().ifPresent(value -> {
                try {
                    setPageHeadingSize(field, Integer.parseInt(value.trim()));
                } catch (NumberFormatException ignored) {
                    keyboardStatus.setText("Bitte eine ganze Zahl zwischen 8 und 72 eingeben.");
                }
            });
        });
        sizeMenu.getItems().add(customSize);

        MenuItem cut = new MenuItem("Ausschneiden");
        cut.setOnAction(event -> field.cut());
        MenuItem copy = new MenuItem("Kopieren");
        copy.setOnAction(event -> field.copy());
        MenuItem paste = new MenuItem("Einfügen");
        paste.setOnAction(event -> field.paste());
        MenuItem selectAll = new MenuItem("Alles auswählen");
        selectAll.setOnAction(event -> field.selectAll());
        menu.getItems().addAll(sizeMenu, new SeparatorMenuItem(),
                cut, copy, paste, selectAll);
        menu.setOnShowing(event -> {
            if (activeContextMenu != null && activeContextMenu != menu) activeContextMenu.hide();
            activeContextMenu = menu;
            for (MenuItem item : sizeMenu.getItems()) {
                if (item.getUserData() instanceof Integer size) {
                    item.setText(size + " pt" + (pageHeadingSize(field) == size ? " ✓" : ""));
                }
            }
            cut.setDisable(field.getSelectedText().isEmpty());
            copy.setDisable(field.getSelectedText().isEmpty());
        });
        menu.setOnHidden(event -> {
            if (activeContextMenu == menu) activeContextMenu = null;
        });
        field.setContextMenu(menu);
    }

    private void setPageHeadingSize(TextField field, int fontSize) {
        if (fontSize < 8 || fontSize > 72) {
            keyboardStatus.setText("Bitte eine Schriftgröße zwischen 8 und 72 pt eingeben.");
            return;
        }
        if (pageHeadingSize(field) == fontSize) return;
        markDocumentDirty();
        applyPageHeadingSize(field, fontSize);
    }

    private void applyPageHeadingSize(TextField field, int fontSize) {
        pageHeadingSizes.put(field, fontSize);
        field.setStyle(field.getStyle().replaceFirst("-fx-font-size\\s*:\\s*\\d+px",
                "-fx-font-size: " + fontSize + "px"));
        double originalHeight = field == leftCircleText || field == rightCircleText ? 52 : 36;
        double originalY = field == leftCircleText || field == rightCircleText ? 38 : 43;
        double height = Math.max(originalHeight, fontSize * 1.5 + 8);
        field.setPrefHeight(height);
        field.setMaxHeight(height);
        field.setLayoutY(originalY - (height - originalHeight) / 2);
    }

    private Map<TextField, String> hidePromptTextsForPrinting() {
        Map<TextField, String> prompts = new LinkedHashMap<>();
        for (TextField field : List.of(leftCircleText, rightCircleText, leftMarchText, rightMarchText)) {
            prompts.put(field, field.getPromptText());
            field.setPromptText("");
        }
        return prompts;
    }

    private void restorePromptTexts(Map<TextField, String> prompts) {
        prompts.forEach(TextField::setPromptText);
    }

    @FXML
    private void handleAddFreeTextAction(ActionEvent event) {
        String value = freeTextInput.getText() == null ? "" : freeTextInput.getText().trim();
        if (value.isEmpty()) {
            return;
        }
        addTextAnnotation(value, defaultAnnotationPosition());
        freeTextInput.clear();
    }

    private void addTextAnnotation(String value, Point2D position) {
        addTextAnnotation(value, position, 18);
    }

    private void addTextAnnotation(String value, Point2D position, int fontSize) {
        markDocumentDirty();
        Text text = new Text(value);
        text.setFont(Font.font("Arial", FontWeight.BOLD, fontSize));
        text.setFill(Color.BLACK);
        text.setLayoutX(position.getX());
        text.setLayoutY(position.getY());
        text.setUserData("TEXT|" + encodeText(value));
        installTextDragHandler(text);
        installTextContextMenu(text);
        annotationOverlay.getChildren().add(text);
        textAnnotations.add(new PageTextAnnotation(activeGridPane, text));
    }

    private Point2D defaultAnnotationPosition() {
        Node previous = findGridSlotNode(activeGridPane, columnOffset - 1, rowOffset);
        if (previous != null) {
            Bounds bounds = previous.getBoundsInParent();
            Point2D point = activeGridPane.localToParent(bounds.getMinX(), bounds.getMinY() - 12);
            return new Point2D(point.getX(), Math.max(16, point.getY()));
        }
        double x = activeGridPane == Gridpane1 ? 80 : 710;
        return new Point2D(x, 96);
    }

    private void installTextDragHandler(Text text) {
        double[] grabOffset = new double[2];
        text.setOnMousePressed(event -> {
            if (event.getButton() != MouseButton.PRIMARY) {
                return;
            }
            draggingTextHistoryRecorded = false;
            selectTextAnnotation(text);
            Point2D point = annotationOverlay.sceneToLocal(event.getSceneX(), event.getSceneY());
            text.setUserData("TEXT|" + encodeText(text.getText()));
            grabOffset[0] = point.getX() - text.getLayoutX();
            grabOffset[1] = point.getY() - text.getLayoutY();
            event.consume();
        });
        text.setOnMouseDragged(event -> {
            if (!event.isPrimaryButtonDown()) {
                return;
            }
            if (!draggingTextHistoryRecorded) {
                markDocumentDirty();
                draggingTextHistoryRecorded = true;
            }
            Point2D point = annotationOverlay.sceneToLocal(event.getSceneX(), event.getSceneY());
            double offsetX = grabOffset[0];
            double offsetY = grabOffset[1];
            double x = point.getX() - offsetX;
            double y = point.getY() - offsetY;
            double width = text.getLayoutBounds().getWidth();
            text.setLayoutX(Math.max(4, Math.min(PAGE_WIDTH - width - 4, x)));
            text.setLayoutY(Math.max(16, Math.min(PAGE_HEIGHT - 4, y)));
            event.consume();
        });
        text.setOnMouseReleased(event -> {
            if (event.getButton() != MouseButton.PRIMARY) {
                return;
            }
            for (PageTextAnnotation annotation : textAnnotations) {
                if (annotation.text == text) {
                    annotation.grid = text.getLayoutX() < PAGE_WIDTH / 2 ? Gridpane1 : Gridpane2;
                }
            }
            draggingTextHistoryRecorded = false;
            event.consume();
        });
        text.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) {
                editTextAnnotation(text);
                event.consume();
            }
        });
    }

    private void editTextAnnotation(Text text) {
        TextInputDialog dialog = new TextInputDialog(text.getText());
        dialog.setTitle("Freitext bearbeiten");
        dialog.setHeaderText("Text auf der Notenseite ändern");
        dialog.setContentText("Text:");
        dialog.showAndWait().ifPresent(value -> setTextAnnotationText(text, value));
    }

    private void setTextAnnotationText(Text text, String value) {
        if (value == null || value.isBlank()) {
            keyboardStatus.setText("Der Freitext darf nicht leer sein.");
            return;
        }
        if (text.getText().equals(value)) return;
        markDocumentDirty();
        text.setText(value);
        text.setUserData("TEXT|" + encodeText(value));
        text.setLayoutX(Math.max(4, Math.min(text.getLayoutX(),
                PAGE_WIDTH - text.getLayoutBounds().getWidth() - 4)));
    }

    private void installTextContextMenu(Text text) {
        text.setOnContextMenuRequested(event -> {
            if (selectedTextAnnotations.contains(text) && hasBlockSelection()
                    && (selectedEmptyBlocks.size() + selectedNoteContainers.size()
                        + selectedPauseMarkers.size() + selectedTextAnnotations.size() > 1)) {
                showSelectionContextMenu(event.getScreenX(), event.getScreenY());
                event.consume();
                return;
            }
            if (activeContextMenu != null) {
                activeContextMenu.hide();
            }

            ContextMenu menu = new ContextMenu();
            registerContextMenuEscape(menu);
            Menu sizeMenu = new Menu("Schriftgröße");
            for (int size : List.of(12, 14, 18, 24, 30, 36, 48)) {
                MenuItem option = new MenuItem(size + " pt" +
                        (Math.round(text.getFont().getSize()) == size ? " ✓" : ""));
                option.setOnAction(actionEvent -> setTextAnnotationSize(text, size));
                sizeMenu.getItems().add(option);
            }
            MenuItem customSize = new MenuItem("Andere Größe …");
            customSize.setOnAction(actionEvent -> {
                TextInputDialog dialog = new TextInputDialog(
                        String.valueOf(Math.round(text.getFont().getSize())));
                dialog.setTitle("Schriftgröße ändern");
                dialog.setHeaderText("Schriftgröße für diesen Text (8–72 pt)");
                dialog.setContentText("Größe:");
                dialog.showAndWait().ifPresent(value -> {
                    try {
                        setTextAnnotationSize(text, Integer.parseInt(value.trim()));
                    } catch (NumberFormatException ignored) {
                        keyboardStatus.setText("Bitte eine ganze Zahl zwischen 8 und 72 eingeben.");
                    }
                });
            });
            sizeMenu.getItems().add(customSize);
            MenuItem delete = new MenuItem("Text löschen");
            delete.setOnAction(actionEvent -> removeTextAnnotation(text));
            menu.getItems().addAll(sizeMenu, new SeparatorMenuItem(), delete);
            activeContextMenu = menu;
            menu.setOnHidden(hiddenEvent -> {
                if (activeContextMenu == menu) {
                    activeContextMenu = null;
                }
            });
            menu.show(text, event.getScreenX(), event.getScreenY());
            event.consume();
        });
    }

    private void setTextAnnotationSize(Text text, int fontSize) {
        if (fontSize < 8 || fontSize > 72) {
            keyboardStatus.setText("Bitte eine Schriftgröße zwischen 8 und 72 pt eingeben.");
            return;
        }
        if (Math.round(text.getFont().getSize()) == fontSize) return;
        markDocumentDirty();
        text.setFont(Font.font("Arial", FontWeight.BOLD, fontSize));
        text.setLayoutX(Math.max(4, Math.min(text.getLayoutX(),
                PAGE_WIDTH - text.getLayoutBounds().getWidth() - 4)));
    }

    private void removeTextAnnotation(Text text) {
        textAnnotations.removeIf(annotation -> {
            if (annotation.text == text) {
                markDocumentDirty();
                annotationOverlay.getChildren().remove(text);
                return true;
            }
            return false;
        });
        selectedTextAnnotations.remove(text);
    }

    private void removeSelectedTextAnnotations() {
        if (selectedTextAnnotations.isEmpty()) return;
        markDocumentDirty();
        textAnnotations.removeIf(annotation -> selectedTextAnnotations.contains(annotation.text));
        annotationOverlay.getChildren().removeAll(selectedTextAnnotations);
        selectedTextAnnotations.clear();
    }

    private void selectTextAnnotation(Text text) {
        clearNoteSelection();
        clearNonNoteSelection();
        addTextAnnotationToSelection(text);
    }

    private void addTextAnnotationToSelection(Text text) {
        selectedTextAnnotations.add(text);
        text.setFill(Color.web("#C62828"));
    }

    private void selectSlur(Path path) {
        clearNoteSelection();
        clearNonNoteSelection();
        pageCanvas.requestFocus();
        selectedSlurPath = path;
        path.setStroke(Color.web("#C62828"));
        path.setEffect(new DropShadow(6, Color.web("#C62828", 0.9)));
        keyboardStatus.setText("Bogen markiert. Wölbung und Notenabstand mit + oder − ändern.");
    }

    private void selectPauseMarker(PauseMarker marker) {
        clearNoteSelection();
        clearNonNoteSelection();
        selectedPauseMarkers.add(marker);
        marker.line.setStroke(Color.web("#C62828"));
        marker.line.setEffect(new DropShadow(6, Color.web("#C62828", 0.9)));
    }

    private void clearNonNoteSelection() {
        for (Text text : selectedTextAnnotations) text.setFill(Color.BLACK);
        if (selectedSlurPath != null) {
            selectedSlurPath.setStroke(Color.BLACK);
            selectedSlurPath.setEffect(null);
        }
        if (selectedAttachedRepeat != null) selectedAttachedRepeat.setEffect(null);
        for (PauseMarker marker : selectedPauseMarkers) {
            marker.line.setStroke(Color.BLACK);
            marker.line.setEffect(null);
        }
        selectedTextAnnotations.clear();
        selectedSlurPath = null;
        selectedAttachedRepeat = null;
        selectedPauseMarkers.clear();
        selectedEmptyBlocks.clear();
        for (Node guide : emptyBlockOverlay.getChildren()) guide.setEffect(null);
    }

    @FXML
    private void handleAddSlurAction(ActionEvent event) {
        if (selectedNoteContainers.size() < 2 ||
                selectedNoteContainers.stream().anyMatch(this::isRepeatMarker)) {
            updateSlurSelectionLabel("Mindestens zwei Noten auswählen.");
            return;
        }

        GridPane grid = findNoteGrid(selectedNoteContainers.get(0));
        if (grid == null || selectedNoteContainers.stream().anyMatch(note -> findNoteGrid(note) != grid)) {
            updateSlurSelectionLabel("Der Bogen muss auf einer Seite liegen.");
            return;
        }

        List<NoteSlot> slots = selectedNoteContainers.stream()
                .map(note -> new NoteSlot(GridPane.getColumnIndex(note), GridPane.getRowIndex(note)))
                .filter(slot -> slot.column() >= 0 && slot.row() >= 0)
                .distinct()
                .sorted(Comparator.comparingInt(NoteSlot::row).thenComparingInt(NoteSlot::column))
                .toList();

        Path path = createSlurPath(grid, slots, 0);
        if (path.getElements().isEmpty()) {
            updateSlurSelectionLabel("Die Auswahl enthält keine passende Notengruppe.");
            return;
        }

        markDocumentDirty();
        annotationOverlay.getChildren().add(path);
        slurAnnotations.add(new SlurAnnotation(grid, path, slots, 0));
        updateSlurSelectionLabel("Bogen eingefügt. Anklicken und mit + oder − Wölbung und Abstand ändern.");
        clearNoteSelection();
    }

    private Path createSlurPath(GridPane grid, List<NoteSlot> slots, int heightOffset) {
        Path path = new Path();
        Path hitPath = new Path();
        redrawSlur(grid, slots, heightOffset, path, hitPath);
        if (path.getElements().isEmpty()) return path;
        path.setFill(null);
        path.setStroke(Color.BLACK);
        path.setStrokeWidth(2.0);
        path.setCursor(Cursor.HAND);
        hitPath.setFill(null);
        hitPath.setStroke(Color.TRANSPARENT);
        hitPath.setStrokeWidth(14.0);
        hitPath.setPickOnBounds(false);
        EventHandler<MouseEvent> selectOrEdit = event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                selectSlur(path);
                event.consume();
            } else if (event.getButton() == MouseButton.SECONDARY) {
                showSlurContextMenu(path, event.getScreenX(), event.getScreenY());
                event.consume();
            }
        };
        path.setOnMouseClicked(selectOrEdit);
        hitPath.setOnMouseClicked(selectOrEdit);
        hitPath.setCursor(Cursor.HAND);
        slurHitTargets.put(path, hitPath);
        slurHitOverlay.getChildren().add(hitPath);
        return path;
    }

    private void redrawSlur(GridPane grid, List<NoteSlot> slots, int heightOffset, Path path, Path hitPath) {
        grid.applyCss();
        grid.layout();
        path.getElements().clear();
        hitPath.getElements().clear();

        Map<NoteSlot, Node> notes = new LinkedHashMap<>();
        for (SerializedGridToken entry : collectGridTokens(grid)) {
            if (isNoteToken(entry.token())) {
                notes.put(new NoteSlot(entry.column(), entry.row()), findGridSlotNode(grid, entry.column(), entry.row()));
            }
        }
        List<NoteSlot> anchors = slots.stream().filter(notes::containsKey).distinct()
                .sorted(Comparator.comparingInt(NoteSlot::row).thenComparingInt(NoteSlot::column)).toList();
        if (anchors.size() < 2) return;
        NoteSlot start = anchors.getFirst();
        NoteSlot end = anchors.getLast();
        Map<Integer, List<NoteSlot>> rows = new TreeMap<>();
        for (NoteSlot note : notes.keySet()) {
            if (note.row() >= start.row() && note.row() <= end.row()) {
                rows.computeIfAbsent(note.row(), ignored -> new ArrayList<>()).add(note);
            }
        }
        double leftEdge = grid == Gridpane1 ? 4 : PAGE_WIDTH / 2 + 4;
        double rightEdge = grid == Gridpane1 ? PAGE_WIDTH / 2 - 4 : PAGE_WIDTH - 4;
        double noteGap = Math.max(2, 4 + heightOffset / 2.0);
        for (var row : rows.entrySet()) {
            boolean incoming = row.getKey() != start.row();
            boolean outgoing = row.getKey() != end.row();
            Point2D first = slurAnchor(grid, notes.get(incoming ? row.getValue().getFirst() : start), noteGap);
            Point2D last = slurAnchor(grid, notes.get(outgoing ? row.getValue().getLast() : end), noteGap);
            double x1 = incoming ? Math.max(leftEdge, first.getX() - SLUR_CONTINUATION) : first.getX();
            double x2 = outgoing ? Math.min(rightEdge, last.getX() + SLUR_CONTINUATION) : last.getX();
            double span = Math.max(1, x2 - x1);
            double height = Math.clamp(span * 0.14, 10, 22) + heightOffset;
            double archY = Math.min(first.getY(), last.getY()) - height;
            double y1 = incoming ? archY + height * 0.45 : first.getY();
            double y2 = outgoing ? archY + height * 0.45 : last.getY();
            double controlY1 = incoming && !outgoing ? y1 : archY;
            double controlY2 = outgoing && !incoming ? y2 : archY;
            for (Path destination : List.of(path, hitPath)) {
                destination.getElements().addAll(new MoveTo(x1, y1),
                        new CubicCurveTo(x1 + span * 0.28, controlY1, x2 - span * 0.28, controlY2, x2, y2));
            }
        }
    }

    private Point2D slurAnchor(GridPane grid, Node note, double noteGap) {
        Bounds bounds = note.localToParent(note.getLayoutBounds());
        return grid.localToParent(bounds.getMinX() + bounds.getWidth() / 2, bounds.getMinY() - noteGap);
    }

    private void restoreSlur(GridPane grid, List<NoteSlot> slots, int heightOffset) {
        Path path = createSlurPath(grid, slots, heightOffset);
        if (path.getElements().isEmpty()) return;
        annotationOverlay.getChildren().add(path);
        slurAnnotations.add(new SlurAnnotation(grid, path, slots, heightOffset));
    }

    private static int clampSlurHeight(int offset) {
        return Math.clamp(offset, MIN_SLUR_HEIGHT_OFFSET, MAX_SLUR_HEIGHT_OFFSET);
    }

    private void resizeSlur(Path path, int delta) {
        for (SlurAnnotation slur : slurAnnotations) {
            if (slur.path != path) continue;
            int height = clampSlurHeight(slur.heightOffset + delta);
            if (height == slur.heightOffset) return;
            markDocumentDirty();
            slur.heightOffset = height;
            redrawSlur(slur.grid, slur.slots, height, path, slurHitTargets.get(path));
            keyboardStatus.setText("Wölbung und Notenabstand geändert. Mit + oder − weiter anpassen.");
            return;
        }
    }

    private void removeSlurVisuals(Path path) {
        annotationOverlay.getChildren().remove(path);
        Path hitPath = slurHitTargets.remove(path);
        if (hitPath != null) slurHitOverlay.getChildren().remove(hitPath);
    }

    private void showSlurContextMenu(Path path, double screenX, double screenY) {
        if (activeContextMenu != null) {
            activeContextMenu.hide();
        }

        ContextMenu menu = new ContextMenu();
        registerContextMenuEscape(menu);
        MenuItem higher = new MenuItem("Bogen höher (+)");
        higher.setOnAction(event -> {
            selectSlur(path);
            resizeSlur(path, SLUR_HEIGHT_STEP);
        });
        MenuItem lower = new MenuItem("Bogen flacher (−)");
        lower.setOnAction(event -> {
            selectSlur(path);
            resizeSlur(path, -SLUR_HEIGHT_STEP);
        });
        MenuItem delete = new MenuItem("Bogen löschen");
        delete.setOnAction(event -> deleteSlur(path));
        menu.getItems().addAll(higher, lower, new SeparatorMenuItem(), delete);
        activeContextMenu = menu;
        menu.setOnHidden(event -> activeContextMenu = null);
        menu.show(annotationOverlay, screenX, screenY);
    }

    private void deleteSlur(Path path) {
        if (slurAnnotations.stream().anyMatch(annotation -> annotation.path == path)) {
            markDocumentDirty();
        }
        slurAnnotations.removeIf(annotation -> annotation.path == path);
        removeSlurVisuals(path);
        if (selectedSlurPath == path) {
            selectedSlurPath = null;
        }
    }

    private void updateSlurSelectionLabel(String message) {
        if (slurSelectionLabel != null) {
            slurSelectionLabel.setText(message);
        } else {
            keyboardStatus.setText(message);
        }
    }

    private void setupDragAndDrop() {
        List<Button> noteButtons = List.of(
                Cis_Des, D, Dis_Es, E, F, F_1, Fis_Ges, G, Gis_As,
                A, Ais_B, H, C1, Cis_Des1, D1, Dis_Es1, E1,
                Fis_Ges1, F1, G1, Gis_As1, A1
        );

        for (Button button : noteButtons) {
            installDragSource(button, "NOTE|" + button.getText() + "|NORMAL");
        }
        installDragSource(Wiederholungszeichen, "SPECIAL|REPEAT_START");
        installDragSource(pauseStrokeButton, "SPECIAL|PAUSE");

        pageCanvas.setOnDragOver(event -> {
            Dragboard dragboard = event.getDragboard();
            if (isSupportedDrag(dragboard)) {
                TransferMode mode = dragboard.getString().startsWith("MOVE|")
                        ? TransferMode.MOVE : TransferMode.COPY;
                event.acceptTransferModes(mode);
            }
            event.consume();
        });

        pageCanvas.setOnDragDropped(event -> {
            boolean completed = dropElement(event);
            event.setDropCompleted(completed);
            event.consume();
        });
    }

    private void installDragSource(Node source, String payload) {
        source.setOnDragDetected(event -> {
            Dragboard dragboard = source.startDragAndDrop(TransferMode.COPY);
            ClipboardContent content = new ClipboardContent();
            content.putString(payload);
            dragboard.setContent(content);
            event.consume();
        });
    }

    private void setupMouseSelection() {
        pageCanvas.setFocusTraversable(true);
        selectionRectangle = new Rectangle();
        selectionRectangle.setManaged(false);
        selectionRectangle.setMouseTransparent(true);
        selectionRectangle.setFill(Color.web("#C62828", 0.12));
        selectionRectangle.setStroke(Color.web("#C62828", 0.9));
        selectionRectangle.setStrokeWidth(2.0);
        selectionRectangle.setVisible(false);
        pageCanvas.getChildren().add(selectionRectangle);

        // Klicks außerhalb heben die Auswahl auf. Notenbuttons behalten sie,
        // damit ihre anschließende Klickaktion die markierte Note ersetzen kann.
        pageCanvas.sceneProperty().addListener((observable, oldScene, newScene) -> {
            pressedKeys.clear();
            if (oldScene != null) {
                oldScene.removeEventFilter(MouseEvent.MOUSE_PRESSED, selectionMouseHandler);
                oldScene.removeEventFilter(KeyEvent.KEY_PRESSED, keyPressedHandler);
                oldScene.removeEventFilter(KeyEvent.KEY_RELEASED, keyReleasedHandler);
            }
            if (newScene != null) {
                newScene.addEventFilter(MouseEvent.MOUSE_PRESSED, selectionMouseHandler);
                newScene.addEventFilter(KeyEvent.KEY_PRESSED, keyPressedHandler);
                newScene.addEventFilter(KeyEvent.KEY_RELEASED, keyReleasedHandler);
                newScene.windowProperty().addListener((obs, oldWindow, newWindow) -> {
                    if (newWindow != null) {
                        newWindow.focusedProperty().addListener((o, wasFocused, focused) -> pressedKeys.clear());
                    }
                });
            }
        });

        pageCanvas.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (isDescendantOf(event.getTarget(), microphoneOverlay)) return;
            if (event.getButton() == MouseButton.PRIMARY && !isTextInputTarget(event.getTarget())) {
                // Nach einer Beschriftung reicht ein Klick auf die Seite zum Weiterschreiben.
                pageCanvas.requestFocus();
            }
            if (event.getButton() == MouseButton.PRIMARY
                    && !isElementSelectionTarget(event.getTarget())
                    && !isPageTextFieldTarget(event.getTarget())) {
                selectionStart = pageCanvas.sceneToLocal(event.getSceneX(), event.getSceneY());
                draggingSelection = false;
            }
        });

        // Repeat bars may visually overlap the next fingering. Give a real
        // note hit priority on click so selecting that note never selects the
        // repeat marker behind it.
        pageCanvas.addEventFilter(MouseEvent.MOUSE_CLICKED, event -> {
            if (event.getButton() != MouseButton.PRIMARY || !isRepeatSelectionTarget(event.getTarget())) {
                return;
            }
            for (GridPane grid : List.of(Gridpane1, Gridpane2)) {
                for (Node node : grid.getChildren()) {
                    if (node instanceof StackPane note && isSelectableContainer(note)
                            && !isRepeatMarker(note) && !EMPTY_BLOCK.equals(note.getUserData())
                            && noteFingeringContains(note, grid, event.getSceneX(), event.getSceneY())) {
                        selectClickedNote(note, grid, event);
                        event.consume();
                        return;
                    }
                }
            }
        });

        pageCanvas.addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> {
            if (selectionStart == null || !event.isPrimaryButtonDown()) {
                return;
            }

            Point2D point = pageCanvas.sceneToLocal(event.getSceneX(), event.getSceneY());
            double width = Math.abs(point.getX() - selectionStart.getX());
            double height = Math.abs(point.getY() - selectionStart.getY());
            if (!draggingSelection && (width > 6 || height > 6)) {
                draggingSelection = true;
                clearNoteSelection();
            }
            if (draggingSelection) {
                updateSelectionRectangle(point.getX(), point.getY());
                event.consume();
            }
        });

        pageCanvas.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            if (event.getButton() == MouseButton.PRIMARY && draggingSelection) {
                Point2D point = pageCanvas.sceneToLocal(event.getSceneX(), event.getSceneY());
                selectNotesInRectangle(currentSelectionBounds(point.getX(), point.getY()));
                selectionRectangle.setVisible(false);
                event.consume();
            }
            selectionStart = null;
            draggingSelection = false;
        });
    }

    private void clearSelectionWhenClickedOutsideNotes(MouseEvent event) {
        if (event.getButton() == MouseButton.PRIMARY && activeContextMenu != null) {
            activeContextMenu.hide();
        }
        if (event.getButton() == MouseButton.PRIMARY
                && !isElementSelectionTarget(event.getTarget())
                && !isDescendantOf(event.getTarget(), microphoneOverlay)
                && !isNoteInputButtonTarget(event.getTarget())) {
            clearAllSelection();
        }
    }

    private void registerContextMenuEscape(ContextMenu menu) {
        menu.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                menu.hide();
                clearAllSelection();
                event.consume();
            }
        });
    }

    private boolean isNoteInputButtonTarget(Object target) {
        if (!(target instanceof Node node)) return false;
        while (node != null) {
            if (noteInputButtons.contains(node)) return true;
            node = node.getParent();
        }
        return false;
    }

    private void handleNoteKeyPressed(KeyEvent event) {
        KeyCode code = event.getCode();
        boolean clipboardShortcut = (event.isControlDown() || event.isShortcutDown())
                && !event.isAltDown() && !event.isShiftDown() && (code == KeyCode.C || code == KeyCode.V);
        if (event.isMetaDown() && !clipboardShortcut) return;
        if (code == KeyCode.Z && event.isControlDown() && !event.isAltDown()
                && !isDescendantOf(event.getTarget(), freeTextInput)) {
            event.consume();
            if (pressedKeys.add(code)) {
                if (event.isShiftDown()) handleRedoAction(null);
                else handleUndoAction(null);
            }
            return;
        }
        if (isTextInputTarget(event.getTarget())) return;
        if (code == KeyCode.ESCAPE && (!selectedNoteContainers.isEmpty()
                || !selectedEmptyBlocks.isEmpty()
                || !selectedPauseMarkers.isEmpty() || !selectedTextAnnotations.isEmpty()
                || selectedSlurPath != null || selectedAttachedRepeat != null || activeContextMenu != null)) {
            if (activeContextMenu != null) activeContextMenu.hide();
            clearAllSelection();
            event.consume();
            return;
        }
        if (activeContextMenu != null && activeContextMenu.isShowing()) return;
        if (clipboardShortcut) {
            event.consume();
            if (pressedKeys.add(code)) {
                if (code == KeyCode.C) copySelectedBlock();
                else pasteCopiedBlock();
            }
            return;
        }
        boolean increase = code == KeyCode.ADD || code == KeyCode.PLUS
                || (code == KeyCode.EQUALS && event.isShiftDown());
        boolean decrease = code == KeyCode.SUBTRACT || code == KeyCode.MINUS;
        if (!event.isControlDown() && !event.isAltDown() && (increase || decrease)) {
            if (selectedSlurPath != null) {
                event.consume();
                resizeSlur(selectedSlurPath, increase ? SLUR_HEIGHT_STEP : -SLUR_HEIGHT_STEP);
                return;
            }
            StackPane owner = hoveredEmptyBlock != null ? hoveredEmptyBlock
                    : selectedEmptyBlocks.stream().findFirst().orElse(null);
            if (owner != null) {
                event.consume();
                resizeEmptyBlock(owner, emptyBlockSize(owner) + (increase ? 1 : -1));
                return;
            }
        }
        String note = NOTE_KEYS.get(code);
        boolean plainKey = !event.isControlDown() && !event.isAltDown() && !event.isShiftDown();
        boolean delete = plainKey && (code == KeyCode.DELETE || code == KeyCode.BACK_SPACE);
        boolean emptyBlock = plainKey && code == KeyCode.ENTER;
        if (note == null && !delete && !emptyBlock) {
            return;
        }
        event.consume();
        // Noten und Leerblöcke bleiben einmalig; gehaltenes Löschen nutzt die
        // Tastenwiederholung des Betriebssystems.
        if (!pressedKeys.add(code) && !delete) {
            return;
        }
        if (delete) {
            if (selectedSlurPath != null) {
                deleteSlur(selectedSlurPath);
            } else if (selectedAttachedRepeat != null) {
                changeAttachedRepeat((StackPane) selectedAttachedRepeat.getParent(), null);
            } else if (!selectedTextAnnotations.isEmpty()) {
                removeSelectedTextAnnotations();
            } else if (!selectedNoteContainers.isEmpty() || !selectedPauseMarkers.isEmpty()
                    || !selectedEmptyBlocks.isEmpty()) {
                deleteSelectedNotesAndCompact();
            } else {
                handleDeleteLastNoteAction(null);
            }
        } else if (emptyBlock) {
            handleEmptyBlockAction(null);
        } else {
            if (event.isShiftDown() && (NO_OKTAV_NOTES.contains(note)
                    || (event.isControlDown() && event.isAltDown()))) {
                keyboardStatus.setText("Für " + note.replace('_', '/') + " ist diese Oktav-Variante nicht verfügbar.");
                return;
            }
            NoteModifier modifier;
            if (event.isControlDown() && event.isAltDown()) {
                modifier = NoteModifier.FESTE;
            } else if (event.isControlDown()) {
                modifier = event.isShiftDown() ? NoteModifier.OKTAV_LANG : NoteModifier.LANG;
            } else if (event.isAltDown()) {
                modifier = event.isShiftDown() ? NoteModifier.OKTAV_KURZ : NoteModifier.KURZ;
            } else {
                modifier = event.isShiftDown() ? NoteModifier.OKTAV : NoteModifier.NORMAL;
            }
            if (rowOffset >= 119) {
                reportInsertionFailure("Diese Seite ist voll. Bitte die andere Seite wählen.");
                return;
            }
            clearAllSelection();
            addNote(note, modifier);
            keyboardStatus.setText("Eingefügt: " + note.replace('_', '/') + " · " + modifier.name().toLowerCase(Locale.GERMAN).replace('_', ' '));
        }
    }

    private boolean isDescendantOf(Object target, Node ancestor) {
        if (!(target instanceof Node node) || ancestor == null) return false;
        while (node != null) {
            if (node == ancestor) return true;
            node = node.getParent();
        }
        return false;
    }

    private boolean isTextInputTarget(Object target) {
        if (!(target instanceof Node node)) {
            return false;
        }
        while (node != null) {
            if (node instanceof TextInputControl || node instanceof ComboBoxBase<?> || node instanceof Spinner<?> || node instanceof Slider) {
                return true;
            }
            node = node.getParent();
        }
        return false;
    }

    private boolean isElementSelectionTarget(Object target) {
        if (!(target instanceof Node node)) {
            return false;
        }

        while (node != null) {
            if (node.getProperties().get(EMPTY_BLOCK_OWNER) instanceof StackPane) {
                return true;
            }
            if (node instanceof StackPane stackPane && isSelectableContainer(stackPane)) {
                return true;
            }
            if (node instanceof Text text && textAnnotations.stream()
                    .anyMatch(annotation -> annotation.text == text)) {
                return true;
            }
            if ((node instanceof Path path && slurAnnotations.stream()
                    .anyMatch(annotation -> annotation.path == path))
                    || slurHitTargets.containsValue(node)) {
                return true;
            }
            for (PauseMarker marker : pauseMarkers) {
                if (node == marker.line || node == marker.hitArea) return true;
            }
            node = node.getParent();
        }
        return false;
    }

    private boolean isRepeatSelectionTarget(Object target) {
        if (!(target instanceof Node node)) return false;
        while (node != null) {
            if (node instanceof StackPane stackPane && isRepeatMarker(stackPane)) return true;
            node = node.getParent();
        }
        return false;
    }

    private void clearAllSelection() {
        clearNoteSelection();
        clearNonNoteSelection();
    }

    private boolean isNoteSelectionTarget(Object target) {
        if (!(target instanceof Node node)) {
            return false;
        }

        while (node != null) {
            if (node instanceof StackPane stackPane && isSelectableContainer(stackPane)) {
                return true;
            }
            node = node.getParent();
        }
        return false;
    }

    private boolean isPageTextFieldTarget(Object target) {
        if (!(target instanceof Node node)) {
            return false;
        }

        while (node != null) {
            if (node == leftCircleText || node == rightCircleText
                    || node == leftMarchText || node == rightMarchText) {
                return true;
            }
            node = node.getParent();
        }
        return false;
    }

    private void updateSelectionRectangle(double currentX, double currentY) {
        double minX = Math.min(selectionStart.getX(), currentX);
        double minY = Math.min(selectionStart.getY(), currentY);
        selectionRectangle.setX(minX);
        selectionRectangle.setY(minY);
        selectionRectangle.setWidth(Math.abs(currentX - selectionStart.getX()));
        selectionRectangle.setHeight(Math.abs(currentY - selectionStart.getY()));
        selectionRectangle.setVisible(true);
    }

    private Bounds currentSelectionBounds(double currentX, double currentY) {
        double minX = Math.min(selectionStart.getX(), currentX);
        double minY = Math.min(selectionStart.getY(), currentY);
        return new javafx.geometry.BoundingBox(
                minX,
                minY,
                Math.abs(currentX - selectionStart.getX()),
                Math.abs(currentY - selectionStart.getY())
        );
    }

    private void selectNotesInRectangle(Bounds selectionBounds) {
        List<StackPane> notes = new ArrayList<>();
        List<StackPane> repeatMarkers = new ArrayList<>();
        for (GridPane grid : List.of(Gridpane1, Gridpane2)) {
            for (Node node : grid.getChildren()) {
                if (!(node instanceof StackPane noteContainer) || !isSelectableContainer(noteContainer)) {
                    continue;
                }
                if (isRepeatMarker(noteContainer)) {
                    repeatMarkers.add(noteContainer);
                    continue;
                }
                Bounds noteBounds = noteBoundsInPage(noteContainer, grid);
                if (selectionBounds.intersects(noteBounds)) {
                    notes.add(noteContainer);
                }
            }
        }

        // Partial strokes count, but empty space underneath a cap does not.
        for (StackPane repeatMarker : repeatMarkers) {
            GridPane grid = findNoteGrid(repeatMarker);
            if (grid == null) {
                continue;
            }
            if (!repeatMarkerIntersectsSelection(repeatMarker, selectionBounds)) {
                continue;
            }
            notes.add(repeatMarker);
        }
        setSelectedNotes(notes);
        for (Node guide : emptyBlockOverlay.getChildren()) {
            Bounds guideBounds = pageCanvas.sceneToLocal(guide.localToScene(guide.getLayoutBounds()));
            if (selectionBounds.intersects(guideBounds)) {
                addEmptyBlockToSelection(guide);
            }
        }
        for (PageTextAnnotation annotation : textAnnotations) {
            Bounds textBounds = pageCanvas.sceneToLocal(
                    annotation.text.localToScene(annotation.text.getBoundsInLocal()));
            if (selectionBounds.intersects(textBounds)) {
                addTextAnnotationToSelection(annotation.text);
            }
        }
        for (PauseMarker marker : pauseMarkers) {
            Bounds pauseBounds = pageCanvas.sceneToLocal(
                    marker.line.localToScene(marker.line.getBoundsInLocal()));
            if (selectionBounds.intersects(pauseBounds)) {
                addPauseMarkerToSelection(marker);
            }
        }
    }

    private void addPauseMarkerToSelection(PauseMarker marker) {
        if (!selectedPauseMarkers.contains(marker)) {
            selectedPauseMarkers.add(marker);
            marker.line.setStroke(Color.web("#C62828"));
            marker.line.setEffect(new DropShadow(6, Color.web("#C62828", 0.9)));
        }
    }

    private Bounds noteBoundsInPage(StackPane noteContainer, GridPane grid) {
        int column = GridPane.getColumnIndex(noteContainer);
        int row = GridPane.getRowIndex(noteContainer);
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;

        for (Node node : grid.getChildren()) {
            Integer nodeColumn = GridPane.getColumnIndex(node);
            Integer nodeRow = GridPane.getRowIndex(node);
            boolean belongsToSlot = nodeColumn != null && nodeRow != null &&
                    nodeColumn == column && nodeRow >= row && nodeRow <= row + 8 &&
                    (node instanceof Ellipse || node == noteContainer ||
                            (node instanceof StackPane && node.getUserData() == null));
            if (!belongsToSlot) {
                continue;
            }

            Bounds bounds = pageCanvas.sceneToLocal(node.localToScene(node.getBoundsInLocal()));
            minX = Math.min(minX, bounds.getMinX());
            minY = Math.min(minY, bounds.getMinY());
            maxX = Math.max(maxX, bounds.getMaxX());
            maxY = Math.max(maxY, bounds.getMaxY());
        }

        if (minX == Double.POSITIVE_INFINITY) {
            return pageCanvas.sceneToLocal(noteContainer.localToScene(noteContainer.getBoundsInLocal()));
        }
        return new javafx.geometry.BoundingBox(minX, minY, maxX - minX, maxY - minY);
    }

    private boolean noteFingeringContains(StackPane note, GridPane grid, double sceneX, double sceneY) {
        Integer column = GridPane.getColumnIndex(note);
        Integer row = GridPane.getRowIndex(note);
        if (column == null || row == null) return false;
        for (Node node : grid.getChildren()) {
            Integer nodeRow = GridPane.getRowIndex(node);
            if (!Objects.equals(GridPane.getColumnIndex(node), column)
                    || nodeRow == null || nodeRow < row || nodeRow > row + 8) continue;
            if (node instanceof Ellipse && node.contains(node.sceneToLocal(sceneX, sceneY))) return true;
            if (node == note) {
                for (Node child : note.getChildren()) {
                    if (child instanceof Ellipse && child.contains(child.sceneToLocal(sceneX, sceneY))) return true;
                }
            }
        }
        return false;
    }

    private boolean repeatMarkerIntersectsSelection(StackPane repeatMarker, Bounds selectionBounds) {
        List<Node> lines = new ArrayList<>();
        collectRepeatLines(repeatMarker, lines);
        for (Node line : lines) {
            Bounds bounds = pageCanvas.sceneToLocal(line.localToScene(line.getBoundsInLocal()));
            if (selectionBounds.intersects(bounds)) {
                return true;
            }
        }
        return false;
    }

    private Bounds repeatMarkerLineBoundsInPage(StackPane repeatMarker) {
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;

        for (Node child : repeatMarker.getChildren()) {
            List<Node> visualLines = new ArrayList<>();
            collectRepeatLines(child, visualLines);
            for (Node line : visualLines) {
                Bounds bounds = pageCanvas.sceneToLocal(line.localToScene(line.getBoundsInLocal()));
                minX = Math.min(minX, bounds.getMinX());
                minY = Math.min(minY, bounds.getMinY());
                maxX = Math.max(maxX, bounds.getMaxX());
                maxY = Math.max(maxY, bounds.getMaxY());
            }
        }

        if (minX == Double.POSITIVE_INFINITY) {
            return pageCanvas.sceneToLocal(
                    repeatMarker.localToScene(repeatMarker.getBoundsInLocal()));
        }
        return new javafx.geometry.BoundingBox(minX, minY, maxX - minX, maxY - minY);
    }

    private void collectRepeatLines(Node node, List<Node> lines) {
        if (node instanceof Line) {
            lines.add(node);
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collectRepeatLines(child, lines);
            }
        }
    }

    private boolean isSelectableContainer(StackPane node) {
        return node.getUserData() instanceof String token &&
                isSelectableToken(token);
    }

    private boolean isRepeatMarker(StackPane node) {
        return node.getUserData() instanceof String token && token.startsWith("WIEDERHOLUNG|");
    }

    private boolean isSupportedDrag(Dragboard dragboard) {
        return dragboard.hasString() &&
                (dragboard.getString().startsWith("NOTE|")
                        || dragboard.getString().startsWith("SPECIAL|")
                        || dragboard.getString().startsWith("MOVE|"));
    }

    private boolean dropElement(DragEvent event) {
        if (!isSupportedDrag(event.getDragboard())) {
            return false;
        }

        // Die Seite wird anhand der Drop-Position gewählt.
        double pageX = pageCanvas.sceneToLocal(event.getSceneX(), event.getSceneY()).getX();
        selectPage(pageX < PAGE_WIDTH / 2.0 ? Gridpane1 : Gridpane2);

        String[] payload = event.getDragboard().getString().split("\\|", 4);
        if (payload[0].equals("MOVE") && payload.length >= 4) {
            try {
                GridPane sourceGrid = "Seite1".equals(payload[1]) ? Gridpane1
                        : "Seite2".equals(payload[1]) ? Gridpane2 : null;
                int sourceColumn = Integer.parseInt(payload[2]);
                int sourceRow = Integer.parseInt(payload[3]);
                if (selectedNoteContainers.size() > 1) {
                    return moveSelectedNotesTo(sourceGrid, event.getSceneX(), event.getSceneY());
                }
                return moveNoteTo(sourceGrid, sourceColumn, sourceRow,
                        event.getSceneX(), event.getSceneY());
            } catch (NumberFormatException ignored) {
                return false;
            }
        }
        if (payload[0].equals("NOTE") && payload.length >= 2) {
            return insertDroppedNote(activeGridPane, payload[1],
                    event.getSceneX(), event.getSceneY());
        }
        if (payload[0].equals("SPECIAL") && payload.length >= 2) {
            switch (payload[1]) {
                case "PAUSE" -> addPauseStroke();
                case "REPEAT_START", "REPEAT_END" -> {
                    return insertDroppedToken(activeGridPane,
                            "WIEDERHOLUNG|" + (payload[1].equals("REPEAT_START") ? "ANFANG" : "ENDE"),
                            event.getSceneX(), event.getSceneY());
                }
                default -> {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    private boolean moveNoteTo(GridPane sourceGrid, int sourceColumn, int sourceRow,
                                double sceneX, double sceneY) {
        if (sourceColumn < 0 || sourceRow < 0) {
            return false;
        }
        return moveElementsTo(sourceGrid, List.of(new NoteSlot(sourceColumn, sourceRow)), sceneX, sceneY);
    }

    private boolean moveSelectedNotesTo(GridPane sourceGrid, double sceneX, double sceneY) {
        if (selectedNoteContainers.size() < 2 || sourceGrid == null
                || selectedNoteContainers.stream().anyMatch(note -> findNoteGrid(note) != sourceGrid)) {
            return false;
        }

        List<NoteSlot> selectedSlots = selectedNoteContainers.stream()
                .map(note -> new NoteSlot(GridPane.getColumnIndex(note), GridPane.getRowIndex(note)))
                .filter(slot -> slot.column() >= 0 && slot.row() >= 0)
                .distinct()
                .sorted(Comparator.comparingInt(NoteSlot::row).thenComparingInt(NoteSlot::column))
                .toList();
        if (selectedSlots.size() != selectedNoteContainers.size()) {
            return false;
        }
        return moveElementsTo(sourceGrid, selectedSlots, sceneX, sceneY);
    }

    private boolean moveElementsTo(GridPane sourceGrid, List<NoteSlot> selectedSlots,
                                   double sceneX, double sceneY) {
        if (sourceGrid == null || selectedSlots.isEmpty()
                || selectedSlots.stream().anyMatch(slot -> slot.column() < 0 || slot.row() < 0)) {
            return false;
        }

        Point2D pagePoint = pageCanvas.sceneToLocal(sceneX, sceneY);
        if (pagePoint.getX() < 0 || pagePoint.getX() > PAGE_WIDTH
                || pagePoint.getY() < 0 || pagePoint.getY() > PAGE_HEIGHT) {
            return false;
        }

        GridPane targetGrid = pagePoint.getX() < PAGE_WIDTH / 2.0 ? Gridpane1 : Gridpane2;
        List<SerializedGridToken> sourceTokens = collectGridTokens(sourceGrid);
        Set<NoteSlot> selectedSlotSet = Set.copyOf(selectedSlots);
        List<SerializedGridToken> movedTokens = sourceTokens.stream()
                .filter(token -> !token.pause() && isMovableToken(token.token())
                        && selectedSlotSet.contains(new NoteSlot(token.column(), token.row())))
                .toList();
        if (movedTokens.size() != selectedSlots.size()) {
            return false;
        }

        List<SerializedGridToken> sourceReplacement = sourceTokens.stream()
                .filter(token -> !movedTokens.contains(token))
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        List<SerializedGridToken> targetBase = sourceGrid == targetGrid
                ? sourceReplacement : collectGridTokens(targetGrid);
        int insertionIndex = insertionIndexAt(targetGrid, targetBase, sceneX, sceneY);
        int elementInsertionIndex = (int) targetBase.subList(0, insertionIndex).stream()
                .filter(token -> isMovableToken(token.token()))
                .count();
        int noteInsertionIndex = (int) targetBase.subList(0, insertionIndex).stream()
                .filter(token -> isNoteToken(token.token()))
                .count();
        List<SerializedGridToken> targetReplacement = new ArrayList<>(targetBase);
        targetReplacement.addAll(insertionIndex, movedTokens.stream()
                .map(token -> new SerializedGridToken(token.token(), -1, -1, false))
                .toList());

        if (!canFitGridTokens(targetReplacement)) {
            reportInsertionFailure(movedTokens.stream().allMatch(token -> isNoteToken(token.token()))
                    ? "Für diese Noten ist auf der Zielseite kein Platz mehr."
                    : "Für die ausgewählten Elemente ist auf der Zielseite kein Platz mehr.");
            return false;
        }
        if (sourceGrid == targetGrid && sameTokenSequence(sourceTokens, targetReplacement)) {
            return false;
        }

        List<Integer> movedElementIndices = movedTokens.stream()
                .map(token -> elementIndexForSlot(sourceTokens, token.column(), token.row()))
                .toList();
        if (movedElementIndices.stream().anyMatch(index -> index < 0)) {
            return false;
        }
        List<Integer> movedNoteIndices = movedTokens.stream()
                .filter(token -> isNoteToken(token.token()))
                .map(token -> noteIndexForSlot(sourceTokens, token.column(), token.row()))
                .toList();
        if (movedNoteIndices.stream().anyMatch(index -> index < 0)) {
            return false;
        }
        List<IndexedSlur> sourceSlurs = captureSlurMovePlans(sourceGrid, sourceTokens);
        List<IndexedSlur> targetSlurs = sourceGrid == targetGrid
                ? List.of() : captureSlurMovePlans(targetGrid, targetBase);

        List<Integer> sourceElementIdentities = elementIdentityOrder(sourceTokens);
        removeIndices(sourceElementIdentities, movedElementIndices);
        List<Integer> movedElementIds = movedElementIndices.stream()
                .map(index -> MOVED_ELEMENT_ID - movedElementIndices.indexOf(index))
                .toList();
        List<Integer> targetElementIdentities;
        List<Integer> sourceNoteIdentities = noteIdentityOrder(sourceTokens.size(), sourceTokens);
        removeIndices(sourceNoteIdentities, movedNoteIndices);
        Map<Integer, Integer> movedNoteIdentities = new LinkedHashMap<>();
        for (int i = 0; i < movedNoteIndices.size(); i++) {
            movedNoteIdentities.put(movedNoteIndices.get(i), MOVED_ELEMENT_ID - i);
        }
        List<Integer> movedNoteIds = movedNoteIndices.stream()
                .map(movedNoteIdentities::get)
                .toList();
        List<Integer> targetNoteIdentities;
        if (sourceGrid == targetGrid) {
            sourceElementIdentities.addAll(elementInsertionIndex, movedElementIds);
            targetElementIdentities = sourceElementIdentities;
            sourceSlurs = sourceSlurs.stream()
                    .map(plan -> plan.withMovedNotes(movedNoteIdentities))
                    .toList();
            sourceNoteIdentities.addAll(noteInsertionIndex, movedNoteIds);
            targetNoteIdentities = sourceNoteIdentities;
        } else {
            targetElementIdentities = elementIdentityOrder(targetBase);
            targetElementIdentities.addAll(elementInsertionIndex, movedElementIds);
            sourceSlurs = sourceSlurs.stream()
                    .map(plan -> plan.withoutMovedNotes(movedNoteIdentities.keySet()))
                    .filter(plan -> plan.indices().size() >= 2)
                    .toList();
            targetNoteIdentities = noteIdentityOrder(targetBase.size(), targetBase);
            targetNoteIdentities.addAll(noteInsertionIndex, movedNoteIds);
        }

        selectPage(targetGrid);
        markDocumentDirty();
        clearNoteSelection();
        if (sourceGrid == targetGrid) {
            rebuildGridCompact(sourceGrid, targetReplacement);
        } else {
            rebuildGridCompact(sourceGrid, sourceReplacement);
            rebuildGridCompact(targetGrid, targetReplacement);
        }

        if (sourceGrid == targetGrid) {
            restoreMovedSlurs(sourceGrid, sourceSlurs, targetNoteIdentities);
        } else {
            restoreMovedSlurs(sourceGrid, sourceSlurs, sourceNoteIdentities);
            restoreMovedSlurs(targetGrid, targetSlurs, targetNoteIdentities);
        }
        selectMovedElements(targetGrid, targetElementIdentities);
        return true;
    }

    private void removeIndices(List<Integer> values, List<Integer> indices) {
        indices.stream().sorted(Comparator.reverseOrder()).forEach(values::remove);
    }

    private boolean sameTokenSequence(List<SerializedGridToken> first,
                                      List<SerializedGridToken> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (int i = 0; i < first.size(); i++) {
            SerializedGridToken left = first.get(i);
            SerializedGridToken right = second.get(i);
            if (left.pause() != right.pause() || !Objects.equals(left.token(), right.token())) {
                return false;
            }
        }
        return true;
    }

    private int noteIndexForSlot(List<SerializedGridToken> tokens, int column, int row) {
        List<SerializedGridToken> notes = tokens.stream()
                .filter(token -> !token.pause() && isNoteToken(token.token()))
                .toList();
        for (int i = 0; i < notes.size(); i++) {
            SerializedGridToken note = notes.get(i);
            if (note.column() == column && note.row() == row) {
                return i;
            }
        }
        return -1;
    }

    private int elementIndexForSlot(List<SerializedGridToken> tokens, int column, int row) {
        List<SerializedGridToken> elements = tokens.stream()
                .filter(token -> !token.pause() && isMovableToken(token.token()))
                .toList();
        for (int i = 0; i < elements.size(); i++) {
            SerializedGridToken element = elements.get(i);
            if (element.column() == column && element.row() == row) {
                return i;
            }
        }
        return -1;
    }

    private List<Integer> noteIdentityOrder(int tokenCount, List<SerializedGridToken> tokens) {
        List<Integer> identities = new ArrayList<>();
        for (int i = 0; i < tokenCount; i++) {
            if (!tokens.get(i).pause() && isNoteToken(tokens.get(i).token())) {
                identities.add(identities.size());
            }
        }
        return identities;
    }

    private List<Integer> elementIdentityOrder(List<SerializedGridToken> tokens) {
        List<Integer> identities = new ArrayList<>();
        for (SerializedGridToken token : tokens) {
            if (!token.pause() && isMovableToken(token.token())) {
                identities.add(identities.size());
            }
        }
        return identities;
    }

    private List<IndexedSlur> captureSlurMovePlans(GridPane grid,
                                                     List<SerializedGridToken> tokens) {
        List<SerializedGridToken> notes = tokens.stream()
                .filter(token -> !token.pause() && isNoteToken(token.token()))
                .toList();
        return slurAnnotations.stream()
                .filter(annotation -> annotation.grid == grid)
                .map(annotation -> new IndexedSlur(annotation.slots.stream()
                        .map(slot -> noteIndexForSlot(notes, slot.column(), slot.row()))
                        .filter(index -> index >= 0)
                        .distinct()
                        .toList(), annotation.heightOffset))
                .filter(plan -> plan.indices().size() >= 2)
                .toList();
    }

    private void restoreMovedSlurs(GridPane grid, List<IndexedSlur> plans,
                                   List<Integer> identityOrder) {
        List<SerializedGridToken> notes = collectGridTokens(grid).stream()
                .filter(token -> !token.pause() && isNoteToken(token.token()))
                .toList();
        for (IndexedSlur plan : plans) {
            List<NoteSlot> slots = plan.indices().stream()
                    .map(identityOrder::indexOf)
                    .filter(index -> index >= 0 && index < notes.size())
                    .map(index -> notes.get(index))
                    .map(token -> new NoteSlot(token.column(), token.row()))
                    .distinct()
                    .toList();
            if (slots.size() >= 2) restoreSlur(grid, slots, plan.heightOffset());
        }
    }

    private void selectMovedElements(GridPane grid, List<Integer> identityOrder) {
        List<Integer> movedIndices = new ArrayList<>();
        for (int i = 0; i < identityOrder.size(); i++) {
            if (identityOrder.get(i) <= MOVED_ELEMENT_ID) {
                movedIndices.add(i);
            }
        }
        if (movedIndices.isEmpty()) {
            return;
        }
        List<SerializedGridToken> elements = collectGridTokens(grid).stream()
                .filter(token -> !token.pause() && isMovableToken(token.token()))
                .toList();
        if (movedIndices.stream().anyMatch(index -> index >= elements.size())) {
            return;
        }
        List<StackPane> movedContainers = movedIndices.stream()
                .map(elements::get)
                .map(element -> findGridSlotNode(grid, element.column(), element.row()))
                .filter(StackPane.class::isInstance)
                .map(StackPane.class::cast)
                .toList();
        if (!movedContainers.isEmpty()) {
            setSelectedNotes(movedContainers);
            selectedNoteGrid = grid;
        }
    }

    private boolean insertDroppedNote(GridPane grid, String baseNote, double sceneX, double sceneY) {
        return insertDroppedToken(grid, baseNote + "|NORMAL", sceneX, sceneY);
    }

    private boolean insertDroppedToken(GridPane grid, String token, double sceneX, double sceneY) {
        List<SerializedGridToken> tokens = collectGridTokens(grid);
        int insertionIndex = insertionIndexAt(grid, tokens, sceneX, sceneY);
        List<SerializedGridToken> inserted = new ArrayList<>(tokens);
        inserted.add(insertionIndex, new SerializedGridToken(token, -1, -1, false));
        if (!canFitGridTokens(inserted)) {
            reportInsertionFailure("Für dieses Element ist auf der Seite kein Platz mehr.");
            return false;
        }

        markDocumentDirty();
        clearAllSelection();
        int noteInsertionIndex = isNoteToken(token) ? (int) tokens.subList(0, insertionIndex).stream()
                .filter(existing -> isNoteToken(existing.token())).count() : -1;
        rebuildGridKeepingSlurs(grid, tokens, inserted, noteInsertionIndex);
        return true;
    }

    private void rebuildGridKeepingSlurs(GridPane grid, List<SerializedGridToken> previous,
                                         List<SerializedGridToken> replacement, int noteInsertionIndex) {
        List<IndexedSlur> slurs = captureSlurMovePlans(grid, previous);
        List<Integer> noteIds = noteIdentityOrder(previous.size(), previous);
        if (noteInsertionIndex >= 0) noteIds.add(noteInsertionIndex, MOVED_ELEMENT_ID);
        rebuildGridCompact(grid, replacement);
        restoreMovedSlurs(grid, slurs, noteIds);
    }

    private int insertionIndexAt(GridPane grid, List<SerializedGridToken> tokens,
                                 double sceneX, double sceneY) {
        List<SerializedGridToken> slots = tokens.stream().filter(token -> !token.pause()).toList();
        if (slots.isEmpty()) return tokens.size();
        grid.applyCss();
        grid.layout();
        Point2D point = grid.sceneToLocal(sceneX, sceneY);
        Map<Integer, Double> rowCenters = new TreeMap<>();
        for (SerializedGridToken slot : slots) {
            Node node = findGridSlotNode(grid, slot.column(), slot.row());
            if (node != null) {
                Bounds bounds = node.getBoundsInParent();
                rowCenters.putIfAbsent(slot.row(), bounds.getMinY() + bounds.getHeight() / 2.0);
            }
        }
        if (rowCenters.isEmpty()) return tokens.size();
        int nearestRow = rowCenters.entrySet().stream()
                .min(Comparator.comparingDouble(entry -> Math.abs(entry.getValue() - point.getY())))
                .orElseThrow().getKey();
        double lastCenter = rowCenters.values().stream().mapToDouble(Double::doubleValue).max().orElse(0);
        if (point.getY() > lastCenter + 48) return tokens.size();

        for (SerializedGridToken slot : slots) {
            if (slot.row() != nearestRow) continue;
            Node node = findGridSlotNode(grid, slot.column(), slot.row());
            if (node == null) continue;
            Bounds bounds = node.getBoundsInParent();
            if (point.getX() < bounds.getMinX() + bounds.getWidth() / 2.0) {
                return tokens.indexOf(slot);
            }
        }
        for (int i = 0; i < tokens.size(); i++) {
            if (tokens.get(i).row() > nearestRow) return i;
        }
        return tokens.size();
    }

    private boolean canFitGridTokens(List<SerializedGridToken> tokens) {
        return canFitGridTokens(tokens, 0, 1);
    }

    private boolean canFitGridTokens(List<SerializedGridToken> tokens, int column, int row) {
        for (SerializedGridToken token : tokens) {
            if (token.pause()) continue;
            int slots = isEmptyBlockToken(token.token())
                    ? physicalEmptyBlockSize(emptyBlockSize(token.token()), column)
                    : 1;
            for (int slot = 0; slot < slots; slot++) {
                if (row >= 119) return false;
                if (column == 40) {
                    column = 0;
                    row += 17;
                } else {
                    column++;
                }
            }
        }
        return true;
    }

    /**
     * A block that would cross a row boundary starts on the next row so its
     * visible guide stays contiguous. The default block keeps the existing
     * "finish this row and leave the next row empty" behaviour.
     */
    private int physicalEmptyBlockSize(int logicalSize, int startColumn) {
        int size = clampEmptyBlockSize(logicalSize);
        if (emptyBlockStartsNextRow(size, startColumn)) {
            return (41 - startColumn) + size;
        }
        return size;
    }

    private boolean emptyBlockStartsNextRow(int logicalSize, int startColumn) {
        int size = clampEmptyBlockSize(logicalSize);
        return startColumn > 0
                && (size == DEFAULT_EMPTY_BLOCK_SIZE || startColumn + size > 41);
    }

    @FXML
    private void handlePauseStrokeAction(ActionEvent event) {
        addPauseStroke();
    }

    @FXML
    private void handleRepeatStartAction(ActionEvent event) {
        addWiederholungszeichen(Wiederholungsart.ANFANG);
    }

    @FXML
    private void handleRepeatEndAction(ActionEvent event) {
        addWiederholungszeichen(Wiederholungsart.ENDE);
    }

    private void addPauseStroke() {
        if (rowOffset >= 119) {
            reportInsertionFailure("Diese Seite ist voll. Bitte die andere Seite wählen.");
            return;
        }

        markDocumentDirty();
        // Der Pausenstrich bekommt bewusst keinen eigenen Grid-Slot. Er wird
        // als freies Overlay genau in die Lücke zwischen zwei Noten gelegt.
        PauseMarker marker = createPauseMarker(activeGridPane, columnOffset, rowOffset);
        positionPauseMarker(marker);
    }

    private PauseMarker createPauseMarker(GridPane grid, int column, int row) {
        Line pauseLine = new Line(0, 0, 0, 16);
        pauseLine.setStroke(Color.BLACK);
        pauseLine.setStrokeWidth(2.0);
        pauseLine.setManaged(false);
        pauseLine.setPickOnBounds(true);
        PauseMarker marker = new PauseMarker(grid, pauseLine, column, row);
        marker.hitArea.setFill(Color.TRANSPARENT);
        marker.hitArea.setManaged(false);
        marker.hitArea.layoutXProperty().bind(pauseLine.layoutXProperty());
        marker.hitArea.layoutYProperty().bind(pauseLine.layoutYProperty());
        installPauseHandlers(marker, pauseLine);
        installPauseHandlers(marker, marker.hitArea);
        pauseMarkers.add(marker);
        pauseOverlay.getChildren().add(pauseLine);
        pauseHitOverlay.getChildren().add(marker.hitArea);
        return marker;
    }

    private void installPauseHandlers(PauseMarker marker, Node target) {
        Line pauseLine = marker.line;
        target.setCursor(Cursor.HAND);
        target.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                selectPauseMarker(marker);
                event.consume();
            } else if (event.getButton() == MouseButton.SECONDARY) {
                showPauseContextMenu(marker, event.getScreenX(), event.getScreenY());
                event.consume();
            }
        });
        target.setOnMouseDragged(event -> {
            if (!event.isPrimaryButtonDown()) return;
            if (!marker.dragging) {
                markDocumentDirty();
                marker.dragging = true;
            }
            Point2D position = pauseOverlay.sceneToLocal(event.getSceneX(), event.getSceneY());
            pauseLine.setLayoutX(Math.max(0, Math.min(PAGE_WIDTH, position.getX())));
            pauseLine.setLayoutY(Math.max(0, Math.min(PAGE_HEIGHT - 16, position.getY())));
            event.consume();
        });
        target.setOnMouseReleased(event -> {
            if (event.getButton() != MouseButton.PRIMARY || !marker.dragging) return;
            if (marker.free) {
                marker.grid = pauseLine.getLayoutX() < PAGE_WIDTH / 2 ? Gridpane1 : Gridpane2;
                documentDirty = true;
            } else if (!snapPauseMarkerToNearestNote(marker)) {
                positionPauseMarker(marker);
            }
            marker.dragging = false;
            event.consume();
        });
    }

    private boolean snapPauseMarkerToNearestNote(PauseMarker marker) {
        double bestDistance = Double.POSITIVE_INFINITY;
        GridPane bestGrid = null;
        int bestColumn = -1, bestRow = -1;
        for (GridPane grid : List.of(Gridpane1, Gridpane2)) {
            for (Node node : grid.getChildren()) {
                if (!(node instanceof StackPane pane) || !isSelectableContainer(pane) || isRepeatMarker(pane)) continue;
                Integer column = GridPane.getColumnIndex(node), row = GridPane.getRowIndex(node);
                if (column == null || row == null) continue;
                Bounds bounds = pauseOverlay.sceneToLocal(node.localToScene(node.getBoundsInLocal()));
                double y = bounds.getMinY() - 6;
                // Both edges are insertion positions, including after the last note.
                for (int side = 0; side < 2; side++) {
                    double x = side == 0 ? bounds.getMinX() - grid.getHgap() / 2.0
                            : bounds.getMaxX() + grid.getHgap() / 2.0;
                    double distance = Math.hypot(marker.line.getLayoutX() - x, marker.line.getLayoutY() - y);
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        bestGrid = grid;
                        bestColumn = column + side;
                        bestRow = row;
                    }
                }
            }
        }
        if (bestGrid == null || bestDistance > 35) return false;
        if (marker.dragging) documentDirty = true;
        else markDocumentDirty();
        marker.grid = bestGrid;
        marker.column = bestColumn;
        marker.row = bestRow;
        positionPauseMarker(marker);
        return true;
    }

    private void positionPauseMarker(PauseMarker marker) {
        if (marker.free) return;
        GridPane grid = marker.grid;
        grid.applyCss();
        grid.layout();

        Node previous = findGridSlotNode(grid, marker.column - 1, marker.row);
        Node next = findGridSlotNode(grid, marker.column, marker.row);

        double localX;
        if (previous != null) {
            Bounds bounds = previous.getBoundsInParent();
            localX = bounds.getMaxX() + grid.getHgap() / 2.0;
        } else if (next != null) {
            Bounds bounds = next.getBoundsInParent();
            localX = bounds.getMinX() - grid.getHgap() / 2.0;
        } else {
            localX = marker.column * (NOTE_SLOT_WIDTH + NOTE_GAP) - grid.getHgap() / 2.0;
        }

        double localY = 0;
        Node reference = previous != null ? previous : next;
        if (reference != null) {
            // Etwas oberhalb des ersten Kreises wie in der Vorlage.
            localY = reference.getBoundsInParent().getMinY() - 6;
        }

        Point2D parentPoint = grid.localToParent(localX, localY);
        marker.line.setLayoutX(parentPoint.getX());
        marker.line.setLayoutY(parentPoint.getY());
    }

    private Node findGridSlotNode(GridPane grid, int column, int row) {
        if (column < 0) {
            return null;
        }
        return grid.getChildren().stream()
                .filter(node -> Objects.equals(GridPane.getColumnIndex(node), column))
                .filter(node -> Objects.equals(GridPane.getRowIndex(node), row))
                .findFirst()
                .orElse(null);
    }

    private void removePauseMarker(GridPane grid, int column, int row) {
        if (pauseMarkers.stream().anyMatch(marker -> marker.grid == grid
                && marker.column == column && marker.row == row)) {
            markDocumentDirty();
        }
        pauseMarkers.removeIf(marker -> {
            boolean matches = marker.grid == grid && marker.column == column && marker.row == row;
            if (matches) {
                pauseOverlay.getChildren().remove(marker.line);
                pauseHitOverlay.getChildren().remove(marker.hitArea);
            }
            return matches;
        });
    }

    private void showPauseContextMenu(PauseMarker marker, double screenX, double screenY) {
        if (activeContextMenu != null) {
            activeContextMenu.hide();
        }

        ContextMenu menu = new ContextMenu();
        registerContextMenuEscape(menu);
        MenuItem placement = new MenuItem(marker.free ? "Pausenstrich an Note einrasten" : "Pausenstrich frei platzieren");
        placement.setOnAction(event -> {
            if (marker.free) {
                markDocumentDirty();
                marker.free = false;
                boolean wasHistorySuspended = historySuspended;
                historySuspended = true;
                try {
                    if (!snapPauseMarkerToNearestNote(marker)) marker.free = true;
                } finally {
                    historySuspended = wasHistorySuspended;
                }
            } else {
                markDocumentDirty();
                marker.free = true;
            }
        });
        MenuItem delete = new MenuItem("Pausenstrich löschen");
        delete.setOnAction(event -> removePauseMarker(marker));
        menu.getItems().addAll(placement, delete);
        activeContextMenu = menu;
        menu.setOnHidden(event -> {
            if (activeContextMenu == menu) {
                activeContextMenu = null;
            }
        });
        menu.show(pauseOverlay, screenX, screenY);
    }

    private void removePauseMarker(PauseMarker marker) {
        if (pauseMarkers.contains(marker)) markDocumentDirty();
        if (pauseMarkers.remove(marker)) {
            pauseOverlay.getChildren().remove(marker.line);
            pauseHitOverlay.getChildren().remove(marker.hitArea);
            selectedPauseMarkers.remove(marker);
        }
    }

    private void removePauseMarkersForGrid(GridPane grid) {
        pauseMarkers.removeIf(marker -> {
            if (marker.grid == grid) {
                pauseOverlay.getChildren().remove(marker.line);
                pauseHitOverlay.getChildren().remove(marker.hitArea);
                selectedPauseMarkers.remove(marker);
                return true;
            }
            return false;
        });
    }

    private void removeAnnotationsForGrid(GridPane grid) {
        textAnnotations.removeIf(annotation -> {
            if (annotation.grid == grid) {
                annotationOverlay.getChildren().remove(annotation.text);
                return true;
            }
            return false;
        });
        slurAnnotations.removeIf(annotation -> {
            if (annotation.grid == grid) {
                removeSlurVisuals(annotation.path);
                if (selectedSlurPath == annotation.path) {
                    selectedSlurPath = null;
                }
                return true;
            }
            return false;
        });
    }

    private enum Wiederholungsart {
        EINZELSTRICH,
        DOPPELSTRICH,
        GESTRICHELT,
        ANFANG,
        MITTE,
        ENDE
    }

    private void addHorizontalRepeatLine(int startColumn, int startRow) {

        if (startColumn < 0) {
            return;
        }

        StackPane container = new StackPane();

        container.setAlignment(Pos.TOP_LEFT);
        container.setMinWidth(0);
        container.setMaxWidth(Double.MAX_VALUE);

        Line line = new Line();

        line.setStroke(Color.BLACK);
        line.setStrokeWidth(2.0);

        line.setStartX(0);
        line.setEndX(100); // wird nach dem Layout angepasst
        line.setStartY(0);
        line.setEndY(0);

        container.getChildren().add(line);

        activeGridPane.add(container, startColumn, startRow);

        // Über zwei Spalten spannen
        GridPane.setColumnSpan(container, 2);
        GridPane.setRowSpan(container, 1);

        GridPane.setHgrow(container, Priority.ALWAYS);

        // Die Linie sitzt oberhalb der Noten
        container.setTranslateY(-8);

        // Nach dem Layout die tatsächliche Breite verwenden
        container.layoutBoundsProperty().addListener((obs, oldBounds, newBounds) -> {
            line.setEndX(newBounds.getWidth());
        });
    }

    @FXML
    private void handleWiederholungszeichenAction(ActionEvent event) {

        ContextMenu menu = new ContextMenu();
        registerContextMenuEscape(menu);

        menu.getItems().addAll(
                repeatMenuItem("Wiederholungsanfang", Wiederholungsart.ANFANG),
                repeatMenuItem("Wiederholungsmitte", Wiederholungsart.MITTE),
                repeatMenuItem("Wiederholungsende", Wiederholungsart.ENDE),
                new SeparatorMenuItem(),
                repeatMenuItem("Normaler Strich", Wiederholungsart.EINZELSTRICH),
                repeatMenuItem("Gestrichelter Strich", Wiederholungsart.GESTRICHELT),
                repeatMenuItem("Doppelstrich", Wiederholungsart.DOPPELSTRICH));
        if (activeContextMenu != null) activeContextMenu.hide();
        activeContextMenu = menu;
        menu.setOnHidden(hidden -> {
            if (activeContextMenu == menu) activeContextMenu = null;
        });
        menu.show(Wiederholungszeichen, javafx.geometry.Side.BOTTOM, 0, 0);
    }

    private MenuItem repeatMenuItem(String title, Wiederholungsart art) {
        MenuItem item = new MenuItem(title, repeatPreview(art));
        item.setOnAction(event -> addOrReplaceRepeatMarker(art));
        return item;
    }

    private ImageView repeatPreview(Wiederholungsart art) {
        // Render crisp line drawings on white so the menu pictures remain
        // legible in every theme and match the actual notation.
        Pane drawing = new Pane();
        drawing.setPrefSize(56, 70);
        drawing.resize(56, 70);
        drawing.setStyle("-fx-background-color: white;");
        double center = 28;
        Line bar = new Line(center, 8, center, 62);
        bar.setStrokeWidth(2);
        bar.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.BUTT);
        drawing.getChildren().add(bar);
        if (art == Wiederholungsart.GESTRICHELT) bar.getStrokeDashArray().setAll(4.0, 4.0);
        if (art == Wiederholungsart.DOPPELSTRICH) {
            bar.setStartX(center - 3);
            bar.setEndX(center - 3);
            Line second = new Line(center + 3, 8, center + 3, 62);
            second.setStrokeWidth(2);
            drawing.getChildren().add(second);
        }
        if (art == Wiederholungsart.ANFANG || art == Wiederholungsart.MITTE || art == Wiederholungsart.ENDE) {
            Line cap = new Line(art == Wiederholungsart.ANFANG ? center : 8, 8,
                    art == Wiederholungsart.ENDE ? center : 48, 8);
            cap.setStrokeWidth(2);
            cap.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.BUTT);
            drawing.getChildren().add(cap);
        }
        drawing.applyCss();
        ImageView preview = new ImageView(drawing.snapshot(null, null));
        preview.setFitWidth(40);
        preview.setPreserveRatio(true);
        preview.setSmooth(true);
        preview.setAccessibleText(art.name());
        return preview;
    }

    private void addOrReplaceRepeatMarker(Wiederholungsart art) {
        if (selectedNoteContainers.isEmpty()) {
            addWiederholungszeichen(art);
            return;
        }
        markDocumentDirty();

        Set<StackPane> selected = Set.copyOf(selectedNoteContainers);
        Set<GridPane> affectedGrids = selected.stream()
                .map(this::findNoteGrid)
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        String replacementToken = "WIEDERHOLUNG|" + art.name();

        for (GridPane grid : affectedGrids) {
            Set<NoteSlot> selectedSlots = selected.stream()
                    .filter(element -> findNoteGrid(element) == grid)
                    .map(element -> new NoteSlot(GridPane.getColumnIndex(element), GridPane.getRowIndex(element)))
                    .collect(java.util.stream.Collectors.toSet());
            List<SerializedGridToken> replacedTokens = collectGridTokens(grid).stream()
                    .map(token -> isSelectableToken(token.token()) &&
                            selectedSlots.contains(new NoteSlot(token.column(), token.row()))
                            ? new SerializedGridToken(replacementToken, token.column(), token.row(), false)
                            : token)
                    .toList();
            rebuildGridCompact(grid, replacedTokens);
        }
        clearNoteSelection();
    }

    private void addWiederholungszeichen(Wiederholungsart art) {

        if (rowOffset >= 119) {
            reportInsertionFailure("Diese Seite ist voll. Bitte die andere Seite wählen.");
            return;
        }

        markDocumentDirty();
        StackPane container = createRepeatMarker(art);
        container.setUserData("WIEDERHOLUNG|" + art.name());
        List<Node> strokes = new ArrayList<>();
        collectRepeatLines(container, strokes);
        for (Node stroke : strokes) addRepeatHitArea((Line) stroke);
        installNoteSelectionHandler(container, container, activeGridPane);

        activeGridPane.add(container, columnOffset, rowOffset);
        GridPane.setRowSpan(container, 9);

        advanceGridPosition();

        activeGridPane.setHgap(5.5);
    }

    /**
     * Creates one self-contained repeat marker. The open Cis/Des fingering,
     * the bar and the small directional cap stay in the same grid slot;
     * otherwise the cap becomes a second grid child and moves neighbouring
     * fingerings.
     */
    private StackPane createRepeatMarker(Wiederholungsart art) {
        StackPane marker = new StackPane();
        // Exakt die Breite einer normalen Note verwenden. So entsteht nach
        // einem Wiederholungszeichen keine zusätzliche Spalte bzw. Lücke.
        marker.setMinWidth(NOTE_SLOT_WIDTH);
        marker.setPrefWidth(NOTE_SLOT_WIDTH);
        marker.setMaxWidth(NOTE_SLOT_WIDTH);
        marker.setMinHeight(87);
        marker.setPrefHeight(87);
        marker.setMaxHeight(87);
        marker.setAlignment(Pos.TOP_CENTER);
        marker.setCursor(Cursor.HAND);
        // Transparent space around the marker must not cover the note below;
        // Only the strokes and their hit areas receive clicks. Decorative
        // fingerings must never select or start dragging the repeat marker.
        marker.setPickOnBounds(false);

        marker.getChildren().add(createCisDesFingering());

        if (art == Wiederholungsart.GESTRICHELT) {
            addDashedLine(marker);
        } else if (art == Wiederholungsart.DOPPELSTRICH) {
            addVerticalLine(marker, -3);
            addVerticalLine(marker, 3);
        } else if (art == Wiederholungsart.ANFANG || art == Wiederholungsart.MITTE || art == Wiederholungsart.ENDE) {
            // Der Wiederholungsstrich reicht über den ersten Kreis hinaus
            // nach oben und trifft dort direkt auf den Querstrich.
            addRepeatVerticalLine(marker);
        } else {
            addVerticalLine(marker, 0);
        }

        if (art == Wiederholungsart.ANFANG || art == Wiederholungsart.MITTE || art == Wiederholungsart.ENDE) {
            if (art != Wiederholungsart.ENDE) addRepeatCap(marker, true);
            if (art != Wiederholungsart.ANFANG) addRepeatCap(marker, false);
        }
        return marker;
    }

    private void addRepeatHitArea(Line stroke) {
        Rectangle hit = new Rectangle();
        hit.setManaged(false);
        hit.setFill(Color.TRANSPARENT);
        var bounds = stroke.boundsInParentProperty();
        hit.widthProperty().bind(Bindings.createDoubleBinding(() -> Math.max(10, bounds.get().getWidth()), bounds));
        hit.heightProperty().bind(Bindings.createDoubleBinding(() -> Math.max(10, bounds.get().getHeight()), bounds));
        hit.xProperty().bind(Bindings.createDoubleBinding(() ->
                bounds.get().getMinX() + (bounds.get().getWidth() - hit.getWidth()) / 2, bounds, hit.widthProperty()));
        hit.yProperty().bind(Bindings.createDoubleBinding(() ->
                bounds.get().getMinY() + (bounds.get().getHeight() - hit.getHeight()) / 2, bounds, hit.heightProperty()));
        ((Pane) stroke.getParent()).getChildren().add(hit);
    }

    private Pane createCisDesFingering() {
        return createFingering("Cis_Des", "Cis_Des|NORMAL");
    }

    private Pane createFingering(String noteName, String token) {
        // Feste Zeichenfläche statt einer verschachtelten GridPane: Die
        // Cystest-Löcher können damit keine Parent-Zeilen verschieben.
        Pane fingering = new Pane();
        fingering.setMinSize(NOTE_SLOT_WIDTH, 87);
        fingering.setPrefSize(NOTE_SLOT_WIDTH, 87);
        fingering.setMaxSize(NOTE_SLOT_WIDTH, 87);
        fingering.setPickOnBounds(false);
        fingering.setMouseTransparent(true);

        boolean[] holes = model.getGriff(noteName);
        double[] holeY = {4.5, 16.5, 28.5, 46.5, 58.5, 70.5, 82.5};
        for (int i = 0; i < holes.length; i++) {
            Ellipse ellipse = createGriffEllipse(holes[i], token);
            ellipse.setLayoutX(NOTE_SLOT_WIDTH / 2.0);
            ellipse.setLayoutY(holeY[i]);
            fingering.getChildren().add(ellipse);
        }
        return fingering;
    }

    private Ellipse createGriffEllipse(boolean closed, String userData) {
        Ellipse ellipse = new Ellipse(4.2, 4.5);
        if (closed) {
            ellipse.setFill(Color.BLACK);
        } else {
            ellipse.setFill(Color.WHITE);
            ellipse.setStroke(Color.BLACK);
            ellipse.setStrokeWidth(1.4);
            ellipse.setRadiusX(ellipse.getRadiusX() - ellipse.getStrokeWidth() / 2);
            ellipse.setRadiusY(ellipse.getRadiusY() - ellipse.getStrokeWidth() / 2);
        }
        ellipse.setUserData(userData);
        return ellipse;
    }

    private void addRepeatCap(StackPane marker, boolean pointsRight) {
        // The fixed-size overlay keeps the overhanging cap out of GridPane's
        // column measurement, so neighbouring notes do not move.
        Pane overlay = new Pane();
        overlay.setMinSize(NOTE_SLOT_WIDTH, 0);
        overlay.setPrefSize(NOTE_SLOT_WIDTH, 0);
        overlay.setMaxSize(NOTE_SLOT_WIDTH, 0);
        overlay.setPickOnBounds(false);

        Line cap = pointsRight
                ? new Line(NOTE_SLOT_WIDTH / 2.0, 0, NOTE_SLOT_WIDTH / 2.0 + 20, 0)
                : new Line(NOTE_SLOT_WIDTH / 2.0 - 20, 0, NOTE_SLOT_WIDTH / 2.0, 0);
        cap.setStroke(Color.BLACK);
        cap.setStrokeWidth(2.0);
        overlay.getChildren().add(cap);
        StackPane.setAlignment(overlay, Pos.TOP_LEFT);
        overlay.setTranslateY(-8);
        marker.getChildren().add(overlay);
    }

    private void addVerticalLine(StackPane container, double offsetX) {
        addCenteredMarkerLine(container, offsetX, false);
    }

    private void addCenteredMarkerLine(StackPane container, double offsetX, boolean dashed) {
        Pane fingering = (Pane) container.getChildren().getFirst();
        Ellipse circle = (Ellipse) fingering.getChildren().getFirst();
        // Share the circle's exact coordinates. StackPane's pixel rounding
        // otherwise shifts narrow (especially dashed) shapes sideways.
        Line line = new Line(0, -8, 0, 85);
        line.setManaged(false);
        line.startXProperty().bind(fingering.layoutXProperty().add(circle.layoutXProperty()).add(offsetX));
        line.endXProperty().bind(line.startXProperty());
        line.setStroke(Color.BLACK);
        line.setStrokeWidth(2.0);
        line.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.BUTT);
        if (dashed) line.getStrokeDashArray().setAll(6.0, 6.0);
        container.getChildren().add(line);
    }

    private void addRepeatVerticalLine(StackPane container) {
        // Die Translation sorgt dafür, dass der Strich trotz StackPane-
        // Layout wirklich oberhalb des ersten Kreises beginnt.
        Line line = new Line(0, 0, 0, 93);
        line.setStroke(Color.BLACK);
        line.setStrokeWidth(2.0);
        line.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.BUTT);
        StackPane.setAlignment(line, Pos.TOP_CENTER);
        line.setTranslateY(-8);
        container.getChildren().add(line);
    }

    private void addDashedLine(StackPane container) {
        addCenteredMarkerLine(container, 0, true);
    }

    private void advanceGridPosition() {

        if (columnOffset >= 40) {
            columnOffset = 0;
            rowOffset += 17;
        } else {
            columnOffset++;
        }
        syncActivePageOffset();
    }

    private void syncActivePageOffset() {
        if (activeGridPane == Gridpane1) {
            rowOffset1 = rowOffset;
            columnOffset1 = columnOffset;
        } else if (activeGridPane == Gridpane2) {
            rowOffset2 = rowOffset;
            columnOffset2 = columnOffset;
        }
    }

    @FXML
    private void handleEmptyBlockAction(ActionEvent event) {
        // Standardmäßig bleiben 41 Notenplätze frei. In einer begonnenen
        // Zeile wird deren Rest plus eine vollständige Folgezeile reserviert,
        // damit der bisherige "nächster Marsch"-Abstand erhalten bleibt.
        List<SerializedGridToken> preview = List.of(new SerializedGridToken(EMPTY_BLOCK, columnOffset, rowOffset, false));
        if (!canFitGridTokens(preview, columnOffset, rowOffset)) {
            reportInsertionFailure("Für einen vollständigen leeren Notenblock reicht der Platz nicht. Bitte die andere Seite wählen.");
            return;
        }
        clearAllSelection();
        addEmptyBlock();
        keyboardStatus.setText(rowOffset >= 119
                ? "Die letzte Zeile bleibt als Notenblock leer. Für weitere Noten bitte die andere Seite wählen."
                : "Ein Notenblock bleibt leer. Der nächste Marsch beginnt im folgenden Block.");
    }

    private void addEmptyBlock() {
        addEmptyBlock(DEFAULT_EMPTY_BLOCK_SIZE);
    }

    private void addEmptyBlock(int requestedSize) {
        if (activeGridPane == null) return;
        if (rowOffset >= 119) {
            reportInsertionFailure("Diese Seite ist voll. Bitte die andere Seite wählen.");
            return;
        }
        int logicalSize = clampEmptyBlockSize(requestedSize);
        int slotsToReserve = physicalEmptyBlockSize(logicalSize, columnOffset);
        if (!canFitGridTokens(List.of(new SerializedGridToken(
                emptyBlockToken(logicalSize), columnOffset, rowOffset, false)), columnOffset, rowOffset)) {
            reportInsertionFailure("Für diesen Leerblock reicht der Platz auf der Seite nicht.");
            return;
        }
        markDocumentDirty();
        StackPane owner = null;
        // Unsichtbare Slots bewahren Breite und Höhe auch ohne Druck-Auffüllung.
        // Nur der erste Slot trägt den Dateitoken; der ganze Abstand ist eine Eingabe.
        for (int index = 0; index < slotsToReserve; index++) {
            StackPane slot = new StackPane();
            slot.setMinSize(NOTE_SLOT_WIDTH, 87);
            slot.setPrefSize(NOTE_SLOT_WIDTH, 87);
            slot.setMaxSize(NOTE_SLOT_WIDTH, 87);
            slot.setMouseTransparent(true);
            if (owner == null) {
                owner = slot;
                owner.setUserData(EMPTY_BLOCK);
                owner.getProperties().put(EMPTY_BLOCK_SIZE, logicalSize);
            }
            slot.getProperties().put(EMPTY_BLOCK_OWNER, owner);
            activeGridPane.add(slot, columnOffset, rowOffset, 1, 9);
            advanceGridPosition();
        }
        activeGridPane.setHgap(NOTE_GAP);
        refreshEmptyBlockGuides();
    }

    private void refreshEmptyBlockGuides() {
        emptyBlockOverlay.getChildren().clear();
        for (GridPane grid : List.of(Gridpane1, Gridpane2)) {
            // Nach einem Rebuild oder neuen Noten liegen die Rastergrenzen
            // sonst bis zum nächsten JavaFX-Puls noch auf den alten Zeilen.
            grid.applyCss();
            grid.layout();
            for (Node node : grid.getChildren()) {
                if (!(node instanceof StackPane owner) || !EMPTY_BLOCK.equals(owner.getUserData())) {
                    continue;
                }
                Integer ownerColumn = GridPane.getColumnIndex(owner);
                Integer ownerRow = GridPane.getRowIndex(owner);
                if (ownerColumn == null || ownerRow == null) continue;
                int size = clampEmptyBlockSize((Integer) owner.getProperties()
                        .getOrDefault(EMPTY_BLOCK_SIZE, DEFAULT_EMPTY_BLOCK_SIZE));
                Node displayStart = owner;
                if (emptyBlockStartsNextRow(size, ownerColumn)) {
                    displayStart = grid.getChildren().stream()
                            .filter(slot -> slot.getProperties().get(EMPTY_BLOCK_OWNER) == owner
                                    && Integer.valueOf(0).equals(GridPane.getColumnIndex(slot))
                                    && Integer.valueOf(ownerRow + 17).equals(GridPane.getRowIndex(slot)))
                            .findFirst().orElse(owner);
                }
                final Node guideStart = displayStart;
                int visibleSlots = displayStart == owner
                        ? Math.max(1, Math.min(size, 41 - ownerColumn)) : size;
                double guideWidth = Math.max(emptyBlockGuideWidth(grid, guideStart, visibleSlots),
                        size < 8 ? 112 : 0);
                String guideText = size == DEFAULT_EMPTY_BLOCK_SIZE
                        ? EMPTY_BLOCK_GUIDE + " · 41 Plätze"
                        : size + " Plätze";
                Label guide = new Label(guideText);
                guide.setAlignment(Pos.CENTER);
                guide.setPrefSize(guideWidth, 30);
                guide.getProperties().put(EMPTY_BLOCK_OWNER, owner);
                guide.setCursor(Cursor.HAND);
                guide.setTooltip(new Tooltip("Nur im Editor sichtbar – wird nicht gedruckt.\nGröße: "
                        + size + " von " + MAX_EMPTY_BLOCK_SIZE
                        + " Plätzen\nTastatur + / − (auch Numpad): vergrößern / verkleinern."
                        + "\nMitte ziehen: verschieben · Rechtsklick: weitere Größen"));
                installEmptyBlockGuideControls(guide, owner);
                installEmptyBlockGuideHandlers(guide, owner, grid, guideWidth, size);
                boolean selected = selectedEmptyBlocks.contains(owner);
                if (selected) {
                    guide.setEffect(new DropShadow(8, Color.web("#C62828", 0.9)));
                }
                guide.setManaged(false);
                guide.resize(guideWidth, 30);
                guide.setStyle("-fx-background-color: " + (selected ? "#FFF0F0" : "#E9F3FF")
                        + "; -fx-border-color: " + (selected ? "#C62828" : "#4677A8") + "; "
                        + "-fx-border-style: dashed; -fx-border-radius: 5px; -fx-background-radius: 5px; "
                        + "-fx-text-fill: #173B61; -fx-font-size: " + (size == DEFAULT_EMPTY_BLOCK_SIZE ? 14 : 12)
                        + "px; -fx-font-weight: bold;");
                guide.layoutXProperty().bind(Bindings.createDoubleBinding(
                        () -> grid.getLayoutX() + (GridPane.getColumnIndex(guideStart) == 0
                                ? 0 : guideStart.getBoundsInParent().getMinX()),
                        grid.layoutXProperty(), guideStart.boundsInParentProperty()));
                guide.layoutYProperty().bind(Bindings.createDoubleBinding(
                        () -> grid.getLayoutY() + guideStart.getBoundsInParent().getMinY() + 28,
                        grid.layoutYProperty(), guideStart.boundsInParentProperty()));
                emptyBlockOverlay.getChildren().add(guide);
            }
        }
    }

    private void installEmptyBlockGuideControls(Label guide, StackPane owner) {
        Button smaller = new Button("−");
        Button larger = new Button("+");
        for (Button control : List.of(smaller, larger)) {
            control.setFocusTraversable(false);
            control.setMinSize(25, 25);
            control.setPrefSize(25, 25);
            control.setMaxSize(25, 25);
            control.setStyle("-fx-padding: 0; -fx-font-size: 16px; -fx-font-weight: bold; "
                    + "-fx-background-color: #FFFFFF; -fx-border-color: #4677A8; "
                    + "-fx-background-radius: 4px; -fx-border-radius: 4px;");
        }
        int size = emptyBlockSize(owner);
        smaller.setDisable(size <= MIN_EMPTY_BLOCK_SIZE);
        larger.setDisable(size >= MAX_EMPTY_BLOCK_SIZE);
        smaller.setTooltip(new Tooltip("Einen Notenplatz entfernen"));
        larger.setTooltip(new Tooltip("Einen Notenplatz hinzufügen"));
        smaller.setOnAction(event -> {
            changeEmptyBlockSizeFromControl(guide, owner, -1);
            event.consume();
        });
        larger.setOnAction(event -> {
            changeEmptyBlockSizeFromControl(guide, owner, 1);
            event.consume();
        });
        smaller.setOnMouseClicked(event -> {
            changeEmptyBlockSizeFromControl(guide, owner, -1);
            event.consume();
        });
        larger.setOnMouseClicked(event -> {
            changeEmptyBlockSizeFromControl(guide, owner, 1);
            event.consume();
        });
        HBox controls = new HBox(3, smaller, larger);
        controls.setAlignment(Pos.CENTER);
        guide.setGraphic(controls);
        guide.setContentDisplay(ContentDisplay.RIGHT);
        guide.setGraphicTextGap(8);
        guide.setOnContextMenuRequested(event -> {
            if (selectedEmptyBlocks.contains(owner) && hasBlockSelection()
                    && (selectedEmptyBlocks.size() + selectedNoteContainers.size()
                        + selectedPauseMarkers.size() + selectedTextAnnotations.size() > 1)) {
                showSelectionContextMenu(event.getScreenX(), event.getScreenY());
                event.consume();
                return;
            }
            selectEmptyBlockForEditing(guide, owner);
            showEmptyBlockSizeMenu(guide, owner, event.getScreenX(), event.getScreenY());
            event.consume();
        });
    }

    private double emptyBlockGuideWidth(GridPane grid, Node start, int visibleSlots) {
        Integer startColumn = GridPane.getColumnIndex(start);
        Integer startRow = GridPane.getRowIndex(start);
        if (startColumn != null && startRow != null) {
            Node end = grid.getChildren().stream()
                    .filter(slot -> Integer.valueOf(startRow).equals(GridPane.getRowIndex(slot))
                            && Integer.valueOf(startColumn + visibleSlots - 1).equals(GridPane.getColumnIndex(slot)))
                    .findFirst().orElse(null);
            if (end != null) {
                Bounds startBounds = start.getBoundsInParent();
                Bounds endBounds = end.getBoundsInParent();
                double width = endBounds.getMaxX() - startBounds.getMinX();
                if (Double.isFinite(width) && width > 0) {
                    return width;
                }
            }
        }
        return visibleSlots * EMPTY_BLOCK_SLOT_PITCH - NOTE_GAP;
    }

    private double emptyBlockSlotPitch(GridPane grid) {
        for (Node start : grid.getChildren()) {
            Integer column = GridPane.getColumnIndex(start);
            Integer row = GridPane.getRowIndex(start);
            if (column == null || row == null) continue;
            Node next = grid.getChildren().stream()
                    .filter(slot -> Integer.valueOf(row).equals(GridPane.getRowIndex(slot))
                            && Integer.valueOf(column + 1).equals(GridPane.getColumnIndex(slot)))
                    .findFirst().orElse(null);
            if (next == null) continue;
            double pitch = next.getBoundsInParent().getMinX() - start.getBoundsInParent().getMinX();
            if (Double.isFinite(pitch) && pitch > 0) return pitch;
        }
        return EMPTY_BLOCK_SLOT_PITCH;
    }

    private int emptyBlockSize(StackPane owner) {
        Object value = owner.getProperties().get(EMPTY_BLOCK_SIZE);
        return value instanceof Number number
                ? clampEmptyBlockSize(number.intValue()) : DEFAULT_EMPTY_BLOCK_SIZE;
    }

    private void selectEmptyBlockForEditing(Node guide, StackPane owner) {
        clearAllSelection();
        addEmptyBlockToSelection(guide);
    }

    private void showEmptyBlockSizeMenu(Node guide, StackPane owner, double screenX, double screenY) {
        if (activeContextMenu != null) activeContextMenu.hide();
        ContextMenu menu = new ContextMenu();
        registerContextMenuEscape(menu);
        MenuItem smaller = new MenuItem("Um 1 Platz verkleinern");
        MenuItem larger = new MenuItem("Um 1 Platz vergrößern");
        Menu quick = new Menu("Schnellgröße");
        for (int preset : List.of(1, 10, 20, 30, 41)) {
            MenuItem item = new MenuItem(preset + " Plätze");
            item.setOnAction(event -> resizeEmptyBlock(owner, preset));
            quick.getItems().add(item);
        }
        MenuItem custom = new MenuItem("Größe festlegen …");
        custom.setOnAction(event -> {
            TextInputDialog dialog = new TextInputDialog(String.valueOf(emptyBlockSize(owner)));
            dialog.setTitle("Leerblockgröße");
            dialog.setHeaderText("Wie viele Notenplätze soll der Leerblock freilassen?");
            dialog.setContentText("Plätze (1–41):");
            dialog.showAndWait().ifPresent(value -> {
                try {
                    int requested = Integer.parseInt(value.trim());
                    if (requested >= MIN_EMPTY_BLOCK_SIZE && requested <= MAX_EMPTY_BLOCK_SIZE) {
                        resizeEmptyBlock(owner, requested);
                    } else {
                        keyboardStatus.setText("Die Leerblockgröße muss zwischen 1 und 41 liegen.");
                    }
                } catch (NumberFormatException ignored) {
                    keyboardStatus.setText("Bitte eine ganze Zahl zwischen 1 und 41 eingeben.");
                }
            });
        });
        smaller.setOnAction(event -> resizeEmptyBlock(owner, emptyBlockSize(owner) - 1));
        larger.setOnAction(event -> resizeEmptyBlock(owner, emptyBlockSize(owner) + 1));
        MenuItem copy = new MenuItem("Block kopieren (Strg+C)");
        copy.setOnAction(event -> copySelectedBlock());
        menu.getItems().addAll(copy, smaller, larger, new SeparatorMenuItem(), quick, custom);
        activeContextMenu = menu;
        menu.setOnHidden(event -> activeContextMenu = null);
        menu.show(guide, screenX, screenY);
    }

    private void installEmptyBlockGuideHandlers(Label guide, StackPane owner, GridPane grid,
                                                double guideWidth, int size) {
        guide.setOnMouseEntered(event -> hoveredEmptyBlock = owner);
        guide.setOnMouseExited(event -> {
            if (hoveredEmptyBlock == owner) hoveredEmptyBlock = null;
        });
        guide.setOnMousePressed(event -> {
            if (event.getButton() != MouseButton.PRIMARY) return;
            emptyBlockDragOwner = owner;
            emptyBlockDragStartX = event.getSceneX();
            emptyBlockDragStartY = event.getSceneY();
            emptyBlockDragStartPageX = pageCanvas.sceneToLocal(event.getSceneX(), event.getSceneY()).getX();
            emptyBlockDragStartSize = size;
            emptyBlockDragMoved = false;
            emptyBlockDragWasSelected = selectedEmptyBlocks.contains(owner);
            double edge = Math.min(16, Math.max(7, guideWidth / 4));
            emptyBlockResizeLeft = event.getX() <= edge;
            emptyBlockResizeRight = event.getX() >= guideWidth - edge;
            if (emptyBlockResizeLeft || emptyBlockResizeRight) {
                clearAllSelection();
                guide.setCursor(emptyBlockResizeLeft ? Cursor.W_RESIZE : Cursor.E_RESIZE);
            } else {
                clearAllSelection();
                setSelectedNotes(List.of(owner));
                guide.setCursor(Cursor.MOVE);
            }
        });
        guide.setOnMouseDragged(event -> {
            if (emptyBlockDragOwner != owner || !event.isPrimaryButtonDown()) return;
            if (Math.hypot(event.getSceneX() - emptyBlockDragStartX,
                    event.getSceneY() - emptyBlockDragStartY) > 5) {
                emptyBlockDragMoved = true;
            }
            event.consume();
        });
        guide.setOnMouseReleased(event -> {
            if (emptyBlockDragOwner != owner || event.getButton() != MouseButton.PRIMARY) return;
            if (emptyBlockDragMoved) {
                if (emptyBlockResizeLeft || emptyBlockResizeRight) {
                    double currentPageX = pageCanvas.sceneToLocal(event.getSceneX(), event.getSceneY()).getX();
                    double slotPitch = emptyBlockSlotPitch(grid);
                    int delta = (int) Math.round((currentPageX - emptyBlockDragStartPageX)
                            / slotPitch);
                    int newSize = emptyBlockResizeRight
                            ? emptyBlockDragStartSize + delta
                            : emptyBlockDragStartSize - delta;
                    resizeEmptyBlock(owner, newSize);
                } else {
                    clearAllSelection();
                    setSelectedNotes(List.of(owner));
                    moveElementsTo(grid, List.of(new NoteSlot(GridPane.getColumnIndex(owner),
                            GridPane.getRowIndex(owner))), event.getSceneX(), event.getSceneY());
                }
                event.consume();
            }
            guide.setCursor(Cursor.HAND);
            emptyBlockDragOwner = null;
        });
        guide.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && !emptyBlockDragMoved) {
                if (handleEmptyBlockControlClick(guide, owner, event)) {
                    event.consume();
                    return;
                }
                boolean wasSelected = emptyBlockDragWasSelected || selectedEmptyBlocks.contains(owner);
                clearAllSelection();
                if (!wasSelected) addEmptyBlockToSelection(guide);
                event.consume();
            }
        });
    }

    private boolean handleEmptyBlockControlClick(Label guide, StackPane owner, MouseEvent event) {
        if (Boolean.TRUE.equals(guide.getProperties().remove(EMPTY_BLOCK_CONTROL_ACTION))) {
            return true;
        }
        if (!(guide.getGraphic() instanceof HBox controls) || controls.getChildren().size() < 2) {
            return false;
        }
        Button smaller = (Button) controls.getChildren().get(0);
        Button larger = (Button) controls.getChildren().get(1);
        Node target = event.getTarget() instanceof Node node ? node : null;
        while (target != null) {
            if (target == smaller) {
                changeEmptyBlockSizeFromControl(guide, owner, -1);
                return true;
            }
            if (target == larger) {
                changeEmptyBlockSizeFromControl(guide, owner, 1);
                return true;
            }
            target = target.getParent();
        }
        Point2D point = guide.sceneToLocal(event.getSceneX(), event.getSceneY());
        Bounds controlBounds = controls.getBoundsInParent();
        if (!controlBounds.contains(point.getX(), point.getY())) {
            return false;
        }
        double midpoint = controlBounds.getMinX() + controlBounds.getWidth() / 2.0;
        changeEmptyBlockSizeFromControl(guide, owner, point.getX() < midpoint ? -1 : 1);
        return true;
    }

    private void changeEmptyBlockSizeFromControl(Label guide, StackPane owner, int delta) {
        if (Boolean.TRUE.equals(guide.getProperties().putIfAbsent(EMPTY_BLOCK_CONTROL_ACTION, Boolean.TRUE))) {
            return;
        }
        resizeEmptyBlock(owner, emptyBlockSize(owner) + delta);
        Platform.runLater(() -> guide.getProperties().remove(EMPTY_BLOCK_CONTROL_ACTION));
    }

    private void resizeEmptyBlock(StackPane owner, int requestedSize) {
        GridPane grid = findNoteGrid(owner);
        Integer column = GridPane.getColumnIndex(owner);
        Integer row = GridPane.getRowIndex(owner);
        if (grid == null || column == null || row == null) return;
        int newSize = clampEmptyBlockSize(requestedSize);
        List<SerializedGridToken> previous = collectGridTokens(grid);
        int index = -1;
        for (int i = 0; i < previous.size(); i++) {
            SerializedGridToken token = previous.get(i);
            if (isEmptyBlockToken(token.token()) && token.column() == column && token.row() == row) {
                index = i;
                break;
            }
        }
        if (index < 0 || emptyBlockSize(previous.get(index).token()) == newSize) return;
        List<IndexedSlur> slurs = captureSlurMovePlans(grid, previous);
        List<SerializedGridToken> replacement = new ArrayList<>(previous);
        replacement.set(index, new SerializedGridToken(emptyBlockToken(newSize), column, row, false));
        if (!canFitGridTokens(replacement)) {
            reportInsertionFailure("Der Leerblock passt in dieser Größe nicht mehr auf die Seite.");
            return;
        }
        markDocumentDirty();
        List<Integer> noteIdentities = replacement.stream()
                .filter(token -> !token.pause() && isNoteToken(token.token()))
                .map(token -> noteIndexForSlot(previous, token.column(), token.row()))
                .toList();
        rebuildGridCompact(grid, replacement);
        restoreMovedSlurs(grid, slurs, noteIdentities);
        clearAllSelection();
        StackPane replacementOwner = (StackPane) findGridSlotNode(grid, column, row);
        hoveredEmptyBlock = null;
        for (Node guide : emptyBlockOverlay.getChildren()) {
            if (guide.getProperties().get(EMPTY_BLOCK_OWNER) == replacementOwner) {
                addEmptyBlockToSelection(guide);
                break;
            }
        }
    }

    private void addEmptyBlockToSelection(Node guide) {
        if (guide.getProperties().get(EMPTY_BLOCK_OWNER) instanceof StackPane owner) {
            selectedEmptyBlocks.add(owner);
            guide.setEffect(new DropShadow(8, Color.web("#C62828", 0.9)));
        }
    }

    private void setupAllNoteButtons() {
        List<Button> noteButtons = List.of(
                Cis_Des, D, Dis_Es, E, F, F_1, Fis_Ges, G, Gis_As,
                A, Ais_B, H, C1, Cis_Des1, D1, Dis_Es1, E1,
                Fis_Ges1, F1, G1, Gis_As1, A1
        );

        for (Button btn : noteButtons) {
            setupNoteButton(btn);
        }
    }
    private void setupNoteButton(Button button) {
        noteInputButtons.add(button);
        button.setOnMouseClicked(event -> {

            String noteName = button.getText();

            if (event.getButton() == MouseButton.PRIMARY) {
                addOrReplaceNote(noteName, NoteModifier.NORMAL);
            }

            else if (event.getButton() == MouseButton.SECONDARY) {
                showNoteContextMenu(button, noteName,
                        event.getScreenX(), event.getScreenY());
            }
        });
    }

    private void showNoteContextMenu(Button source, String baseNote, double x, double y) {
        if (activeContextMenu != null) {
            activeContextMenu.hide();
        }

        ContextMenu menu = new ContextMenu();
        registerContextMenuEscape(menu);
        activeContextMenu = menu;

        boolean allowOktav = !NO_OKTAV_NOTES.contains(baseNote);

        MenuItem lang = new MenuItem("Lang (-)");
        MenuItem kurz = new MenuItem("Kurz (•)");
        MenuItem feste = new MenuItem("Feste (f)");

        lang.setOnAction(e -> addOrReplaceNote(baseNote, NoteModifier.LANG));
        kurz.setOnAction(e -> addOrReplaceNote(baseNote, NoteModifier.KURZ));
        feste.setOnAction(e -> addOrReplaceNote(baseNote, NoteModifier.FESTE));
        menu.getItems().addAll(lang, kurz, feste);
        if (allowOktav) {
            MenuItem oktav = new MenuItem("Oktav (x)");
            MenuItem oktavLang = new MenuItem("Oktav + Lang (x + -)");
            MenuItem oktavKurz = new MenuItem("Oktav + Kurz (x + •)");

            oktavLang.setOnAction(e -> addOrReplaceNote(baseNote, NoteModifier.OKTAV_LANG));
            oktavKurz.setOnAction(e -> addOrReplaceNote(baseNote, NoteModifier.OKTAV_KURZ));

            oktav.setOnAction(e -> addOrReplaceNote(baseNote, NoteModifier.OKTAV));


            menu.getItems().addAll(
                    oktav,
                    new SeparatorMenuItem(),
                    oktavLang,
                    oktavKurz
            );
        }

        menu.setOnHidden(e -> activeContextMenu = null);

        menu.show(source, x, y);
    }

    /**
     * Fügt eine neue Note ein oder ersetzt die zuvor auf der Seite
     * ausgewählte Note. Die Auswahl wird nach dem Ersetzen aufgehoben.
     */
    private void addOrReplaceNote(String baseNote, NoteModifier modifier) {
        if (selectedNoteContainer == null) {
            addNote(baseNote, modifier);
            return;
        }
        replaceSelectedNote(baseNote, modifier);
    }

    private void selectNote(StackPane noteContainer, GridPane grid) {
        if (selectedNoteContainer == noteContainer) {
            clearNoteSelection();
            return;
        }

        setSelectedNotes(List.of(noteContainer));
        selectedNoteGrid = grid;
    }

    private void selectClickedNote(StackPane note, GridPane grid, MouseEvent event) {
        if (!event.isControlDown() && !event.isShortcutDown()) {
            selectNote(note, grid);
            return;
        }
        List<StackPane> notes = new ArrayList<>(selectedNoteContainers);
        if (!notes.remove(note)) notes.add(note);
        setSelectedNotes(notes);
        selectedNoteGrid = notes.isEmpty() ? null : findNoteGrid(notes.getFirst());
    }

    private void setSelectedNotes(Collection<StackPane> notes) {
        clearNoteSelection();
        clearNonNoteSelection();
        selectedNoteContainers.addAll(notes);
        if (selectedNoteContainers.isEmpty()) {
            return;
        }
        selectedNoteContainer = selectedNoteContainers.get(0);
        applySelectedNoteStyle(selectedNoteContainer);
        for (StackPane note : selectedNoteContainers) {
            if (note != selectedNoteContainer) {
                applySelectedNoteStyle(note);
            }
        }
        if (selectedNoteContainers.size() >= 2) {
            updateSlurSelectionLabel(selectedNoteContainers.size() +
                    " Noten markiert – jetzt Bogen einfügen.");
        }
    }

    private void applySelectedNoteStyle(StackPane note) {
        note.setEffect(new DropShadow(8, Color.web("#C62828", 0.9)));
        if (note.getProperties().get("selectionBox") instanceof Rectangle) {
            return;
        }
        Rectangle box = new Rectangle(NOTE_SLOT_WIDTH + 6, 93);
        box.setFill(Color.TRANSPARENT);
        box.setStroke(Color.web("#C62828"));
        box.setStrokeWidth(2.0);
        box.setArcWidth(7);
        box.setArcHeight(7);
        box.setMouseTransparent(false);
        box.setPickOnBounds(true);
        box.setManaged(false);
        box.setTranslateX(-3);
        box.setTranslateY(-3);
        note.getChildren().add(box);
        note.getProperties().put("selectionBox", box);
        installNoteSelectionHandler(box, note, findNoteGrid(note));
    }

    private void installNoteSelectionHandler(Node node, StackPane noteContainer, GridPane grid) {
        node.setCursor(Cursor.HAND);
        node.setOnDragDetected(event -> {
            if (event.getButton() != MouseButton.PRIMARY) return;
            if (isRepeatMarker(noteContainer) && event.getTarget() instanceof Ellipse) return;
            // Repeat signs can be grabbed immediately at their bars or cap.
            if (isRepeatMarker(noteContainer) && !selectedNoteContainers.contains(noteContainer)) {
                setSelectedNotes(List.of(noteContainer));
            }
            if (selectedNoteContainers.isEmpty()
                    || !selectedNoteContainers.contains(noteContainer)) {
                return;
            }
            Integer column = GridPane.getColumnIndex(noteContainer);
            Integer row = GridPane.getRowIndex(noteContainer);
            GridPane sourceGrid = findNoteGrid(noteContainer);
            if (sourceGrid == null || column == null || row == null) {
                return;
            }
            if (selectedNoteContainers.size() > 1
                    && selectedNoteContainers.stream().anyMatch(selected -> findNoteGrid(selected) != sourceGrid)) {
                return;
            }

            Dragboard dragboard = node.startDragAndDrop(TransferMode.MOVE);
            ClipboardContent content = new ClipboardContent();
            String page = sourceGrid == Gridpane1 ? "Seite1" : "Seite2";
            content.putString("MOVE|" + page + "|" + column + "|" + row);
            dragboard.setContent(content);
            event.consume();
        });
        node.setOnMouseClicked(event -> {
            if (isRepeatMarker(noteContainer) && event.getTarget() instanceof Ellipse) return;
            if (event.getButton() == MouseButton.PRIMARY) {
                selectClickedNote(noteContainer, grid, event);
                event.consume();
            } else if (event.getButton() == MouseButton.SECONDARY) {
                if (!selectedNoteContainers.contains(noteContainer)) {
                    setSelectedNotes(List.of(noteContainer));
                }
                showSelectionContextMenu(event.getScreenX(), event.getScreenY());
                event.consume();
            }
        });
    }

    private boolean hasBlockSelection() {
        return !selectedNoteContainers.isEmpty() || !selectedEmptyBlocks.isEmpty()
                || !selectedPauseMarkers.isEmpty() || !selectedTextAnnotations.isEmpty();
    }

    private boolean hasCopiedBlock() {
        return Clipboard.getSystemClipboard().hasContent(BLOCK_CLIPBOARD);
    }

    private void copySelectedBlock() {
        List<String> tokens = new ArrayList<>();
        List<IndexedSlur> slurs = new ArrayList<>();
        List<CopiedText> texts = new ArrayList<>();
        for (GridPane grid : List.of(Gridpane1, Gridpane2)) {
            Map<NoteSlot, Integer> indices = new HashMap<>();
            for (SerializedGridToken token : collectGridTokens(grid)) {
                Node node = findGridSlotNode(grid, token.column(), token.row());
                boolean selected = token.pause()
                        ? selectedPauseMarkers.stream().anyMatch(marker -> marker.grid == grid && !marker.free
                            && marker.column == token.column() && marker.row == token.row())
                        : selectedNoteContainers.contains(node) || selectedEmptyBlocks.contains(node);
                if (selected) {
                    if (isNoteToken(token.token())) indices.put(new NoteSlot(token.column(), token.row()), tokens.size());
                    tokens.add(token.token());
                }
            }
            for (SlurAnnotation slur : slurAnnotations) {
                if (slur.grid == grid && slur.slots.stream().allMatch(indices::containsKey)) {
                    slurs.add(new IndexedSlur(slur.slots.stream().map(indices::get).toList(), slur.heightOffset));
                }
            }
            for (PageTextAnnotation annotation : textAnnotations) {
                if (annotation.grid == grid && selectedTextAnnotations.contains(annotation.text)) {
                    Text text = annotation.text;
                    texts.add(new CopiedText(text.getText(), text.getLayoutX() - (grid == Gridpane2 ? 631 : 0),
                            text.getLayoutY(), (int) Math.round(text.getFont().getSize())));
                }
            }
            for (PauseMarker marker : selectedPauseMarkers) {
                if (marker.grid == grid && marker.free) {
                    tokens.add("PAUSE_FREI|" + (marker.line.getLayoutX() - (grid == Gridpane2 ? 631 : 0))
                            + "|" + marker.line.getLayoutY());
                }
            }
        }
        if (tokens.isEmpty() && texts.isEmpty()) return;
        StringBuilder data = new StringBuilder();
        tokens.forEach(token -> data.append("TOKEN|").append(token).append('\n'));
        for (IndexedSlur slur : slurs) {
            data.append("SLUR|").append(slur.indices().stream().map(String::valueOf)
                    .collect(java.util.stream.Collectors.joining(","))).append('\n');
            if (slur.heightOffset() != 0) data.append("SLUR_HEIGHT|").append(slur.heightOffset()).append('\n');
        }
        texts.forEach(text -> data.append("TEXT|").append(encodeText(text.value())).append('|')
                .append(text.x()).append('|').append(text.y()).append('|').append(text.size()).append('\n'));
        ClipboardContent content = new ClipboardContent();
        content.put(BLOCK_CLIPBOARD, ByteBuffer.wrap(data.toString().getBytes(StandardCharsets.UTF_8)));
        if (!Clipboard.getSystemClipboard().setContent(content)) {
            keyboardStatus.setText("Der Block konnte nicht in die Zwischenablage kopiert werden. Bitte erneut versuchen.");
            return;
        }
        keyboardStatus.setText("Block kopiert. Mit Strg+V auf der aktiven Seite oder in einem anderen Fenster einfügen.");
    }

    private CopiedBlock readCopiedBlock() {
        Object clipboardData = Clipboard.getSystemClipboard().getContent(BLOCK_CLIPBOARD);
        String data = switch (clipboardData) {
            case ByteBuffer bytes -> StandardCharsets.UTF_8.decode(bytes.asReadOnlyBuffer()).toString();
            case String text -> text;
            case null, default -> null;
        };
        if (data == null) return null;
        List<String> tokens = new ArrayList<>();
        List<IndexedSlur> slurs = new ArrayList<>();
        List<CopiedText> texts = new ArrayList<>();
        try {
            for (String line : data.lines().toList()) {
                if (line.startsWith("TOKEN|")) tokens.add(line.substring(6));
                else if (line.startsWith("SLUR|")) slurs.add(new IndexedSlur(Arrays.stream(line.substring(5).split(","))
                        .map(Integer::parseInt).toList(), 0));
                else if (line.startsWith("SLUR_HEIGHT|") && !slurs.isEmpty()) {
                    int height = clampSlurHeight(Integer.parseInt(line.substring("SLUR_HEIGHT|".length())));
                    slurs.set(slurs.size() - 1, new IndexedSlur(slurs.getLast().indices(), height));
                }
                else if (line.startsWith("TEXT|")) {
                    String[] parts = line.split("\\|", 5);
                    texts.add(new CopiedText(decodeText(parts[1]), Double.parseDouble(parts[2]),
                            Double.parseDouble(parts[3]), Integer.parseInt(parts[4])));
                }
            }
            return tokens.isEmpty() && texts.isEmpty() ? null : new CopiedBlock(tokens, slurs, texts);
        } catch (RuntimeException exception) {
            keyboardStatus.setText("Der kopierte Block konnte nicht gelesen werden.");
            return null;
        }
    }

    private void pasteCopiedBlock() {
        CopiedBlock block = readCopiedBlock();
        if (block == null) return;
        List<SerializedGridToken> preview = block.tokens().stream()
                .filter(token -> !token.startsWith("PAUSE_FREI|"))
                .map(token -> new SerializedGridToken(token, -1, -1, token.equals("PAUSENSTRICH"))).toList();
        if (!canFitGridTokens(preview, columnOffset, rowOffset)
                || (rowOffset >= 119 && !preview.isEmpty())) {
            reportInsertionFailure("Für den kopierten Block reicht der Platz auf dieser Seite nicht. Bitte die andere Seite wählen.");
            return;
        }
        markDocumentDirty();
        boolean suspended = historySuspended;
        historySuspended = true;
        try {
            clearAllSelection();
            Map<Integer, NoteSlot> pastedSlots = new HashMap<>();
            for (int i = 0; i < block.tokens().size(); i++) {
                String token = block.tokens().get(i);
                if (isNoteToken(token)) pastedSlots.put(i, new NoteSlot(columnOffset, rowOffset));
                if (token.startsWith("PAUSE_FREI|")) {
                    String[] parts = token.split("\\|", 3);
                    token = "PAUSE_FREI|" + (Double.parseDouble(parts[1]) + (activeGridPane == Gridpane2 ? 631 : 0))
                            + "|" + parts[2];
                }
                appendSerializedToken(token);
            }
            for (IndexedSlur slur : block.slurs()) {
                if (slur.indices().stream().allMatch(pastedSlots::containsKey)) {
                    restoreSlur(activeGridPane, slur.indices().stream().map(pastedSlots::get).toList(), slur.heightOffset());
                }
            }
            for (CopiedText text : block.texts()) {
                addTextAnnotation(text.value(), new Point2D(text.x() + (activeGridPane == Gridpane2 ? 631 : 0), text.y()), text.size());
            }
            keyboardStatus.setText("Block auf der aktiven Seite eingefügt.");
        } finally {
            historySuspended = suspended;
        }
    }

    private void showSelectionContextMenu(double screenX, double screenY) {
        if (activeContextMenu != null) {
            activeContextMenu.hide();
        }

        ContextMenu menu = new ContextMenu();
        registerContextMenuEscape(menu);
        MenuItem clear = new MenuItem("Auswahl aufheben");
        MenuItem delete = new MenuItem("Ausgewählte Elemente löschen");
        MenuItem slur = new MenuItem("Bogen über Auswahl");

        clear.setOnAction(event -> clearNoteSelection());
        delete.setOnAction(event -> deleteSelectedNotesAndCompact());
        slur.setDisable(selectedNoteContainers.size() < 2 ||
                selectedNoteContainers.stream().anyMatch(this::isRepeatMarker));
        slur.setOnAction(this::handleAddSlurAction);

        MenuItem copy = new MenuItem("Block kopieren (Strg+C)");
        copy.setOnAction(event -> copySelectedBlock());
        MenuItem paste = new MenuItem("Block einfügen (Strg+V)");
        paste.setDisable(!hasCopiedBlock());
        paste.setOnAction(event -> pasteCopiedBlock());
        menu.getItems().addAll(copy, paste, clear, delete, new SeparatorMenuItem(), slur);
        if (selectedNoteContainers.size() == 1) {
            StackPane note = selectedNoteContainers.iterator().next();
            if (attachedRepeat(tokenForGridNode(note)) != null) {
                Menu repeat = new Menu("Wiederholungszeichen am Griff");
                for (Wiederholungsart style : Wiederholungsart.values()) {
                    MenuItem option = new MenuItem(switch (style) {
                        case ANFANG -> "Wiederholungsanfang";
                        case MITTE -> "Wiederholungsmitte";
                        case ENDE -> "Wiederholungsende";
                        case EINZELSTRICH -> "Normaler Strich";
                        case DOPPELSTRICH -> "Doppelstrich";
                        case GESTRICHELT -> "Gestrichelter Strich";
                    });
                    option.setOnAction(event -> changeAttachedRepeat(note, style));
                    repeat.getItems().add(option);
                }
                MenuItem remove = new MenuItem("Zeichen entfernen");
                remove.setOnAction(event -> changeAttachedRepeat(note, null));
                repeat.getItems().addAll(new SeparatorMenuItem(), remove);
                menu.getItems().add(repeat);
            }
        }
        activeContextMenu = menu;
        menu.setOnHidden(event -> activeContextMenu = null);
        menu.show(pageCanvas, screenX, screenY);
    }

    @FXML
    private void handleClearNoteSelectionAction(ActionEvent event) {
        clearNoteSelection();
    }

    @FXML
    private void handleDeleteSelectedNotesAction(ActionEvent event) {
        deleteSelectedNotesAndCompact();
    }

    private void deleteSelectedNotesAndCompact() {
        if (selectedNoteContainers.isEmpty() && selectedPauseMarkers.isEmpty() && selectedEmptyBlocks.isEmpty()) {
            return;
        }

        markDocumentDirty();

        Set<StackPane> selectedEmptyOwners = new LinkedHashSet<>(selectedEmptyBlocks);
        selectedEmptyOwners.addAll(selectedNoteContainers.stream()
                .filter(owner -> EMPTY_BLOCK.equals(owner.getUserData()))
                .toList());
        Set<StackPane> selected = new LinkedHashSet<>(selectedNoteContainers);
        selected.addAll(selectedEmptyOwners);
        Set<PauseMarker> selectedPauses = Set.copyOf(selectedPauseMarkers);
        for (PauseMarker marker : selectedPauses) {
            removePauseMarker(marker);
        }
        if (selected.isEmpty()) {
            clearAllSelection();
            return;
        }
        Set<GridPane> affectedGrids = selected.stream()
                .map(this::findNoteGrid)
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));

        for (GridPane grid : affectedGrids) {
            Set<NoteSlot> selectedSlots = new LinkedHashSet<>();
            for (StackPane selectedNode : selected) {
                if (findNoteGrid(selectedNode) == grid) {
                    selectedSlots.add(new NoteSlot(GridPane.getColumnIndex(selectedNode),
                            GridPane.getRowIndex(selectedNode)));
                }
            }
            for (Node node : grid.getChildren()) {
                if (node instanceof StackPane slot
                        && slot.getProperties().get(EMPTY_BLOCK_OWNER) instanceof StackPane owner
                        && selectedEmptyOwners.contains(owner)) {
                    selectedSlots.add(new NoteSlot(GridPane.getColumnIndex(slot),
                            GridPane.getRowIndex(slot)));
                }
            }
            List<SerializedGridToken> previousTokens = collectGridTokens(grid);
            List<IndexedSlur> slurs = captureSlurMovePlans(grid, previousTokens);
            List<SerializedGridToken> remainingTokens = previousTokens.stream()
                    .filter(token -> token.pause()
                            || (!isSelectableToken(token.token()) && !EMPTY_BLOCK.equals(token.token())) ||
                            !selectedSlots.contains(new NoteSlot(token.column(), token.row())))
                    .toList();
            List<Integer> remainingNoteIdentities = remainingTokens.stream()
                    .filter(token -> !token.pause() && isNoteToken(token.token()))
                    .map(token -> noteIndexForSlot(previousTokens, token.column(), token.row()))
                    .toList();
            rebuildGridCompact(grid, remainingTokens);
            restoreMovedSlurs(grid, slurs, remainingNoteIdentities);
        }
        clearAllSelection();
    }

    private boolean isNoteToken(String token) {
        if (token == null) return false;
        String base = token.split("\\|", 2)[0];
        return NOTE_KEYS.containsValue(base) || Model.isCustomGrip(base);
    }

    private boolean isEmptyBlockToken(String token) {
        return token != null && (EMPTY_BLOCK.equals(token) || token.startsWith(EMPTY_BLOCK + "|"));
    }

    private int emptyBlockSize(String token) {
        if (!isEmptyBlockToken(token)) return 0;
        int separator = token.indexOf('|');
        if (separator < 0) return DEFAULT_EMPTY_BLOCK_SIZE;
        String encodedSize = token.substring(separator + 1);
        if (!encodedSize.startsWith("SIZE|")) {
            // `LEERBLOCK|<alte Länge>` ist das bisherige Dateiformat und
            // bezeichnet weiterhin einen vollständigen Standardblock.
            return DEFAULT_EMPTY_BLOCK_SIZE;
        }
        try {
            return clampEmptyBlockSize(Integer.parseInt(encodedSize.substring("SIZE|".length())));
        } catch (NumberFormatException ignored) {
            return DEFAULT_EMPTY_BLOCK_SIZE;
        }
    }

    private int clampEmptyBlockSize(int size) {
        return Math.max(MIN_EMPTY_BLOCK_SIZE, Math.min(MAX_EMPTY_BLOCK_SIZE, size));
    }

    private String emptyBlockToken(int size) {
        int clamped = clampEmptyBlockSize(size);
        return clamped == DEFAULT_EMPTY_BLOCK_SIZE ? EMPTY_BLOCK : EMPTY_BLOCK + "|SIZE|" + clamped;
    }

    private boolean isRepeatToken(String token) {
        return token != null && token.startsWith("WIEDERHOLUNG|");
    }

    private boolean isMovableToken(String token) {
        return isNoteToken(token) || isRepeatToken(token) || isEmptyBlockToken(token);
    }

    private boolean isSelectableToken(String token) {
        return isMovableToken(token);
    }

    private List<SerializedGridToken> collectGridTokens(GridPane grid) {
        List<SerializedGridToken> tokens = new ArrayList<>();
        for (Node node : grid.getChildren()) {
            if (!(node instanceof StackPane)) {
                continue;
            }
            String token = tokenForGridNode(node);
            Integer column = GridPane.getColumnIndex(node);
            Integer row = GridPane.getRowIndex(node);
            if (token != null && column != null && row != null) {
                if (EMPTY_BLOCK.equals(token) && node instanceof StackPane owner) {
                    token = emptyBlockToken((Integer) owner.getProperties()
                            .getOrDefault(EMPTY_BLOCK_SIZE, DEFAULT_EMPTY_BLOCK_SIZE));
                }
                tokens.add(new SerializedGridToken(token, column, row, false));
            }
        }
        for (PauseMarker marker : pauseMarkers) {
            if (marker.grid == grid && !marker.free) {
                tokens.add(new SerializedGridToken("PAUSENSTRICH", marker.column, marker.row, true));
            }
        }
        tokens.sort(Comparator.comparingInt(SerializedGridToken::row)
                .thenComparingInt(SerializedGridToken::column)
                .thenComparingInt(token -> token.pause() ? 0 : 1));
        return tokens;
    }

    private void rebuildGridCompact(GridPane grid, List<SerializedGridToken> tokens) {
        boolean wasHistorySuspended = historySuspended;
        historySuspended = true;
        try {
            GridPane oldActiveGrid = activeGridPane;
            int oldRowOffset = rowOffset;
            int oldColumnOffset = columnOffset;

            List<PauseMarker> freeMarkers = pauseMarkers.stream()
                    .filter(marker -> marker.grid == grid && marker.free).toList();
            removePauseMarkersForGrid(grid);
            removeSlursForGrid(grid);
            grid.getChildren().clear();

            activeGridPane = grid;
            rowOffset = 1;
            columnOffset = 0;
            syncActivePageOffset();
            for (SerializedGridToken token : tokens) {
                appendSerializedToken(token.token());
            }
            for (PauseMarker marker : freeMarkers) {
                pauseMarkers.add(marker);
                pauseOverlay.getChildren().add(marker.line);
                pauseHitOverlay.getChildren().add(marker.hitArea);
            }

            if (oldActiveGrid != grid) {
                activeGridPane = oldActiveGrid;
                rowOffset = oldRowOffset;
                columnOffset = oldColumnOffset;
                if (oldActiveGrid != null) {
                    syncActivePageOffset();
                }
            }
            refreshEmptyBlockGuides();
        } finally {
            historySuspended = wasHistorySuspended;
        }
    }

    private void appendSerializedToken(String token) {
        if (restoreSpecialToken(token)) {
            syncActivePageOffset();
            return;
        }

        if (!isNoteToken(token)) return;
        String[] parts = token.split("\\|", 3);
        addNote(parts[0], serializedModifier(parts), attachedRepeat(token));
    }

    private static NoteModifier serializedModifier(String[] parts) {
        if (parts.length >= 2) {
            try {
                return NoteModifier.valueOf(parts[1]);
            } catch (IllegalArgumentException ignored) {
                // Alte oder unbekannte Dateien werden als normale Note geladen.
            }
        }
        return NoteModifier.NORMAL;
    }

    private Wiederholungsart attachedRepeat(String token) {
        if (!isNoteToken(token)) return null;
        String[] parts = token.split("\\|", 3);
        if (parts.length < 3) return null;
        try {
            return Wiederholungsart.valueOf(parts[2]);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private void removeSlursForGrid(GridPane grid) {
        slurAnnotations.removeIf(annotation -> {
            if (annotation.grid == grid) {
                removeSlurVisuals(annotation.path);
                return true;
            }
            return false;
        });
    }

    private void clearNoteSelection() {
        for (StackPane note : selectedNoteContainers) {
            note.setEffect(null);
            if (note.getProperties().remove("selectionBox") instanceof Node box) {
                note.getChildren().remove(box);
            }
        }
        selectedNoteContainers.clear();
        selectedNoteContainer = null;
        selectedNoteGrid = null;
    }

    private void replaceSelectedNote(String baseNote, NoteModifier modifier) {
        List<SelectedNoteTarget> targets = selectedNoteContainers.stream()
                .map(note -> new SelectedNoteTarget(
                        note,
                        findNoteGrid(note),
                        GridPane.getColumnIndex(note),
                        GridPane.getRowIndex(note)))
                .filter(target -> target.grid() != null && target.column() != null &&
                        target.row() != null && target.row() < 119)
                .toList();
        if (targets.isEmpty()) {
            addNote(baseNote, modifier);
            return;
        }

        recordUndoCheckpoint();
        boolean wasHistorySuspended = historySuspended;
        historySuspended = true;
        try {
            // Den Einfügezeiger und beide Seitenpositionen sichern: Das Ersetzen
            // darf nicht beeinflussen, wo die nächste neue Note landet.
            GridPane oldActiveGrid = activeGridPane;
            int oldRowOffset = rowOffset;
            int oldColumnOffset = columnOffset;
            int oldRowOffset1 = rowOffset1;
            int oldColumnOffset1 = columnOffset1;
            int oldRowOffset2 = rowOffset2;
            int oldColumnOffset2 = columnOffset2;

            for (SelectedNoteTarget target : targets) {
                removeNoteSlot(target.grid(), target.container(), target.column(), target.row());
            }
            clearNoteSelection();

            for (SelectedNoteTarget target : targets) {
                activeGridPane = target.grid();
                rowOffset = target.row();
                columnOffset = target.column();
                addNote(baseNote, modifier, attachedRepeat(tokenForGridNode(target.container())));
            }

            activeGridPane = oldActiveGrid;
            rowOffset = oldRowOffset;
            columnOffset = oldColumnOffset;
            rowOffset1 = oldRowOffset1;
            columnOffset1 = oldColumnOffset1;
            rowOffset2 = oldRowOffset2;
            columnOffset2 = oldColumnOffset2;
            if (oldActiveGrid != null) {
                syncActivePageOffset();
            }
        } finally {
            historySuspended = wasHistorySuspended;
        }
    }

    private GridPane findNoteGrid(StackPane noteContainer) {
        if (Gridpane1.getChildren().contains(noteContainer)) {
            return Gridpane1;
        }
        if (Gridpane2.getChildren().contains(noteContainer)) {
            return Gridpane2;
        }
        return null;
    }

    private record SelectedNoteTarget(StackPane container, GridPane grid,
                                      Integer column, Integer row) {
    }

    private void removeNoteSlot(GridPane grid, StackPane noteContainer, int column, int row) {
        grid.getChildren().removeIf(node -> {
            if (node == noteContainer) {
                return true;
            }
            Integer nodeColumn = GridPane.getColumnIndex(node);
            Integer nodeRow = GridPane.getRowIndex(node);
            if (!Objects.equals(nodeColumn, column) || nodeRow == null ||
                    nodeRow < row || nodeRow > row + 8) {
                return false;
            }
            // Ellipsen und das optionale Oktav-X gehören zu diesem Notenslot.
            // Wiederholungszeichen tragen eigene UserData und bleiben erhalten.
            return node instanceof Ellipse ||
                    (node instanceof StackPane && node.getUserData() == null);
        });
        removePauseMarker(grid, column, row);
    }


    private void addModifierVisual(StackPane container, NoteModifier modifier) {

        switch (modifier) {

            case OKTAV -> addX(container);

            case LANG -> addLine(container, -8);

            case KURZ -> addDot(container, -8);

            case FESTE -> addText(container, "f", -14);

            case OKTAV_LANG -> {
                addX(container);
                addLine(container, -3);
            }

            case OKTAV_KURZ -> {
                addX(container);
                addDot(container, -4);
            }

            default -> {}
        }
    }

    private void addX(StackPane container) {
        Text x = new Text("x");
        x.setFont(Font.font("Arial", FontWeight.BOLD, 15));
        StackPane.setAlignment(x, Pos.TOP_CENTER);
        StackPane.setMargin(x, new Insets(-18, 0, 0, 0));
        container.getChildren().add(x);
    }

    private void addLine(StackPane container, int offsetY) {
        Line line = new Line(-3.5, 0, 3.5, 0);
        line.setStrokeWidth(1.5);
        StackPane.setAlignment(line, Pos.TOP_CENTER);
        StackPane.setMargin(line, new Insets(offsetY, 0, 0, 0));
        container.getChildren().add(line);
    }

    private void addDot(StackPane container, int offsetY) {
        Circle dot = new Circle(1.8, Color.BLACK);
        StackPane.setAlignment(dot, Pos.TOP_CENTER);
        StackPane.setMargin(dot, new Insets(offsetY, 0, 0, 0));
        container.getChildren().add(dot);
    }

    private void addText(StackPane container, String text, int offsetY) {
        Text t = new Text(text);
        t.setFont(Font.font("Arial", FontWeight.BOLD, 13));
        StackPane.setAlignment(t, Pos.TOP_CENTER);
        StackPane.setMargin(t, new Insets(offsetY, 0, 0, 0));
        container.getChildren().add(t);
    }

    private void addNote(String baseNote, NoteModifier modifier) {
        addNote(baseNote, modifier, null);
    }

    private void addNote(String baseNote, NoteModifier modifier, Wiederholungsart repeat) {

        String finalNoteName = baseNote;
        // Oktav-Modifier sollten die Oktav-Griffbildung verwenden
        if (modifier.isOctave()) {
            finalNoteName = baseNote + "_Oktav";
        }

        boolean[] griff = model.getGriff(finalNoteName);
        drawGriffOnGrid(griff, baseNote + "|" + modifier.name(), modifier, repeat);
    }

    private void styleButtonsOtherButtons(Button button) {
        boolean primary = button == Speichern || button == Laden || button == printGridPaneButton;
        boolean tool = button == Wiederholungszeichen || button == pauseStrokeButton || button == addFreeTextButton;

        String normalBackground = primary ? "#2563EB" : tool ? "#0F766E" : "#FFFFFF";
        String normalBorder = primary ? "#1D4ED8" : tool ? "#0D9488" : "#D5E0EC";
        String normalText = (primary || tool) ? "#FFFFFF" : "#203040";
        String hoverBackground = primary ? "#1D4ED8" : tool ? "#115E59" : "#EEF4FB";
        String hoverBorder = primary ? "#1E40AF" : tool ? "#0F766E" : "#3B82F6";
        String weight = "-fx-font-weight: 600; ";

        String normalStyle = "-fx-background-color: " + normalBackground + "; " +
                "-fx-border-color: " + normalBorder + "; " +
                "-fx-border-width: 1px; " +
                "-fx-font-size: 13px; " +
                weight +
                "-fx-text-fill: " + normalText + "; " +
                "-fx-background-radius: 10px; " +
                "-fx-border-radius: 10px; " +
                "-fx-padding: 8 12;";
        String hoverStyle = "-fx-background-color: " + hoverBackground + "; " +
                "-fx-border-color: " + hoverBorder + "; " +
                "-fx-border-width: 1px; " +
                "-fx-font-size: 13px; " +
                weight +
                "-fx-text-fill: " + normalText + "; " +
                "-fx-background-radius: 10px; " +
                "-fx-border-radius: 10px; " +
                "-fx-padding: 8 12;";

        button.setStyle(normalStyle);
        button.setOnMouseEntered(e -> button.setStyle(hoverStyle));
        button.setOnMouseExited(e -> button.setStyle(normalStyle));
        button.setCursor(Cursor.HAND);
        button.setPrefWidth(150);
        button.setPrefHeight(42);
    }

    private void styleHelpButton(Button button) {
        String normalStyle = "-fx-background-color: transparent; " +
                "-fx-border-color: transparent; " +
                "-fx-text-fill: #1565C0; " +
                "-fx-font-size: 13px; " +
                "-fx-font-weight: bold; " +
                "-fx-underline: true; " +
                "-fx-padding: 2 4; " +
                "-fx-alignment: CENTER_LEFT; " +
                "-fx-cursor: hand;";
        // Der Hilfe-/Kontakt-Link bleibt auch beim Überfahren ohne Hintergrund.
        String hoverStyle = normalStyle;
        button.setStyle(normalStyle);
        button.setPrefWidth(Region.USE_COMPUTED_SIZE);
        button.setMaxWidth(Region.USE_COMPUTED_SIZE);
        button.setPrefHeight(28);
        button.setOnMouseEntered(event -> button.setStyle(hoverStyle));
        button.setOnMouseExited(event -> button.setStyle(normalStyle));
    }

    private void styleButtonsNotes(Button button) {
        String normalStyle = "-fx-background-color: #FFFFFF; " +
                "-fx-border-color: #D5E0EC; " +
                "-fx-border-width: 1px; " +
                "-fx-font-size: 11px; " +
                "-fx-font-weight: 600; " +
                "-fx-text-fill: #203040; " +
                "-fx-background-radius: 10px; " +
                "-fx-border-radius: 10px; " +
                "-fx-padding: 3 3 4 3;";
        String hoverStyle = "-fx-background-color: #EAF3FF; " +
                "-fx-border-color: #3B82F6; " +
                "-fx-border-width: 1px; " +
                "-fx-font-size: 11px; " +
                "-fx-font-weight: 600; " +
                "-fx-text-fill: #0F4C81; " +
                "-fx-background-radius: 10px; " +
                "-fx-border-radius: 10px; " +
                "-fx-padding: 3 3 4 3;";
        button.setStyle(normalStyle);
        button.setOnMouseEntered(e -> button.setStyle(hoverStyle));
        button.setOnMouseExited(e -> button.setStyle(normalStyle));
        button.setCursor(Cursor.HAND);
        // Kompakte Notenkacheln: die Beschriftung bleibt lesbar, die
        // Notenbuttons nehmen aber deutlich weniger Platz ein.
        button.setMinWidth(68);
        button.setPrefWidth(68);
        button.setMaxWidth(68);
        button.setPrefHeight(100);
        button.setOnMouseExited(e -> styleButtonsNotes(button));
    }

    @FXML
    private void handleSelectLeftPage(ActionEvent event) {
        selectPage(Gridpane1);
    }

    @FXML
    private void handleSelectRightPage(ActionEvent event) {
        selectPage(Gridpane2);
    }

    @FXML
    private void handleCopyThirdFlute() {
        List<SerializedGridToken> source = collectGridTokens(Gridpane1);
        if (source.stream().noneMatch(entry -> isNoteToken(entry.token()))) {
            keyboardStatus.setText("Auf der linken Seite stehen noch keine Noten für die 1. Flöte.");
            return;
        }

        List<SerializedGridToken> target = collectGridTokens(Gridpane2);
        List<String> converted = source.stream().map(entry -> lowerNoteToken(entry.token())).toList();
        int end = gridIndex(columnOffset2, rowOffset2);
        reviewingThirdFlute = true;
        try {
            WritableImage score = snapshotPageForPrint();
            Rectangle2D rightPage = new Rectangle2D(PAGE_WIDTH / 2, 0, PAGE_WIDTH / 2, PAGE_HEIGHT);
            FluteConversionDialog.review(copyThirdFluteButton.getScene().getWindow(), converted, FlutePitchMapping.fingerings(),
                            pitch -> !NO_OKTAV_NOTES.contains(pitch), this::conversionFingering, score, rightPage,
                            fluteInsertionPoints(target, end), point -> planFluteInsertion(source, target, point) != null)
                    .ifPresent(result -> insertThirdFlute(source, target, result));
        } finally {
            reviewingThirdFlute = false;
        }
    }

    private Node conversionFingering(String token) {
        String[] parts = token.split("\\|", 3);
        NoteModifier modifier = serializedModifier(parts);
        Pane fingering = createFingering(parts[0] + (modifier.isOctave() ? "_Oktav" : ""), token);
        if (modifier.isOctave()) {
            Text octave = new Text(0, 40, "x");
            octave.setFont(Font.font("Arial", FontWeight.BOLD, 12));
            fingering.getChildren().add(octave);
        }
        fingering.setScaleX(0.65);
        fingering.setScaleY(0.65);
        return new Group(fingering);
    }

    private List<FluteConversionDialog.InsertionPoint> fluteInsertionPoints(List<SerializedGridToken> target, int cursor) {
        List<FluteConversionDialog.InsertionPoint> points = new ArrayList<>();
        SerializedGridToken previous = null;
        for (int i = 0; i < target.size(); i++) {
            SerializedGridToken entry = target.get(i);
            if (entry.pause()) continue;
            Point2D point = fluteSlotPosition(Gridpane2, entry);
            String label = "Vor Zeile " + (1 + (entry.row() - 1) / GRID_ROW_STRIDE) + ", Platz " + (1 + entry.column());
            int index = i;
            while (index > 0 && target.get(index - 1).pause()
                    && gridIndex(target.get(index - 1)) == gridIndex(entry)) index--;
            if (previous != null && !isEmptyBlockToken(previous.token())) {
                int afterPrevious = Math.max(endOfGridEntry(previous), endOfGridEntry(target.get(index - 1)));
                if (afterPrevious < gridIndex(entry) || previous.row() != entry.row()) {
                    String after = "Nach Zeile " + (1 + (previous.row() - 1) / GRID_ROW_STRIDE)
                            + ", Platz " + (1 + previous.column());
                    points.add(new FluteConversionDialog.InsertionPoint(index, afterPrevious, after, fluteEntryEnd(previous)));
                }
            }
            points.add(new FluteConversionDialog.InsertionPoint(index, gridIndex(entry), label, point.add(-3, 42)));
            previous = entry;
        }
        Point2D end = previous == null ? new Point2D(Gridpane2.getLayoutX(), Gridpane2.getLayoutY() + 42)
                : fluteEntryEnd(previous);
        int start = Math.max(cursor, target.stream().mapToInt(this::endOfGridEntry).max().orElse(0));
        points.add(new FluteConversionDialog.InsertionPoint(target.size(), start, "Am Ende einfügen", end));
        return points;
    }

    private Point2D fluteEntryEnd(SerializedGridToken entry) {
        int last = endOfGridEntry(entry) - 1;
        var cell = new SerializedGridToken(entry.token(), last % GRID_COLUMNS,
                1 + last / GRID_COLUMNS * GRID_ROW_STRIDE, false);
        return fluteSlotPosition(Gridpane2, cell).add(NOTE_SLOT_WIDTH + NOTE_GAP / 2, 42);
    }

    private Point2D fluteSlotPosition(GridPane grid, SerializedGridToken entry) {
        Node slot = findGridSlotNode(grid, entry.column(), entry.row());
        Bounds bounds = slot.getBoundsInParent();
        return grid.localToParent(bounds.getMinX(), bounds.getMinY());
    }

    private static int gridIndex(SerializedGridToken entry) {
        return gridIndex(entry.column(), entry.row());
    }

    private static int gridIndex(int column, int row) {
        return (row - 1) / GRID_ROW_STRIDE * GRID_COLUMNS + column;
    }

    private record FluteInsertion(List<SerializedGridToken> entries, int end) { }

    private FluteInsertion planFluteInsertion(List<SerializedGridToken> source, List<SerializedGridToken> target,
                                             FluteConversionDialog.InsertionPoint point) {
        int index = point.index();
        int start = point.start();
        List<SerializedGridToken> plan = new ArrayList<>(target.subList(0, index));
        int origin = target.isEmpty() && start == 0 ? 0 : gridIndex(source.getFirst());
        int afterSource = placeFluteEntries(plan, source, start - origin, start);
        if (afterSource < 0) return null;
        List<SerializedGridToken> remaining = target.subList(index, target.size());
        int shift = remaining.isEmpty() ? 0 : Math.max(0, afterSource - gridIndex(remaining.getFirst()));
        int afterTarget = placeFluteEntries(plan, remaining, shift, afterSource);
        return afterTarget < 0 ? null : new FluteInsertion(plan, afterTarget);
    }

    private int placeFluteEntries(List<SerializedGridToken> plan, List<SerializedGridToken> entries,
                                  int shift, int cursor) {
        for (SerializedGridToken entry : entries) {
            int position = Math.max(cursor, gridIndex(entry) + shift);
            int column = position % GRID_COLUMNS;
            int row = 1 + position / GRID_COLUMNS * GRID_ROW_STRIDE;
            if (entry.pause() && column == 0 && position != 0
                    && (entry.column() == GRID_COLUMNS || position == GRID_CAPACITY)) {
                column = GRID_COLUMNS;
                row -= GRID_ROW_STRIDE;
            }
            SerializedGridToken placed = new SerializedGridToken(entry.token(), column, row, entry.pause());
            cursor = endOfGridEntry(placed);
            if (gridIndex(0, row) >= GRID_CAPACITY || cursor > GRID_CAPACITY) return -1;
            plan.add(placed);
        }
        return cursor;
    }

    private int endOfGridEntry(SerializedGridToken entry) {
        int position = gridIndex(entry);
        if (entry.pause()) return position;
        return position + (isEmptyBlockToken(entry.token())
                ? physicalEmptyBlockSize(emptyBlockSize(entry.token()), entry.column()) : 1);
    }

    private void insertThirdFlute(List<SerializedGridToken> source, List<SerializedGridToken> target,
                                  FluteConversionDialog.Result result) {
        int index = result.insertionPoint().index();
        List<SerializedGridToken> edited = new ArrayList<>();
        for (int i = 0; i < source.size(); i++) {
            SerializedGridToken original = source.get(i);
            edited.add(new SerializedGridToken(result.tokens().get(i), original.column(), original.row(), original.pause()));
        }
        FluteInsertion insertion = planFluteInsertion(edited, target, result.insertionPoint());
        if (insertion == null) return;

        List<IndexedSlur> targetSlurs = captureSlurMovePlans(Gridpane2, target);
        List<IndexedSlur> sourceSlurs = captureSlurMovePlans(Gridpane1, source);
        List<Integer> noteIds = noteIdentityOrder(target.size(), target);
        int noteIndex = noteIdentityOrder(index, target).size();
        List<Integer> incomingIds = noteIdentityOrder(source.size(), source).stream().map(i -> -1 - i).toList();
        noteIds.addAll(noteIndex, incomingIds);
        Map<Integer, Integer> incomingNotes = new HashMap<>();
        for (int i = 0; i < incomingIds.size(); i++) incomingNotes.put(i, incomingIds.get(i));

        markDocumentDirty();
        boolean wasHistorySuspended = historySuspended;
        historySuspended = true;
        try {
            clearAllSelection();
            List<PauseMarker> existingFreePauses = pauseMarkers.stream()
                    .filter(marker -> marker.grid == Gridpane2 && marker.free).toList();
            removePauseMarkersForGrid(Gridpane2);
            removeSlursForGrid(Gridpane2);
            Gridpane2.getChildren().clear();
            selectPage(Gridpane2);
            for (SerializedGridToken entry : insertion.entries()) {
                if (entry.pause()) {
                    createPauseMarker(Gridpane2, entry.column(), entry.row());
                } else {
                    columnOffset = entry.column();
                    rowOffset = entry.row();
                    appendSerializedToken(entry.token());
                }
            }
            for (PauseMarker marker : existingFreePauses) {
                pauseMarkers.add(marker);
                pauseOverlay.getChildren().add(marker.line);
                pauseHitOverlay.getChildren().add(marker.hitArea);
            }
            pauseMarkers.stream().filter(marker -> marker.grid == Gridpane2).forEach(this::positionPauseMarker);
            restoreMovedSlurs(Gridpane2, targetSlurs, noteIds);
            restoreMovedSlurs(Gridpane2, sourceSlurs.stream().map(slur -> slur.withMovedNotes(incomingNotes)).toList(), noteIds);
            copyFluteFreePauses(source, insertion.entries().subList(index, index + source.size()));
            columnOffset = insertion.end() % GRID_COLUMNS;
            rowOffset = 1 + insertion.end() / GRID_COLUMNS * GRID_ROW_STRIDE;
            syncActivePageOffset();
            refreshEmptyBlockGuides();
            keyboardStatus.setText("Die Noten für die 3. Flöte wurden auf der rechten Seite eingefügt.");
        } finally {
            historySuspended = wasHistorySuspended;
        }
    }

    private void copyFluteFreePauses(List<SerializedGridToken> source, List<SerializedGridToken> placed) {
        Gridpane2.applyCss();
        Gridpane2.layout();
        List<PauseMarker> freePauses = pauseMarkers.stream().filter(marker -> marker.grid == Gridpane1 && marker.free).toList();
        for (PauseMarker marker : freePauses) {
            Point2D point = new Point2D(marker.line.getLayoutX(), marker.line.getLayoutY());
            int index = -1;
            double nearest = Double.POSITIVE_INFINITY;
            for (int i = 0; i < source.size(); i++) {
                if (source.get(i).pause()) continue;
                double distance = point.distance(fluteSlotPosition(Gridpane1, source.get(i)));
                if (distance < nearest) {
                    nearest = distance;
                    index = i;
                }
            }
            Point2D offset = gridIndex(source.get(index)) == gridIndex(placed.get(index))
                    ? new Point2D(Gridpane2.getLayoutX() - Gridpane1.getLayoutX(), 0)
                    : fluteSlotPosition(Gridpane2, placed.get(index)).subtract(fluteSlotPosition(Gridpane1, source.get(index)));
            PauseMarker copy = createPauseMarker(Gridpane2, placed.get(index).column(), placed.get(index).row());
            copy.free = true;
            copy.line.setLayoutX(Math.clamp(point.getX() + offset.getX(), PAGE_WIDTH / 2, PAGE_WIDTH));
            copy.line.setLayoutY(Math.clamp(point.getY() + offset.getY(), 0, PAGE_HEIGHT - 16));
        }
    }

    private String lowerNoteToken(String token) {
        if (!isNoteToken(token)) return token;
        String[] parts = token.split("\\|", 3);
        var original = new FlutePitchMapping.Note(parts[0], serializedModifier(parts));
        var lower = original.oneOctaveLower();
        if (lower.equals(original)) return token;
        return lower.base() + "|" + lower.modifier().name() + (parts.length == 3 ? "|" + parts[2] : "");
    }

    private void selectPage(GridPane targetGrid) {
        if (targetGrid == null) {
            return;
        }

        if (activeGridPane != null) {
            if (activeGridPane == Gridpane1) {
                rowOffset1 = rowOffset;
                columnOffset1 = columnOffset;
            } else {
                rowOffset2 = rowOffset;
                columnOffset2 = columnOffset;
            }
        }

        activeGridPane = targetGrid;
        if (targetGrid == Gridpane1) {
            rowOffset = rowOffset1;
            columnOffset = columnOffset1;
        } else {
            rowOffset = rowOffset2;
            columnOffset = columnOffset2;
        }

        updatePageButtonStyles();
    }

    private void stylePageButton(Button button) {
        button.setPrefWidth(145);
        button.setPrefHeight(38);
        button.setStyle("-fx-background-color: #ECEFF1; -fx-border-color: #CFD8DC; " +
                "-fx-border-radius: 6px; -fx-background-radius: 6px; -fx-font-weight: bold;");
    }

    private void updatePageButtonStyles() {
        updateActivePageIndicator();
        if (leftPageButton == null || rightPageButton == null || activeGridPane == null) {
            return;
        }

        String selectedStyle = "-fx-background-color: #1976D2; -fx-text-fill: white; " +
                "-fx-border-color: #1565C0; -fx-border-radius: 6px; -fx-background-radius: 6px; -fx-font-weight: bold;";
        String normalStyle = "-fx-background-color: #ECEFF1; -fx-text-fill: #263238; " +
                "-fx-border-color: #CFD8DC; -fx-border-radius: 6px; -fx-background-radius: 6px; -fx-font-weight: bold;";

        leftPageButton.setStyle(activeGridPane == Gridpane1 ? selectedStyle : normalStyle);
        rightPageButton.setStyle(activeGridPane == Gridpane2 ? selectedStyle : normalStyle);
    }

    private void updateActivePageIndicator() {
        if (activePageIndicator == null) {
            return;
        }
        if (activeGridPane != Gridpane1 && activeGridPane != Gridpane2) {
            activePageIndicator.setVisible(false);
            return;
        }

        double halfWidth = (PAGE_WIDTH - 2 * ACTIVE_PAGE_INDICATOR_INSET
                - ACTIVE_PAGE_INDICATOR_GAP) / 2.0;
        activePageIndicator.setX(activeGridPane == Gridpane1
                ? ACTIVE_PAGE_INDICATOR_INSET
                : ACTIVE_PAGE_INDICATOR_INSET + halfWidth + ACTIVE_PAGE_INDICATOR_GAP);
        activePageIndicator.setY(ACTIVE_PAGE_INDICATOR_INSET);
        activePageIndicator.setWidth(halfWidth);
        activePageIndicator.setHeight(PAGE_HEIGHT - 2 * ACTIVE_PAGE_INDICATOR_INSET);
        activePageIndicator.setVisible(true);
    }

    private void handleDeleteLastNoteAction(ActionEvent event) {
        // Ein Pausenstrich verbraucht keine Spalte. Wenn er das letzte
        // eingefügte Element ist, liegt der Cursor daher noch genau auf ihm.
        boolean pauseAtCursor = pauseMarkers.stream().anyMatch(marker ->
                marker.grid == activeGridPane &&
                        marker.column == columnOffset &&
                        marker.row == rowOffset);
        if (pauseAtCursor) {
            removePauseMarker(activeGridPane, columnOffset, rowOffset);
            syncActivePageOffset();
            return;
        }

        StackPane lastSlot = activeGridPane.getChildren().stream()
                .filter(node -> node instanceof StackPane && tokenForGridNode(node) != null)
                .map(node -> (StackPane) node)
                .max(Comparator.comparingInt((StackPane node) -> GridPane.getRowIndex(node))
                        .thenComparingInt(node -> GridPane.getColumnIndex(node)))
                .orElse(null);
        if (lastSlot == null) {
            return;
        }
        markDocumentDirty();
        rowOffset = GridPane.getRowIndex(lastSlot);
        columnOffset = GridPane.getColumnIndex(lastSlot);
        if (EMPTY_BLOCK.equals(tokenForGridNode(lastSlot))) {
            activeGridPane.getChildren().removeIf(node -> node.getProperties().get(EMPTY_BLOCK_OWNER) == lastSlot);
        } else {
            removeNoteSlot(activeGridPane, lastSlot, columnOffset, rowOffset);
        }
        NoteSlot removedSlot = new NoteSlot(columnOffset, rowOffset);
        slurAnnotations.removeIf(annotation -> {
            if (annotation.grid == activeGridPane && annotation.slots.contains(removedSlot)) {
                removeSlurVisuals(annotation.path);
                return true;
            }
            return false;
        });
        clearAllSelection();
        syncActivePageOffset();
        refreshEmptyBlockGuides();
    }

    // Zeichne die neue Note in einer neuen Spalte (basierend auf columnOffset und rowOffset)
    private void drawGriffOnGrid(boolean[] griff, String noteToken, NoteModifier modifier, Wiederholungsart repeat) {

        if (rowOffset >= 119) {
            reportInsertionFailure("Diese Seite ist voll. Bitte die andere Seite wählen.");
            return;
        }

        markDocumentDirty();

        StackPane noteContainer = null;
        StackPane oktavContainer = null;

        for (int i = 0; i < griff.length; i++) {

            Ellipse ellipse = new Ellipse(4.2, 4.5);

            if (griff[i]) {
                ellipse.setFill(Color.BLACK);
            } else {
                ellipse.setFill(Color.WHITE);
                ellipse.setStroke(Color.BLACK);
                ellipse.setStrokeWidth(1.4);
                ellipse.setRadiusX(ellipse.getRadiusX() - ellipse.getStrokeWidth() / 2);
                ellipse.setRadiusY(ellipse.getRadiusY() - ellipse.getStrokeWidth() / 2);
            }

            // UserData: baseNote|Modifier - wird zum Speichern/ Laden verwendet
            ellipse.setUserData(noteToken);

            if (i == 0) {
                noteContainer = new StackPane();
                noteContainer.setAlignment(Pos.CENTER);
                noteContainer.setUserData(repeat == null ? noteToken : noteToken + "|" + repeat.name());
                installNoteSelectionHandler(noteContainer, noteContainer, activeGridPane);
                noteContainer.getChildren().add(ellipse);

                // Nur Punkt/Strich/Feste über erstem Kreis
                switch (modifier.withoutOctave()) {
                    case LANG -> addLine(noteContainer, -8);
                    case KURZ -> addDot(noteContainer, -8);
                    case FESTE -> addText(noteContainer, "f", -14);
                    default -> { }
                }

                activeGridPane.add(noteContainer, columnOffset, rowOffset);
            } else if (i == 5) {
                // Oktav-X zwischen 3. und 4. Kreis
                if (modifier.isOctave()) {
                    oktavContainer = new StackPane();
                    oktavContainer.setAlignment(Pos.CENTER);
                    addX(oktavContainer);
                    // Position: zwischen 3 und 4, etwas weiter unten
                    GridPane.setMargin(oktavContainer, new Insets(3.5, 0, 0, 0)); // Verschiebung nach unten
                    activeGridPane.add(oktavContainer, columnOffset, rowOffset + 5);
                    installNoteSelectionHandler(oktavContainer, noteContainer, activeGridPane);
                }
                int targetRow = (i < 3) ? rowOffset + i : rowOffset + i + 2;
                activeGridPane.add(ellipse, columnOffset, targetRow);
            } else {
                int targetRow = (i < 3) ? rowOffset + i : rowOffset + i + 2;
                activeGridPane.add(ellipse, columnOffset, targetRow);
            }

            // Alle Kreise einer Note sind auswählbar, nicht nur der oberste.
            installNoteSelectionHandler(ellipse, noteContainer, activeGridPane);
        }

        if (repeat != null) drawAttachedRepeat(noteContainer, repeat);
        advanceGridPosition();

        activeGridPane.setHgap(5.5);
    }

    private void drawAttachedRepeat(StackPane note, Wiederholungsart repeat) {
        StackPane marker = createRepeatMarker(repeat);
        Pane holes = (Pane) marker.getChildren().getFirst();
        // Keep the decorative holes as layout anchors for the repeat lines.
        holes.setOpacity(0);
        marker.setManaged(false);
        marker.resize(NOTE_SLOT_WIDTH, 87);
        marker.layoutXProperty().bind(note.widthProperty().subtract(NOTE_SLOT_WIDTH).divide(2));
        marker.setViewOrder(-1);
        note.getChildren().add(marker);
        marker.getProperties().put("attachedRepeat", true);
        marker.setOnMouseClicked(event -> {
            if (event.getButton() != MouseButton.PRIMARY) return;
            clearAllSelection();
            selectedAttachedRepeat = marker;
            marker.setEffect(new DropShadow(6, Color.web("#C62828")));
            keyboardStatus.setText("Wiederholungszeichen markiert. Mit Backspace oder Entf entfernen.");
            event.consume();
        });
    }

    private void changeAttachedRepeat(StackPane note, Wiederholungsart repeat) {
        String oldToken = tokenForGridNode(note);
        String[] parts = oldToken.split("\\|", 3);
        String token = parts[0] + "|" + parts[1] + (repeat == null ? "" : "|" + repeat.name());
        if (token.equals(oldToken)) return;
        markDocumentDirty();
        if (selectedAttachedRepeat != null && selectedAttachedRepeat.getParent() == note) clearNonNoteSelection();
        note.setUserData(token);
        note.getChildren().removeIf(child -> Boolean.TRUE.equals(child.getProperties().get("attachedRepeat")));
        if (repeat != null) drawAttachedRepeat(note, repeat);
    }

    private List<Node> fillRemainingRowsWithCisDes(GridPane grid, int startRow, int startCol) {
        boolean[] cisDesGriff = model.getGriff("Cis_Des");
        int row = startRow;
        int col = startCol;
        List<Node> insertedNodes = new ArrayList<>();

        while (row < 119) {
            int finalRow = row;
            int finalCol = col;
            boolean slotOccupied = grid.getChildren().stream().anyMatch(node ->
                    GridPane.getColumnIndex(node) != null &&
                            GridPane.getRowIndex(node) != null &&
                            GridPane.getColumnIndex(node) == finalCol &&
                            GridPane.getRowIndex(node) == finalRow
            );

            if (!slotOccupied) {
                for (int i = 0; i < cisDesGriff.length; i++) {
                    javafx.scene.shape.Ellipse ellipse = new javafx.scene.shape.Ellipse(4.2, 4.5);
                    if (cisDesGriff[i]) {
                        ellipse.setFill(Color.BLACK);
                    } else {
                        ellipse.setFill(Color.WHITE);
                        ellipse.setStroke(Color.BLACK);
                        ellipse.setStrokeWidth(1.4);
                        ellipse.setRadiusX(ellipse.getRadiusX() - (ellipse.getStrokeWidth() / 2));
                        ellipse.setRadiusY(ellipse.getRadiusY() - (ellipse.getStrokeWidth() / 2));
                    }
                    ellipse.setUserData("Cis_Des|NORMAL");

                    int targetRow = (i < 3) ? row + i : row + i + 2;
                    grid.add(ellipse, col, targetRow);
                    insertedNodes.add(ellipse);
                }
            }

            if (col >= 40) {
                col = 0;
                row += 17;
            } else {
                col++;
            }
        }

        grid.setHgap(5.5);
        return insertedNodes;
    }

    //Drucken von Noten
    @FXML
    private void handlePrintGridPaneAction(ActionEvent event) {
        Alert options = new Alert(Alert.AlertType.CONFIRMATION);
        options.initOwner(printGridPaneButton.getScene().getWindow());
        options.setTitle("Drucken / PDF exportieren");
        options.setHeaderText("Wie sollen freie Notenplätze ausgegeben werden?");
        options.setContentText("Bewusst eingefügte leere Notenblöcke bleiben bei beiden Optionen frei.\n"
                + "Für einen PDF-Export im nächsten Dialog einen PDF-Drucker auswählen.");
        ButtonType unchanged = new ButtonType("Leerstellen beibehalten", ButtonBar.ButtonData.OK_DONE);
        ButtonType fill = new ButtonType("Mit Cis/Des auffüllen", ButtonBar.ButtonData.OTHER);
        options.getButtonTypes().setAll(unchanged, fill, ButtonType.CANCEL);
        Optional<ButtonType> choice = options.showAndWait();
        if (choice.isEmpty() || choice.get() == ButtonType.CANCEL) {
            return;
        }
        printPage(choice.get() == fill);
    }

    private void printPage(boolean fillWithCisDes) {
        syncActivePageOffset();
        clearAllSelection();
        // Reservierte Leerblöcke sind belegte, unsichtbare Slots und bleiben frei.
        List<Node> tempNodes1 = prepareGridForPrint(Gridpane1, fillWithCisDes);
        List<Node> tempNodes2 = prepareGridForPrint(Gridpane2, fillWithCisDes);
        Map<TextField, String> prompts = hidePromptTextsForPrinting();

        try {
            // Immer die feste DIN-A4-Seitenfläche drucken, nicht den variablen
            // Bildschirmbereich. Dadurch entstehen keine Randflächen vom UI.
            WritableImage snapshot = snapshotPageForPrint();

            Printer printer = Printer.getDefaultPrinter();
            if (printer == null) {
                Alert alert = new Alert(Alert.AlertType.INFORMATION,
                        "Kein Drucker gefunden. Bitte einen Drucker oder PDF-Drucker einrichten.");
                alert.initOwner(printGridPaneButton.getScene().getWindow());
                alert.showAndWait();
                return;
            }

            PageLayout layout = printer.createPageLayout(
                    Paper.A4,
                    PageOrientation.LANDSCAPE,
                    0, 0, 0, 0
            );

            javafx.print.PrinterJob job = javafx.print.PrinterJob.createPrinterJob();

            if (job != null) {
                // Windows-Druckdialoge starten teilweise mit Hochformat. Das
                // Layout deshalb vor und nach dem Dialog nochmals fest vorgeben.
                job.getJobSettings().setPageLayout(layout);
                job.getJobSettings().setJobName(documentFileBaseName());
            }

            if (job != null && job.showPrintDialog(printGridPaneButton.getScene().getWindow())) {
                job.getJobSettings().setPageLayout(layout);
                ImageView printView = new ImageView(snapshot);
                printView.setFitWidth(layout.getPrintableWidth());
                printView.setFitHeight(layout.getPrintableHeight());
                printView.setPreserveRatio(false);
                printView.setSmooth(true);

                boolean success = job.printPage(layout, printView);
                if (success) {
                    job.endJob();
                }
            }
        } finally {
            // Die Cystest-Noten existieren nur während des Drucks - auch bei
            // Abbruch, fehlendem Drucker oder einem Druckfehler werden sie entfernt.
            Gridpane1.getChildren().removeAll(tempNodes1);
            Gridpane2.getChildren().removeAll(tempNodes2);
            restorePromptTexts(prompts);
            syncActivePageOffset();
        }
    }

    private WritableImage snapshotPageForPrint() {
        boolean guidesWereVisible = emptyBlockOverlay.isVisible();
        boolean indicatorWasVisible = activePageIndicator != null && activePageIndicator.isVisible();
        boolean microphoneOverlayWasVisible = microphoneOverlay != null && microphoneOverlay.isVisible();
        emptyBlockOverlay.setVisible(false);
        if (activePageIndicator != null) {
            activePageIndicator.setVisible(false);
        }
        if (microphoneOverlay != null) {
            microphoneOverlay.setVisible(false);
        }
        try {
            pageCanvas.applyCss();
            pageCanvas.layout();
            return pageCanvas.snapshot(null, null);
        } finally {
            emptyBlockOverlay.setVisible(guidesWereVisible);
            if (activePageIndicator != null) {
                activePageIndicator.setVisible(indicatorWasVisible);
            }
            if (microphoneOverlay != null) {
                microphoneOverlay.setVisible(microphoneOverlayWasVisible);
            }
        }
    }

    private List<Node> prepareGridForPrint(GridPane grid, boolean fillWithCisDes) {
        return fillWithCisDes ? fillRemainingRowsWithCisDes(grid, 1, 0) : List.of();
    }

    @FXML
    private void handleOpenNewWindow() {
        try {
            Main.openNewInstance();
        } catch (IOException exception) {
            Alert alert = new Alert(Alert.AlertType.ERROR, "Das neue Fenster konnte nicht geöffnet werden.");
            alert.setTitle("Neues Fenster öffnen");
            alert.initOwner(newWindowButton.getScene().getWindow());
            alert.showAndWait();
        }
    }

    @FXML
    private void handleSaveToFile(ActionEvent event) {
        saveToFile(printGridPaneButton.getScene().getWindow());
    }

    private void reportInsertionFailure(String message) {
        keyboardStatus.setText(message);
        Window owner = pageCanvas.getScene() == null ? null : pageCanvas.getScene().getWindow();
        if (owner == null || !owner.isShowing()) return;
        if (insertionAlert != null && insertionAlert.isShowing()) return;
        insertionAlert = new Alert(Alert.AlertType.INFORMATION, message, ButtonType.OK);
        insertionAlert.setTitle("Nicht genügend Platz");
        insertionAlert.setHeaderText("Das Element konnte nicht eingefügt werden.");
        insertionAlert.initOwner(owner);
        insertionAlert.show();
    }

    private String documentFileBaseName() {
        String title = leftMarchText.getText() == null ? "" : leftMarchText.getText().strip();
        String letter = leftCircleText.getText() == null ? "" : leftCircleText.getText().strip();
        // Keep the entered headings intact; only filename suggestions are sanitized.
        String name = filenamePart(title);
        if (name.isBlank()) name = "Notenschrift";
        String suffix = filenamePart(letter);
        if (!suffix.isBlank()) name += " - " + suffix;
        if (name.matches("(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(?:\\..*)?")) name = "_" + name;
        return name;
    }

    private static String filenamePart(String value) {
        return value.replaceAll("[<>:\"/\\\\|?*\\p{Cntrl}]", "_")
                .replaceAll("[. ]+$", "");
    }

    private static File withSzExtension(File file) {
        return file.getName().toLowerCase(Locale.ROOT).endsWith(".sz")
                ? file : new File(file.getParentFile(), file.getName() + ".sz");
    }

    private boolean saveToFile(Window owner) {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Speichern unter");
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("SZ-Notenschrift (*.sz)", "*.sz"));
        fileChooser.setInitialFileName(withSzExtension(new File(documentFileBaseName())).getName());
        File file = fileChooser.showSaveDialog(owner);

        if (file == null) {
            return false;
        }

        file = withSzExtension(file);
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file, StandardCharsets.UTF_8))) {
            // Seitentexte werden ebenfalls gespeichert. Base64 verhindert,
            // dass Sonderzeichen oder Semikolons das Dateiformat stören.
            writePageHeadings(writer);
            writer.write("AktiveSeite;" + (activeGridPane == Gridpane2 ? "Seite2" : "Seite1"));
            writer.newLine();

            writePositionedGridTokens(writer, "Seite1", Gridpane1);
            writePositionedGridTokens(writer, "Seite2", Gridpane2);
            writeAnnotations(writer, "Seite1", Gridpane1);
            writeAnnotations(writer, "Seite2", Gridpane2);

            documentDirty = false;
            savedDocumentSnapshot = captureDocumentSnapshot();
            System.out.println("Datei gespeichert: " + file.getAbsolutePath());
            return true;
        } catch (IOException e) {
            e.printStackTrace();
            Alert alert = new Alert(Alert.AlertType.ERROR, "Die Datei konnte nicht gespeichert werden.");
            alert.setTitle("Speichern fehlgeschlagen");
            if (owner != null) {
                alert.initOwner(owner);
            }
            alert.showAndWait();
            return false;
        }
    }

    private void writeGridTokens(BufferedWriter writer, String page, GridPane grid) throws IOException {
        writeGridTokens(writer, page, grid, false);
    }

    private void writePositionedGridTokens(BufferedWriter writer, String page, GridPane grid) throws IOException {
        writeGridTokens(writer, page, grid, true);
    }

    private void writeGridTokens(BufferedWriter writer, String page, GridPane grid, boolean positioned) throws IOException {
        List<SerializedGridToken> tokens = new ArrayList<>();
        for (Node node : grid.getChildren()) {
            // Nur der oberste StackPane ist der eigentliche Noten-Slot. Die
            // einzelnen Ellipsen darunter würden sonst mehrfach gespeichert.
            if (!(node instanceof StackPane)) {
                continue;
            }
            String token = tokenForGridNode(node);
            Integer column = GridPane.getColumnIndex(node);
            Integer row = GridPane.getRowIndex(node);
            if (token != null && column != null && row != null) {
                if (EMPTY_BLOCK.equals(token) && node instanceof StackPane owner) {
                    token = emptyBlockToken((Integer) owner.getProperties()
                            .getOrDefault(EMPTY_BLOCK_SIZE, DEFAULT_EMPTY_BLOCK_SIZE));
                }
                tokens.add(new SerializedGridToken(token, column, row, false));
            }
        }

        for (PauseMarker marker : pauseMarkers) {
            if (marker.grid == grid && !marker.free) {
                tokens.add(new SerializedGridToken("PAUSENSTRICH", marker.column, marker.row, true));
            }
        }

        tokens.sort(Comparator.comparingInt(SerializedGridToken::row)
                .thenComparingInt(SerializedGridToken::column)
                // Pause und folgende Note teilen sich dieselbe Spalte. Beim
                // Laden muss der Pausenstrich deshalb zuerst wiederkommen.
                .thenComparingInt(token -> token.pause() ? 0 : 1));
        for (SerializedGridToken token : tokens) {
            if (positioned) {
                writer.write(page + ";POSITION|" + token.column() + "|" + token.row());
                writer.newLine();
            }
            writer.write(page + ";" + (isEmptyBlockToken(token.token())
                    ? emptyBlockToken(emptyBlockSize(token.token())) : token.token()));
            writer.newLine();
        }
    }

    private record SerializedGridToken(String token, int column, int row, boolean pause) {
    }

    private static final int MOVED_ELEMENT_ID = -1;

    private record IndexedSlur(List<Integer> indices, int heightOffset) {
        private IndexedSlur withMovedNotes(Map<Integer, Integer> movedNoteIdentities) {
            return new IndexedSlur(indices.stream()
                    .map(index -> movedNoteIdentities.getOrDefault(index, index))
                    .toList(), heightOffset);
        }

        private IndexedSlur withoutMovedNotes(Set<Integer> movedNoteIndices) {
            return new IndexedSlur(indices.stream()
                    .filter(index -> !movedNoteIndices.contains(index))
                    .toList(), heightOffset);
        }
    }

    private record PendingSlur(String page, String token) {
    }

    private record PositionedSlur(List<NoteSlot> slots, int heightOffset) { }

    private static PositionedSlur parsePositionedSlur(String token) {
        String[] parts = token.split("\\|", 3);
        List<NoteSlot> slots = new ArrayList<>();
        try {
            for (String part : parts[1].split(";")) {
                String[] coordinates = part.split(",", 2);
                if (coordinates.length != 2) return null;
                slots.add(new NoteSlot(Integer.parseInt(coordinates[0]), Integer.parseInt(coordinates[1])));
            }
            int height = parts.length == 3 ? clampSlurHeight(Integer.parseInt(parts[2])) : 0;
            return new PositionedSlur(slots, height);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private void writePageHeadings(BufferedWriter writer) throws IOException {
        writer.write("Kreis1;" + encodeText(leftCircleText.getText()));
        writer.newLine();
        writer.write("Marsch1;" + encodeText(leftMarchText.getText()));
        writer.newLine();
        writer.write("Kreis2;" + encodeText(rightCircleText.getText()));
        writer.newLine();
        writer.write("Marsch2;" + encodeText(rightMarchText.getText()));
        writer.newLine();
        writer.write("Kreis1Groesse;" + pageHeadingSize(leftCircleText));
        writer.newLine();
        writer.write("Marsch1Groesse;" + pageHeadingSize(leftMarchText));
        writer.newLine();
        writer.write("Kreis2Groesse;" + pageHeadingSize(rightCircleText));
        writer.newLine();
        writer.write("Marsch2Groesse;" + pageHeadingSize(rightMarchText));
        writer.newLine();
    }

    private void writeAnnotations(BufferedWriter writer, String page, GridPane grid) throws IOException {
        for (PauseMarker marker : pauseMarkers) {
            if (marker.grid == grid && marker.free) {
                writer.write(page + ";PAUSE_FREI|" + marker.line.getLayoutX() + "|" + marker.line.getLayoutY());
                writer.newLine();
            }
        }
        for (PageTextAnnotation annotation : textAnnotations) {
            if (annotation.grid == grid) {
                Text text = annotation.text;
                writer.write(page + ";TEXT|" + encodeText(text.getText()) + "|" +
                        text.getLayoutX() + "|" + text.getLayoutY() + "|" +
                        Math.round(text.getFont().getSize()));
                writer.newLine();
            }
        }
        for (SlurAnnotation annotation : slurAnnotations) {
            if (annotation.grid == grid) {
                String slots = annotation.slots.stream()
                        .map(slot -> slot.column() + "," + slot.row())
                        .collect(java.util.stream.Collectors.joining(";"));
                writer.write(page + ";BOGEN|" + slots);
                if (annotation.heightOffset != 0) writer.write("|" + annotation.heightOffset);
                writer.newLine();
            }
        }
    }

    private String tokenForGridNode(Node node) {
        // Repeat markers and pause strokes carry their token on the top-level
        // node. Notes keep their legacy token on the first ellipse.
        if (node.getUserData() instanceof String token) {
            return token;
        }
        if (node instanceof StackPane stackPane) {
            for (Node child : stackPane.getChildren()) {
                if (child instanceof Ellipse ellipse && ellipse.getUserData() instanceof String token) {
                    return token;
                }
            }
        }
        return null;
    }

    private static String encodeText(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    private static String decodeText(String encodedText) {
        try {
            return new String(Base64.getDecoder().decode(encodedText), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            // Lesbare Fallback-Daten aus einer älteren oder manuell bearbeiteten Datei.
            return encodedText;
        }
    }

    private boolean restorePageText(String key, String encodedText) {
        TextField sizeField = switch (key) {
            case "Kreis1Groesse" -> leftCircleText;
            case "Marsch1Groesse" -> leftMarchText;
            case "Kreis2Groesse" -> rightCircleText;
            case "Marsch2Groesse" -> rightMarchText;
            default -> null;
        };
        if (sizeField != null) {
            try {
                int size = Integer.parseInt(encodedText);
                if (size >= 8 && size <= 72) applyPageHeadingSize(sizeField, size);
            } catch (NumberFormatException ignored) {
                // Ungültige Größenangaben behalten die bisherige Größe bei.
            }
            return true;
        }
        String text = decodeText(encodedText);
        switch (key) {
            case "Kreis1" -> leftCircleText.setText(text);
            case "Marsch1" -> leftMarchText.setText(text);
            case "Kreis2" -> rightCircleText.setText(text);
            case "Marsch2" -> rightMarchText.setText(text);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void clearPageTexts() {
        leftCircleText.clear();
        rightCircleText.clear();
        leftMarchText.clear();
        rightMarchText.clear();
        for (TextField field : List.of(leftCircleText, rightCircleText, leftMarchText, rightMarchText)) {
            applyPageHeadingSize(field, defaultPageHeadingSize(field));
        }
    }

    private boolean restoreSpecialToken(String token) {
        if (token.startsWith("POSITION|")) {
            String[] parts = token.split("\\|", 3);
            try {
                int column = Integer.parseInt(parts[1]);
                int row = Integer.parseInt(parts[2]);
                if (column >= 0 && column <= 40 && row >= 1 && row < 119 && (row - 1) % 17 == 0) {
                    columnOffset = column;
                    rowOffset = row;
                    syncActivePageOffset();
                }
            } catch (RuntimeException ignored) { }
            return true;
        }
        if (isEmptyBlockToken(token)) {
            addEmptyBlock(emptyBlockSize(token));
            return true;
        }
        if ("PAUSENSTRICH".equals(token)) {
            addPauseStroke();
            return true;
        }
        if (token.startsWith("PAUSE_FREI|")) {
            String[] parts = token.split("\\|", 3);
            if (parts.length != 3 || activeGridPane == null) return false;
            try {
                double x = Double.parseDouble(parts[1]);
                double y = Double.parseDouble(parts[2]);
                if (!Double.isFinite(x) || !Double.isFinite(y)) return false;
                PauseMarker marker = createPauseMarker(activeGridPane, columnOffset, rowOffset);
                marker.free = true;
                marker.line.setLayoutX(Math.max(0, Math.min(PAGE_WIDTH, x)));
                marker.line.setLayoutY(Math.max(0, Math.min(PAGE_HEIGHT - 16, y)));
                return true;
            } catch (NumberFormatException ignored) {
                return false;
            }
        }
        if (token.startsWith("TEXT|")) {
            String[] parts = token.split("\\|", 5);
            if (parts.length == 4 || parts.length == 5) {
                try {
                    addTextAnnotation(
                            decodeText(parts[1]),
                            new Point2D(Double.parseDouble(parts[2]), Double.parseDouble(parts[3])),
                            parts.length == 5 ? Math.max(8, Math.min(72, Integer.parseInt(parts[4]))) : 18
                    );
                    return true;
                } catch (NumberFormatException ignored) {
                    return false;
                }
            }
        }
        if (token.startsWith("BOGEN|")) {
            PositionedSlur slur = parsePositionedSlur(token);
            if (activeGridPane == null || slur == null) return false;
            restoreSlur(activeGridPane, slur.slots(), slur.heightOffset());
            return true;
        }
        if (token.startsWith("WIEDERHOLUNG|")) {
            String type = token.substring("WIEDERHOLUNG|".length());
            try {
                addWiederholungszeichen(Wiederholungsart.valueOf(type));
                return true;
            } catch (IllegalArgumentException ignored) {
                // Unknown future marker: leave it ignored rather than
                // interpreting it as a note.
            }
        }
        return false;
    }

    private void restorePendingSlurs(List<PendingSlur> pendingSlurs) {
        for (PendingSlur pending : pendingSlurs) {
            if (selectPageForSerializedToken(pending.page())) {
                restoreSpecialToken(pending.token());
            }
        }
    }

    private static String[] splitSerializedLine(String line) {
        int separator = line.indexOf(';');
        if (separator < 0) {
            return null;
        }
        // Anders als String.split(...) behält diese Variante auch einen
        // leeren Text hinter dem Semikolon bei.
        return new String[]{line.substring(0, separator), line.substring(separator + 1)};
    }

    private boolean selectPageForSerializedToken(String page) {
        if ("Seite1".equals(page)) {
            selectPage(Gridpane1);
            return true;
        }
        if ("Seite2".equals(page)) {
            selectPage(Gridpane2);
            return true;
        }
        return false;
    }

    @FXML
    private void handleScanImport() {
        Window owner = scanImportButton.getScene().getWindow();
        FileChooser chooser = new FileChooser();
        chooser.setTitle("GoodNotes-Export oder gescannte Notenseite auswählen");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Scans und PDF", "*.png", "*.jpg", "*.jpeg", "*.tif", "*.tiff", "*.pdf"),
                new FileChooser.ExtensionFilter("Bilder", "*.png", "*.jpg", "*.jpeg", "*.tif", "*.tiff"),
                new FileChooser.ExtensionFilter("PDF-Dateien", "*.pdf"));
        List<File> files = chooser.showOpenMultipleDialog(owner);
        if (files == null || files.isEmpty()) return;
        List<java.nio.file.Path> paths = files.stream().map(File::toPath).toList();
        boolean pdf = paths.stream().anyMatch(ScanImport::isPdf);
        if (paths.size() > 2 || (pdf && paths.size() > 1)) {
            showScanError(owner, "Bitte eine PDF-Datei, ein Bild einer Doppelseite oder bis zu zwei Einzelbilder auswählen.");
            return;
        }
        int[] range = {1, 1};
        if (pdf) {
            TextInputDialog pages = new TextInputDialog("1");
            pages.initOwner(owner);
            pages.setTitle("PDF-Seiten auswählen");
            pages.setHeaderText("Eine PDF-Seite oder zwei aufeinanderfolgende PDF-Einzelseiten auswählen");
            pages.setContentText("Seitenangabe, zum Beispiel 1 oder 1-2");
            var selection = pages.showAndWait();
            if (selection.isEmpty()) return;
            String value = selection.get().strip();
            if (!value.matches("[1-9][0-9]{0,5}(\\s*[-–]\\s*[1-9][0-9]{0,5})?")) {
                showScanError(owner, "Bitte eine gültige Seitenzahl oder einen Bereich wie 1-2 eingeben.");
                return;
            }
            String[] parts = value.split("\\s*[-–]\\s*");
            range[0] = Integer.parseInt(parts[0]);
            if (parts.length == 2) range[1] = Integer.parseInt(parts[1]) - range[0] + 1;
            if (range[1] < 1 || range[1] > 2) {
                showScanError(owner, "Bitte höchstens zwei aufeinanderfolgende PDF-Seiten auswählen.");
                return;
            }
        }

        Task<ScanImport.Result> task = new Task<>() {
            @Override
            protected ScanImport.Result call() throws IOException, InterruptedException {
                return ScanImport.read(paths, range[0], range[1]);
            }
        };
        task.setOnSucceeded(event -> {
            resetScanImportButton();
            if (!owner.isShowing()) return;
            ScanImport.Result result = task.getValue();
            if (result.pages().stream().allMatch(page -> page.grips().cells().isEmpty() && page.texts().isEmpty())) {
                showScanError(owner, "Im Raster wurden keine ausgefüllten Griffe, Zeichen oder Texte gefunden.");
                return;
            }
            ScanImportDialog.review(owner, result).ifPresent(this::importScanPages);
        });
        task.setOnFailed(event -> {
            resetScanImportButton();
            if (!owner.isShowing()) return;
            Throwable failure = task.getException();
            showScanError(owner, failure instanceof IOException ? failure.getMessage() : "Der Scan konnte nicht gelesen werden.");
        });
        scanImportButton.setDisable(true);
        scanImportButton.setText("Scan wird gelesen …");
        Thread worker = new Thread(task, "noteswriter-scan-import");
        worker.setDaemon(true);
        worker.start();
    }

    private void resetScanImportButton() {
        scanImportButton.setDisable(false);
        scanImportButton.setText("Scan importieren");
    }

    private void showScanError(Window owner, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message);
        alert.initOwner(owner);
        alert.setTitle("Scan-Import");
        alert.setHeaderText("Der Scan konnte nicht übernommen werden");
        alert.showAndWait();
    }

    void importScanPages(List<ScanImport.Page> pages) {
        recordUndoCheckpoint();
        boolean suspended = historySuspended;
        historySuspended = true;
        try {
            clearAllPagesBeforeOverwrite();
            for (int pageIndex = 0; pageIndex < pages.size(); pageIndex++) {
                selectPage(pageIndex == 0 ? Gridpane1 : Gridpane2);
                ScanImport.Page page = pages.get(pageIndex);
                List<FingeringScan.Cell> cells = page.grips().cells();
                if (!cells.isEmpty()) {
                    int lastNoteRow = cells.getLast().row();
                    int index = 0;
                    for (int row = 0; row <= lastNoteRow; row++) {
                        if (cells.get(index).row() > row) {
                            restoreSpecialToken("POSITION|0|" + scanGridRow(row));
                            addEmptyBlock();
                        }
                        while (index < cells.size() && cells.get(index).row() == row) {
                            FingeringScan.Cell cell = cells.get(index++);
                            restoreSpecialToken("POSITION|" + cell.column() + "|" + scanGridRow(row));
                            appendSerializedToken(cell.token());
                        }
                    }
                }
                int nextColumn = columnOffset;
                int nextRow = rowOffset;
                for (FingeringScan.Pause pause : page.grips().pauses()) {
                    restoreSpecialToken("POSITION|" + pause.column() + "|" + scanGridRow(pause.row()));
                    addPauseStroke();
                }
                columnOffset = nextColumn;
                rowOffset = nextRow;
                syncActivePageOffset();
                for (FingeringScan.Slur slur : page.grips().slurs()) {
                    StringJoiner slots = new StringJoiner(";", "BOGEN|", "");
                    for (int col = slur.firstColumn(); col <= slur.lastColumn(); col++) {
                        slots.add(col + "," + scanGridRow(slur.row()));
                    }
                    restoreSpecialToken(slots.toString());
                }
                for (ScanImport.TextLine text : page.texts()) {
                    double x = (pageIndex + (double) text.x() / FingeringScan.WIDTH) * PAGE_WIDTH / 2;
                    double y = (double) text.baseline() / FingeringScan.HEIGHT * PAGE_HEIGHT;
                    addTextAnnotation(text.text(), new Point2D(x, y), text.size());
                }
            }
            selectPage(Gridpane1);
            documentDirty = true;
            keyboardStatus.setText("Scan übernommen. Griffe, Zeichen und Texte können bearbeitet werden.");
        } finally {
            historySuspended = suspended;
        }
    }

    private static int scanGridRow(int row) {
        return 1 + row * 17;
    }

    @FXML
    private void handleLoadChoice(ActionEvent event) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Datei laden");
        alert.setHeaderText("Wie sollen die Noten geladen werden?");
        alert.setContentText("Bitte wähle eine Option:");

        ButtonType buttonCancel = new ButtonType("Abbrechen", ButtonBar.ButtonData.CANCEL_CLOSE);
        ButtonType buttonOverwrite = new ButtonType("Alle Noten überschreiben");
        ButtonType buttonAdd = new ButtonType("Noten hinzufügen");

        alert.getButtonTypes().setAll(buttonCancel, buttonOverwrite, buttonAdd);

        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent()) {
            if (result.get() == buttonOverwrite) {
                handleLoadFromFile(event); // deine vorhandene Methode
            } else if (result.get() == buttonAdd) {
                handleLoadFromFileAndAdd(event); // neue Methode
            } else {
                // Abbrechen → nichts tun
            }
        }
    }

    private void clearAllPagesBeforeOverwrite() {
        clearAllSelection();
        removePauseMarkersForGrid(Gridpane1);
        removePauseMarkersForGrid(Gridpane2);
        removeAnnotationsForGrid(Gridpane1);
        removeAnnotationsForGrid(Gridpane2);
        Gridpane1.getChildren().clear();
        Gridpane2.getChildren().clear();
        refreshEmptyBlockGuides();
        notesSeite1.clear();
        notesSeite2.clear();
        clearPageTexts();

        rowOffset1 = 1;
        columnOffset1 = 0;
        rowOffset2 = 1;
        columnOffset2 = 0;
        activeGridPane = Gridpane1;
        rowOffset = rowOffset1;
        columnOffset = columnOffset1;
    }

    @FXML
    private void handleLoadFromFile(ActionEvent event) {
        chooseAndLoadFile(false);
    }

    @FXML
    private void handleLoadFromFileAndAdd(ActionEvent event) {
        chooseAndLoadFile(true);
    }

    private void chooseAndLoadFile(boolean append) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Datei laden");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("SZ-Notenschrift (*.sz)", "*.sz"),
                new FileChooser.ExtensionFilter("Alle Dateien (auch ältere Notenschriften)", "*.*"));
        // Alte Notenschriften können beliebige oder keine Endungen haben.
        chooser.setSelectedExtensionFilter(chooser.getExtensionFilters().get(1));
        File file = chooser.showOpenDialog(printGridPaneButton.getScene().getWindow());
        if (file == null) return;
        try (BufferedReader reader = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            loadDocument(reader, append);
        } catch (IOException exception) {
            Alert alert = new Alert(Alert.AlertType.ERROR, "Die Datei konnte nicht geladen werden.");
            alert.initOwner(printGridPaneButton.getScene().getWindow());
            alert.show();
        }
    }

    private boolean loadDocument(BufferedReader reader, boolean append) throws IOException {
        List<String[]> lines = reader.lines().map(Controller::splitSerializedLine).filter(Objects::nonNull).toList();
        if (append) {
            for (String page : List.of("Seite1", "Seite2")) {
                List<SerializedGridToken> incoming = lines.stream().filter(parts -> parts[0].equals(page))
                        .map(parts -> parts[1]).filter(token -> isMovableToken(token) || token.equals("PAUSENSTRICH"))
                        .map(token -> new SerializedGridToken(token, -1, -1, token.equals("PAUSENSTRICH"))).toList();
                int column = page.equals("Seite1") ? columnOffset1 : columnOffset2;
                int row = page.equals("Seite1") ? rowOffset1 : rowOffset2;
                if (!canFitGridTokens(incoming, column, row) || (row >= 119 && !incoming.isEmpty())) {
                    reportInsertionFailure("Die Datei passt nicht mehr auf " + page + ". Es wurde nichts hinzugefügt.");
                    return false;
                }
            }
        }
        recordUndoCheckpoint();
        boolean suspended = historySuspended;
        historySuspended = true;
        try {
            if (!append) clearAllPagesBeforeOverwrite();
            List<PendingSlur> pendingSlurs = new ArrayList<>();
            Map<String, Map<NoteSlot, NoteSlot>> slotMaps = new HashMap<>();
            Map<String, int[]> sourceCursors = new HashMap<>();
            String activePage = "Seite1";
            for (String[] parts : lines) {
                String page = parts[0];
                String token = parts[1];
                if (page.equals("AktiveSeite")) {
                    activePage = token;
                    continue;
                }
                if (restorePageText(page, token)) continue;
                if (!selectPageForSerializedToken(page)) continue;
                if (token.startsWith("BOGEN|")) {
                    pendingSlurs.add(new PendingSlur(page, token));
                    continue;
                }
                int[] cursor = sourceCursors.computeIfAbsent(page, key -> new int[]{0, 1});
                if (append && token.startsWith("POSITION|")) {
                    String[] coordinates = token.split("\\|");
                    cursor[0] = Integer.parseInt(coordinates[1]);
                    cursor[1] = Integer.parseInt(coordinates[2]);
                    continue;
                }
                if (append && isNoteToken(token)) {
                    slotMaps.computeIfAbsent(page, key -> new HashMap<>()).put(new NoteSlot(cursor[0], cursor[1]),
                            new NoteSlot(columnOffset, rowOffset));
                }
                appendSerializedToken(token);
                if (append && isMovableToken(token)) {
                    int count = isEmptyBlockToken(token) ? physicalEmptyBlockSize(emptyBlockSize(token), cursor[0]) : 1;
                    int index = cursor[0] + count;
                    cursor[0] = index % 41;
                    cursor[1] += (index / 41) * 17;
                }
            }
            for (PendingSlur pending : pendingSlurs) {
                selectPageForSerializedToken(pending.page());
                if (!append) restoreSpecialToken(pending.token());
                else {
                    PositionedSlur slur = parsePositionedSlur(pending.token());
                    if (slur == null) continue;
                    Map<NoteSlot, NoteSlot> mapping = slotMaps.getOrDefault(pending.page(), Map.of());
                    List<NoteSlot> slots = slur.slots().stream().map(mapping::get).filter(Objects::nonNull).toList();
                    if (slots.size() >= 2) restoreSlur(activeGridPane, slots, slur.heightOffset());
                }
            }
            selectPageForSerializedToken(activePage);
            documentDirty = append;
            if (!append) savedDocumentSnapshot = captureDocumentSnapshot();
            return true;
        } finally {
            historySuspended = suspended;
        }
    }

    private void addIconsToNoteButtons() {
        Map<Button, String> mapping = Map.ofEntries(
                Map.entry(Cis_Des, "Cis_Des.png"),
                Map.entry(D, "D.png"),
                Map.entry(Dis_Es, "Dis_Es.png"),
                Map.entry(E, "E.png"),
                Map.entry(F, "F.png"),
                Map.entry(F_1, "F_1.png"),
                Map.entry(Fis_Ges, "Fis_Ges.png"),
                Map.entry(G, "G.png"),
                Map.entry(Gis_As, "Gis_As.png"),
                Map.entry(A, "A.png"),
                Map.entry(Ais_B, "Ais_B.png"),
                Map.entry(H, "H.png"),
                Map.entry(C1, "C1.png"),
                Map.entry(Cis_Des1, "Cis_Des1.png"),
                Map.entry(D1, "D1.png"),
                Map.entry(Dis_Es1, "Dis_Es1.png"),
                Map.entry(E1, "E1.png"),
                Map.entry(Fis_Ges1, "Fis_Ges1.png"),
                Map.entry(F1, "F1.png"),
                Map.entry(G1, "G1.png"),
                Map.entry(Gis_As1, "Gis_As1.png"),
                Map.entry(A1, "A1.png")
        );

        final double ICON_MAX_WIDTH = 54;
        final double ICON_MAX_HEIGHT = 54;

        for (Map.Entry<Button, String> e : mapping.entrySet()) {
            Button btn = e.getKey();
            String fileName = e.getValue();

            if (btn == null) {
                System.err.println("⚠ Button ist null für Bild: " + fileName);
                continue;
            }

            var imageUrl = AppResources.find("Bilder/" + fileName);
            if (imageUrl == null) {
                System.err.println("Bild nicht gefunden: Bilder/" + fileName);
                continue;
            }
            try (InputStream is = imageUrl.openStream()) {
                javafx.scene.image.Image img = new javafx.scene.image.Image(is);
                if (img.isError()) {
                    System.err.println("Bild konnte nicht geladen werden: " + imageUrl + " – " + img.getException());
                    continue;
                }
                ImageView iv = new ImageView(img);

                // Größenbegrenzung & Verhalten
                iv.setPreserveRatio(true);
                iv.setFitWidth(ICON_MAX_WIDTH);
                iv.setFitHeight(ICON_MAX_HEIGHT);
                iv.setSmooth(true);
                iv.setPickOnBounds(false);

                // Lege grafisches Icon links neben dem Text
                btn.setGraphic(iv);
                btn.setContentDisplay(ContentDisplay.BOTTOM); // Bild links vom Text
                btn.setGraphicTextGap(3); // kompakter Abstand zwischen Bild und Text
            } catch (IOException ex) {
                ex.printStackTrace();
            }
        }
    }
}
