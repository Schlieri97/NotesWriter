package com.code.noteswriter;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.concurrent.TimeUnit;

final class ScanImport {
    private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");
    private static final int OCR_SCALE = 2;

    record TextLine(String text, int x, int baseline, int size) { }
    record Page(FingeringScan.Page grips, List<TextLine> texts) { }
    record Result(List<Page> pages, String textWarning) { }
    private record Word(String line, int x, int y, int width, int height, String text) {
        int right() { return x + width; }
        int bottom() { return y + height; }
    }

    private ScanImport() { }

    static Result read(List<Path> files, int firstPdfPage, int numberOfPdfPages) throws IOException, InterruptedException {
        try (Scratch scratch = new Scratch()) {
            List<FingeringScan.Page> grips = new ArrayList<>();
            for (Path file : files) {
                List<Path> images = isPdf(file)
                        ? renderPdf(file, firstPdfPage, numberOfPdfPages, scratch)
                        : List.of(file);
                for (Path image : images) {
                    grips.addAll(FingeringScan.recognize(readImage(image)));
                    if (grips.size() > 2) {
                        throw new IOException("Eine NotesWriter-Datei fasst zwei Rasterseiten. "
                                + "Bitte eine Doppelseite oder bis zu zwei Einzelseiten auswählen.");
                    }
                }
            }
            List<Page> pages = new ArrayList<>();
            String warning = "";
            for (FingeringScan.Page page : grips) {
                List<TextLine> texts = List.of();
                if (warning.isEmpty()) {
                    try {
                        texts = readText(page, scratch);
                    } catch (IOException exception) {
                        warning = WINDOWS
                                ? "Die Windows-Texterkennung war nicht verfügbar. Prüfe, ob das OCR-Sprachpaket installiert ist."
                                : "Die Texterkennung benötigt Tesseract. Installiere für Deutsch auch die Sprachdaten „deu“.";
                    }
                }
                pages.add(new Page(page, texts));
            }
            return new Result(List.copyOf(pages), warning);
        }
    }

    static boolean isPdf(Path file) {
        return file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".pdf");
    }

    private static BufferedImage readImage(Path path) throws IOException {
        try (var stream = ImageIO.createImageInputStream(path.toFile())) {
            if (stream == null) throw new IOException("Bilddatei konnte nicht geöffnet werden.");
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IOException("Bilddatei konnte nicht gelesen werden. Unterstützt werden PNG, JPG und TIFF.");
            var reader = readers.next();
            try {
                reader.setInput(stream);
                int sample = Math.max(1, Math.max(reader.getWidth(0), reader.getHeight(0)) / 2300);
                var options = reader.getDefaultReadParam();
                options.setSourceSubsampling(sample, sample, 0, 0);
                return reader.read(0, options);
            } finally {
                reader.dispose();
            }
        }
    }

    private static List<Path> renderPdf(Path path, int first, int count, Scratch scratch) throws IOException, InterruptedException {
        Path prefix = scratch.dir.resolve("pdf-");
        if (WINDOWS) {
            runWindows("pdf", path, prefix, first, count, scratch);
        } else {
            run(List.of(executable("pdftoppm"), "-f", String.valueOf(first),
                    "-l", String.valueOf(first + count - 1), "-scale-to-y", "1740",
                    "-scale-to-x", "-1", "-png", path.toAbsolutePath().toString(), prefix.toString()), scratch);
        }
        try (var files = Files.list(scratch.dir)) {
            var images = files.filter(p -> p.getFileName().toString().startsWith("pdf-"))
                    .sorted(Comparator.comparingInt(ScanImport::renderedPageNumber)).toList();
            if (images.size() != count) throw new IOException("Nicht alle ausgewählten Seiten sind in der PDF-Datei vorhanden.");
            return images;
        }
    }

    private static int renderedPageNumber(Path image) {
        return Integer.parseInt(image.getFileName().toString().replaceAll("[^0-9]", ""));
    }

    private static List<TextLine> readText(FingeringScan.Page page, Scratch scratch) throws IOException, InterruptedException {
        Path image = scratch.dir.resolve("ocr.png");
        BufferedImage cleaned = FingeringScan.resize(page.textImage(),
                FingeringScan.WIDTH * OCR_SCALE, FingeringScan.HEIGHT * OCR_SCALE);
        ImageIO.write(cleaned, "png", image.toFile());
        List<Word> words;
        if (WINDOWS) {
            words = runWindows("ocr", image, null, 1, 1, scratch).stream()
                    .filter(line -> line.matches("[0-9]+( [0-9]+){4} [A-Za-z0-9+/=]+"))
                    .map(ScanImport::windowsWord).toList();
        } else {
            String tesseract = executable("tesseract");
            List<String> languages = run(List.of(tesseract, "--list-langs"), scratch);
            String selected = languages.contains("deu") && languages.contains("eng") ? "deu+eng"
                    : languages.contains("deu") ? "deu" : "eng";
            words = run(List.of(tesseract, image.toString(), "stdout", "-l", selected, "--psm", "11", "tsv"), scratch)
                    .stream().filter(line -> line.startsWith("5\t")).map(ScanImport::tesseractWord).toList();
        }
        return textLines(words, page.repeatCaps());
    }

    private static Word windowsWord(String line) {
        String[] parts = line.split(" ", 6);
        return new Word(parts[0], coordinate(parts[1]), coordinate(parts[2]),
                coordinate(parts[3]), coordinate(parts[4]),
                new String(Base64.getDecoder().decode(parts[5]), StandardCharsets.UTF_8));
    }

    private static Word tesseractWord(String line) {
        String[] parts = line.split("\t", 12);
        return new Word(String.join("/", parts[1], parts[2], parts[3], parts[4]),
                coordinate(parts[6]), coordinate(parts[7]), coordinate(parts[8]), coordinate(parts[9]),
                parts.length == 12 ? parts[11] : "");
    }

    private static int coordinate(String value) {
        return (int) Math.round(Integer.parseInt(value) / (double) OCR_SCALE);
    }

    private static List<TextLine> textLines(List<Word> words, List<FingeringScan.Mark> caps) {
        List<TextLine> result = new ArrayList<>();
        var groups = words.stream().filter(word -> !word.text().isBlank())
                .collect(Collectors.groupingBy(Word::line, LinkedHashMap::new, Collectors.toList()));
        for (List<Word> line : groups.values()) {
            List<Word> phrase = new ArrayList<>();
            for (Word word : line.stream().sorted(Comparator.comparingInt(Word::x)).toList()) {
                if (isRepeatLabel(word, caps)) {
                    addLine(result, phrase);
                    phrase.clear();
                    addLine(result, List.of(word));
                } else if (word.text().matches("[0oO•|]+") || word.text().matches("[fFxX]{1,3}")) {
                    // Stray fragments left by the note grid and its modifiers.
                    if (word.text().matches("[fFxX]") && !phrase.isEmpty()
                            && word.x() - phrase.getLast().right() <= 9) phrase.add(word);
                } else {
                    if (!phrase.isEmpty() && word.x() - phrase.getLast().right() > 36) {
                        addLine(result, phrase);
                        phrase.clear();
                    }
                    phrase.add(word);
                }
            }
            addLine(result, phrase);
        }
        return result.stream().sorted(Comparator.comparingInt(TextLine::baseline).thenComparingInt(TextLine::x)).toList();
    }

    private static boolean isRepeatLabel(Word word, List<FingeringScan.Mark> caps) {
        if (word.text().matches("[2-9][xX×]")) return true;
        if (!word.text().matches("[1-9]\\.?")) return false;
        return caps.stream().anyMatch(cap -> word.x() >= cap.x() - 12 && word.right() <= cap.x() + cap.width() + 16
                && word.y() >= cap.y() - 26 && word.y() < cap.y());
    }

    private static void addLine(List<TextLine> result, List<Word> words) {
        if (words.isEmpty()) return;
        String value = words.stream().map(Word::text).collect(Collectors.joining(" "))
                .strip().replaceAll("\\s+([.,!?])", "$1");
        Word first = words.getFirst();
        if (value.matches("[0-9]{1,2}") && first.y() >= 830) return;
        if (value.length() == 1 && first.width() < 5) return;
        int[] heights = words.stream().mapToInt(Word::height).sorted().toArray();
        int height = heights[heights.length / 2];
        int baseline = words.stream().mapToInt(word -> Math.min(word.bottom(), word.y() + height))
                .sorted().skip(words.size() / 2).findFirst().orElse(first.bottom());
        result.add(new TextLine(value, first.x(), baseline, Math.clamp((int) Math.round(height * 1.18), 8, 72)));
    }

    private static String executable(String name) {
        for (String root : List.of("/opt/homebrew/bin", "/usr/local/bin")) {
            Path candidate = Path.of(root, name);
            if (Files.isExecutable(candidate)) return candidate.toString();
        }
        return name;
    }

    private static List<String> runWindows(String mode, Path input, Path prefix, int first, int count, Scratch scratch)
            throws IOException, InterruptedException {
        var resource = AppResources.find("scan-windows.ps1");
        if (resource == null) throw new IOException("Die Windows-Komponente für den Scan-Import fehlt.");
        String script;
        try (InputStream stream = resource.openStream()) {
            script = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        // Only bundled source is executable. File names are passed as values through the environment.
        String command = "& {\n" + script + "\n} -Mode " + mode
                + " -InputFile $env:NOTESWRITER_SCAN_INPUT -OutputPrefix $env:NOTESWRITER_SCAN_OUTPUT"
                + " -FirstPage " + first + " -PageCount " + count;
        String encoded = Base64.getEncoder().encodeToString(command.getBytes(StandardCharsets.UTF_16LE));
        Path powershell = Path.of(System.getenv().getOrDefault("SystemRoot", "C:\\Windows"),
                "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
        ProcessBuilder builder = new ProcessBuilder(powershell.toString(), "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded);
        builder.environment().put("NOTESWRITER_SCAN_INPUT", input.toAbsolutePath().toString());
        builder.environment().put("NOTESWRITER_SCAN_OUTPUT", prefix == null ? "" : prefix.toString());
        return run(builder, scratch);
    }

    private static List<String> run(List<String> command, Scratch scratch) throws IOException, InterruptedException {
        return run(new ProcessBuilder(command), scratch);
    }

    private static List<String> run(ProcessBuilder builder, Scratch scratch) throws IOException, InterruptedException {
        Path output = scratch.dir.resolve("stdout");
        Process process;
        try {
            process = builder.redirectOutput(output.toFile()).redirectError(scratch.dir.resolve("stderr").toFile()).start();
        } catch (IOException exception) {
            throw new IOException("Hilfsprogramm für den Scan-Import fehlt: " + builder.command().getFirst(), exception);
        }
        try {
            if (!process.waitFor(45, TimeUnit.SECONDS)) throw new IOException("Zeitlimit beim Lesen der Scandatei erreicht.");
            if (process.exitValue() != 0) throw new IOException("Die Scandatei konnte nicht verarbeitet werden.");
            return Files.readAllLines(output, StandardCharsets.UTF_8);
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }

    private static final class Scratch implements AutoCloseable {
        final Path dir = Files.createTempDirectory("noteswriter-scan-");

        Scratch() throws IOException { }

        @Override public void close() throws IOException {
            try (var paths = Files.list(dir)) {
                for (Path file : paths.toList()) Files.deleteIfExists(file);
            }
            Files.deleteIfExists(dir);
        }
    }
}
