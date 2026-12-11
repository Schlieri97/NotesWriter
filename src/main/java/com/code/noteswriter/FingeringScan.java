package com.code.noteswriter;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Reads the seven-hole fingerings on the 41-column NotesWriter/GoodNotes template. */
final class FingeringScan {
    static final int COLUMNS = 41;
    static final int ROWS = 7;
    static final int WIDTH = 620;
    static final int HEIGHT = 870;
    private static final double[] HOLE_OFFSETS = {0, 1, 2, 3.75, 4.75, 5.75, 6.75};
    private static final Model MODEL = new Model();

    record Cell(int row, int column, String token) { }
    record Pause(int row, int column) { }
    record Slur(int row, int firstColumn, int lastColumn) { }
    record Mark(int x, int y, int width, int height) {
        double centerX() { return x + width / 2.0; }
        double centerY() { return y + height / 2.0; }
    }
    record Page(BufferedImage source, BufferedImage textImage, List<Cell> cells,
                List<Pause> pauses, List<Slur> slurs, List<Mark> repeatCaps, int customGrips) { }
    private record Axis(double first, double step) {
        double at(int index) { return first + index * step; }
    }
    private record Repeat(int x, String type, Mark cap) { }

    private FingeringScan() { }

    static List<Page> recognize(BufferedImage image) throws IOException {
        double aspect = (double) image.getWidth() / image.getHeight();
        if (image.getHeight() < 450 || aspect < 0.53 || aspect > 1.65) {
            throw new IOException("Bitte eine aufrechte, zugeschnittene Rasterseite oder Doppelseite mit mindestens 450 Pixeln Höhe wählen.");
        }
        List<Page> pages = new ArrayList<>();
        int panels = aspect >= 1.08 ? 2 : 1;
        for (int panel = 0; panel < panels; panel++) {
            int left = image.getWidth() * panel / panels;
            int right = image.getWidth() * (panel + 1) / panels;
            pages.add(recognizePage(image.getSubimage(left, 0, right - left, image.getHeight())));
        }
        return pages;
    }

    private static Page recognizePage(BufferedImage input) throws IOException {
        BufferedImage source = resize(input, WIDTH, HEIGHT);
        Ink ink = new Ink(source);
        Axis columns = findColumns(ink);
        int[][] rows = findRows(ink, columns);
        BufferedImage cleaned = resize(source, WIDTH, HEIGHT);
        Graphics2D eraser = cleaned.createGraphics();
        eraser.setColor(Color.WHITE);
        List<Cell> cells = new ArrayList<>();
        List<Pause> pauses = new ArrayList<>();
        List<Slur> slurs = new ArrayList<>();
        List<Mark> caps = new ArrayList<>();
        int customGrips = 0;
        try {
            for (int row = 0; row < ROWS; row++) {
                int[] y = rows[row];
                List<Repeat> repeats = findRepeats(ink, columns, y);
                Repeat[] repeatColumn = new Repeat[COLUMNS];
                for (Repeat repeat : repeats) {
                    int column = closestColumn(columns, repeat.x());
                    repeatColumn[column] = repeat;
                    eraser.fillRect(repeat.x() - 2, y[0] - 15, 5, y[6] - y[0] + 25);
                    if (repeat.cap() != null) {
                        Mark cap = repeat.cap();
                        caps.add(cap);
                        eraser.fillRect(cap.x(), cap.y(), cap.width(), cap.height());
                    }
                }

                String[] notes = new String[COLUMNS];
                for (int column = 0; column < COLUMNS; column++) {
                    int x = (int) Math.round(columns.at(column));
                    boolean[] holes = new boolean[7];
                    boolean[] outlines = new boolean[7];
                    Repeat repeat = repeatColumn[column];
                    boolean crossed = repeat != null && Math.abs(repeat.x() - x) <= 3;
                    int visibleHoles = 0;
                    for (int hole = 0; hole < holes.length; hole++) {
                        int center = y[hole];
                        if (ink.hasHoleOutline(x, center)) {
                            visibleHoles++;
                            outlines[hole] = true;
                            holes[hole] = crossed ? ink.filledAcrossRepeat(x, center, repeat.x())
                                    : ink.localDarkness(x, center) >= 0.78;
                        }
                    }
                    if (visibleHoles < 5) continue;
                    for (int hole = 0; hole < outlines.length; hole++) {
                        if (outlines[hole]) eraser.fillRect(x - 5, y[hole] - 5, 11, 11);
                    }
                    boolean octave = !crossed && hasOctaveCross(ink, x, y[2], y[3]);
                    boolean filled = false;
                    for (boolean hole : holes) filled |= hole;
                    if (filled || octave) {
                        NoteModifier modifier = crossed ? NoteModifier.NORMAL : findModifier(ink, eraser, x, y[0]);
                        notes[column] = MODEL.scannedNote(holes, octave, modifier);
                        if (notes[column].startsWith(Model.CUSTOM_GRIP_PREFIX)) customGrips++;
                        if (octave) eraser.fillRect(x - 4, y[2] + 4, 9, y[3] - y[2] - 7);
                    }
                }
                fillInteriorOpenGrips(notes, repeatColumn);
                pauses.addAll(findPauses(ink, eraser, columns, y[0], row, notes, repeatColumn));
                for (int column = 0; column < COLUMNS; column++) {
                    String token = notes[column];
                    Repeat repeat = repeatColumn[column];
                    if (repeat != null) token = token == null ? "WIEDERHOLUNG|" + repeat.type()
                            : token + "|" + repeat.type();
                    if (token != null) cells.add(new Cell(row, column, token));
                }
                slurs.addAll(findSlurs(ink, eraser, columns, y[0], row, notes));
            }
        } finally {
            eraser.dispose();
        }
        return new Page(source, cleaned, List.copyOf(cells), List.copyOf(pauses), List.copyOf(slurs),
                List.copyOf(caps), customGrips);
    }

    private static Axis findColumns(Ink ink) throws IOException {
        double[] projection = new double[WIDTH];
        for (int x = 7; x < WIDTH - 7; x++) {
            for (int y = 105; y < HEIGHT - 25; y++) {
                if (ink.dark(x, y)) projection[x]++;
            }
        }
        double bestScore = Double.NEGATIVE_INFINITY;
        Axis best = new Axis(30, 14);
        for (double step = 12.6; step <= 15.1; step += 0.025) {
            for (double start = 10; start <= 54 && start + 40 * step < WIDTH - 9; start += 0.5) {
                double score = 0;
                for (int column = 0; column < COLUMNS; column++) {
                    int x = (int) Math.round(start + column * step);
                    score += (2 * Math.min(projection[x - 3], projection[x + 3])
                            + projection[x - 4] + projection[x + 4]) / 4
                            - (projection[x - 6] + projection[x + 6]) / 2;
                }
                if (score > bestScore) {
                    bestScore = score;
                    best = new Axis(start, step);
                }
            }
        }
        if (bestScore < 1300) throw rasterNotFound();
        return best;
    }

    private static int[][] findRows(Ink ink, Axis columns) throws IOException {
        double[] projection = new double[HEIGHT];
        for (int y = 80; y < HEIGHT - 8; y++) {
            for (int column = 0; column < COLUMNS; column++) {
                int x = (int) Math.round(columns.at(column));
                int vertical = Math.min(ink.darkCount(x - 2, y - 4, 5, 2),
                        ink.darkCount(x - 2, y + 3, 5, 2));
                int horizontal = Math.min(ink.darkCount(x - 5, y - 1, 4, 3),
                        ink.darkCount(x + 2, y - 1, 4, 3));
                projection[y] += Math.min(vertical, horizontal) / 3.0;
            }
        }
        double bestScore = Double.NEGATIVE_INFINITY;
        double first = 113, lineStep = 107, holeStep = 11;
        for (int start = 92; start <= 136; start++) {
            for (double spacing = 98; spacing <= 113; spacing += 0.5) {
                for (double pitch = 10; pitch <= 13; pitch += 0.25) {
                    if (start + 6 * spacing + 6.75 * pitch >= HEIGHT - 3) continue;
                    double score = 0;
                    for (int row = 0; row < ROWS; row++) {
                        for (double offset : HOLE_OFFSETS) {
                            score += projection[(int) Math.round(start + spacing * row + pitch * offset)];
                        }
                    }
                    if (score > bestScore) {
                        bestScore = score;
                        first = start;
                        lineStep = spacing;
                        holeStep = pitch;
                    }
                }
            }
        }
        if (bestScore < 1100) throw rasterNotFound();
        int[][] rows = new int[ROWS][7];
        for (int row = 0; row < ROWS; row++) {
            for (int hole = 0; hole < 7; hole++) {
                int center = (int) Math.round(first + lineStep * row + holeStep * HOLE_OFFSETS[hole]);
                int peak = center;
                for (int y = center - 3; y <= center + 3; y++) {
                    if (projection[y] - Math.abs(y - center) * 0.7
                            > projection[peak] - Math.abs(peak - center) * 0.7) peak = y;
                }
                rows[row][hole] = peak;
            }
        }
        return rows;
    }

    private static IOException rasterNotFound() {
        return new IOException("Das Raster mit 41 Spalten und sieben Griffzeilen wurde nicht sicher erkannt. "
                + "Bitte die Seite gerade und eng an den Papierkanten zuschneiden.");
    }

    private static List<Repeat> findRepeats(Ink ink, Axis columns, int[] y) {
        List<Repeat> repeats = new ArrayList<>();
        int first = (int) columns.first() - 6;
        int last = (int) columns.at(COLUMNS - 1) + 6;
        int height = y[6] - y[0] + 7;
        int current = -1;
        int best = 0;
        for (int x = first; x <= last + 1; x++) {
            int count = x <= last ? ink.darkCount(x, y[0] - 4, 1, height) : 0;
            if (count >= height * 0.79) {
                if (count > best) {
                    current = x;
                    best = count;
                }
            } else if (current >= 0) {
                repeats.add(classifyRepeat(ink, current, y[0]));
                current = -1;
                best = 0;
            }
        }
        for (int index = repeats.size() - 1; index > 0; index--) {
            Repeat right = repeats.get(index);
            Repeat left = repeats.get(index - 1);
            if (right.x() - left.x() >= 3 && right.x() - left.x() <= 7
                    && right.cap() == null && left.cap() == null) {
                repeats.set(index - 1, new Repeat((left.x() + right.x()) / 2, "DOPPELSTRICH", null));
                repeats.remove(index);
            }
        }
        return repeats;
    }

    private static Repeat classifyRepeat(Ink ink, int x, int top) {
        Mark bestCap = null;
        String type = "EINZELSTRICH";
        int bestWidth = 0;
        for (int y = top - 15; y <= top - 5; y++) {
            if (ink.darkCount(x - 1, y, 3, 1) == 0) continue;
            int left = 0;
            int right = 0;
            while (left < 22 && ink.dark(x - left - 1, y)) left++;
            while (right < 22 && ink.dark(x + right + 1, y)) right++;
            if (Math.max(left, right) < 7 || left + right <= bestWidth) continue;
            bestWidth = left + right;
            bestCap = new Mark(x - left - 1, y - 1, left + right + 3, 3);
            type = left >= 7 && right >= 7 ? "MITTE" : right >= 7 ? "ANFANG" : "ENDE";
        }
        return new Repeat(x, type, bestCap);
    }

    private static boolean hasOctaveCross(Ink ink, int x, int upper, int lower) {
        if (lower - upper < 16) return false;
        int middle = (upper + lower) / 2;
        for (int y = middle - 2; y <= middle + 2; y++) {
            if (ink.dark(x, y)
                    && ink.darkCount(x - 3, y - 3, 3, 3) >= 2
                    && ink.darkCount(x + 1, y - 3, 3, 3) >= 2
                    && ink.darkCount(x - 3, y + 1, 3, 3) >= 2
                    && ink.darkCount(x + 1, y + 1, 3, 3) >= 2) return true;
        }
        return false;
    }

    private static NoteModifier findModifier(Ink ink, Graphics2D eraser, int x, int top) {
        int left = x - 6, upper = top - 20;
        for (Mark mark : ink.components(left, upper, 13, 16)) {
            if (mark.x() == left || mark.x() + mark.width() == left + 13 || mark.y() == upper
                    || Math.abs(mark.centerX() - x) > 2.8) continue;
            NoteModifier modifier;
            if (mark.height() <= 4 && mark.width() >= 6 && mark.y() >= top - 13) {
                modifier = NoteModifier.LANG;
            } else if (mark.height() >= 2 && mark.height() <= 5 && mark.width() >= 2
                    && mark.width() <= 5 && mark.y() >= top - 12 && mark.centerY() <= top - 6) {
                modifier = NoteModifier.KURZ;
            } else if (mark.height() >= 8 && mark.width() >= 3 && mark.width() <= 6
                    && mark.y() + mark.height() <= top - 5
                    && ink.darkCount(mark.x(), mark.y() + mark.height() / 2, mark.width(), 1) >= 2
                    && ink.darkCount(mark.x(), mark.y() + mark.height() - 2, mark.width(), 2) <= 5) {
                modifier = NoteModifier.FESTE;
            } else {
                continue;
            }
            eraser.fillRect(mark.x() - 1, mark.y() - 1, mark.width() + 2, mark.height() + 2);
            return modifier;
        }
        return NoteModifier.NORMAL;
    }

    private static void fillInteriorOpenGrips(String[] notes, Repeat[] repeatColumn) {
        int previous = -1;
        for (int column = 0; column < COLUMNS; column++) {
            if (repeatColumn[column] != null) previous = -1;
            if (notes[column] == null) continue;
            if (previous >= 0 && column - previous <= 3) {
                Arrays.fill(notes, previous + 1, column, "Cis_Des|NORMAL");
            }
            previous = column;
        }
    }

    private static int closestColumn(Axis columns, double x) {
        return Math.clamp((int) Math.round((x - columns.first()) / columns.step()), 0, COLUMNS - 1);
    }

    private static List<Pause> findPauses(Ink ink, Graphics2D eraser, Axis columns, int top,
                                          int row, String[] notes, Repeat[] repeats) {
        List<Pause> pauses = new ArrayList<>();
        for (int column = 1; column < COLUMNS; column++) {
            if (notes[column - 1] == null || notes[column] == null
                    || repeats[column - 1] != null || repeats[column] != null) continue;
            int middle = (int) Math.round(columns.at(column) - columns.step() / 2);
            for (int x = middle - 2; x <= middle + 2; x++) {
                if (!ink.dark(x, top - 4)) continue;
                int first = top - 4, last = first;
                while (first > top - 20 && ink.dark(x, first - 1)) first--;
                while (last < top + 14 && ink.dark(x, last + 1)) last++;
                if (first < top - 17 || last < top + 1 || last > top + 9 || last - first < 11
                        || ink.darkCount(x - 3, first + 2, 1, 7) > 2
                        || ink.darkCount(x + 3, first + 2, 1, 7) > 2) continue;
                pauses.add(new Pause(row, column));
                eraser.fillRect(x - 1, first, 3, last - first + 1);
                break;
            }
        }
        return pauses;
    }

    private static List<Slur> findSlurs(Ink ink, Graphics2D eraser, Axis columns, int top,
                                        int row, String[] notes) {
        List<Slur> slurs = new ArrayList<>();
        for (int first = 0; first < COLUMNS - 1; first++) {
            if (notes[first] == null) continue;
            int end = first + 1;
            while (end <= Math.min(first + 3, COLUMNS - 1) && notes[end] != null) end++;
            for (int last = end - 1; last > first; last--) {
                int x1 = (int) Math.round(columns.at(first));
                int x2 = (int) Math.round(columns.at(last));
                int middle = (x1 + x2) / 2;
                Mark center = ink.bounds(middle - 2, top - 22, 5, 15);
                if (center == null || center.y() == top - 22) continue;
                int apex = center.y();
                if (center.height() > 6 || apex > top - 13
                        || ink.darkCount(x1 - 3, apex + 4, 8, 8) < 3
                        || ink.darkCount(x2 - 4, apex + 4, 8, 8) < 3
                        || ink.darkCount(x1 + 3, apex, 4, 3) > 6
                        || ink.darkCount(x2 - 2, apex, 4, 3) > 4) continue;
                boolean continuous = true;
                for (int x = x1 + 3; x <= x2 - 3; x++) {
                    if (ink.darkCount(x, apex, 1, 12) == 0) continuous = false;
                }
                if (!continuous) continue;
                slurs.add(new Slur(row, first, last));
                eraser.fillRect(x1 + 6, apex, x2 - x1 - 1, Math.min(13, top - apex - 5));
                eraser.fillRect(x1, apex + 4, 6, Math.min(9, top - apex - 9));
                first = last - 1;
                break;
            }
        }
        return slurs;
    }

    static BufferedImage resize(BufferedImage source, int width, int height) {
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = result.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        return result;
    }

    private static final class Ink {
        private final boolean[][] dark = new boolean[HEIGHT][WIDTH];

        Ink(BufferedImage image) {
            for (int y = 0; y < HEIGHT; y++) {
                for (int x = 0; x < WIDTH; x++) {
                    int rgb = image.getRGB(x, y);
                    int luminance = (54 * ((rgb >>> 16) & 255) + 183 * ((rgb >>> 8) & 255)
                            + 19 * (rgb & 255)) / 256;
                    dark[y][x] = luminance < 145;
                }
            }
        }

        boolean dark(int x, int y) {
            return x >= 0 && x < WIDTH && y >= 0 && y < HEIGHT && dark[y][x];
        }

        int darkCount(int x, int y, int width, int height) {
            int count = 0;
            for (int row = y; row < y + height; row++) {
                for (int col = x; col < x + width; col++) {
                    if (dark(col, row)) count++;
                }
            }
            return count;
        }

        double localDarkness(int x, int y) {
            return darkCount(x - 1, y - 1, 3, 3) / 9.0;
        }

        boolean hasHoleOutline(int x, int y) {
            return darkCount(x - 2, y - 4, 5, 2) >= 2
                    && darkCount(x - 2, y + 3, 5, 2) >= 2
                    && darkCount(x - 5, y - 1, 3, 3) >= 2
                    && darkCount(x + 2, y - 1, 3, 3) >= 2;
        }

        boolean filledAcrossRepeat(int x, int y, int line) {
            int sample = x + (x <= line ? -1 : 1);
            return darkCount(sample, y - 1, 1, 3) >= 2
                    && darkCount(sample + (x <= line ? -1 : 1), y - 1, 1, 3) >= 2;
        }

        Mark bounds(int x, int y, int width, int height) {
            int left = x + width, right = x - 1, top = y + height, bottom = y - 1;
            for (int row = y; row < y + height; row++) {
                for (int col = x; col < x + width; col++) {
                    if (!dark(col, row)) continue;
                    left = Math.min(left, col);
                    right = Math.max(right, col);
                    top = Math.min(top, row);
                    bottom = Math.max(bottom, row);
                }
            }
            return right < left ? null : new Mark(left, top, right - left + 1, bottom - top + 1);
        }

        List<Mark> components(int x, int y, int width, int height) {
            List<Mark> marks = new ArrayList<>();
            boolean[] seen = new boolean[width * height];
            int[] queue = new int[seen.length];
            for (int pixel = 0; pixel < seen.length; pixel++) {
                int column = pixel % width, row = pixel / width;
                if (seen[pixel] || !dark(x + column, y + row)) continue;
                int left = column, right = column, top = row, bottom = row;
                int next = 0, end = 1;
                queue[0] = pixel;
                seen[pixel] = true;
                while (next < end) {
                    int current = queue[next++];
                    column = current % width;
                    row = current / width;
                    left = Math.min(left, column);
                    right = Math.max(right, column);
                    top = Math.min(top, row);
                    bottom = Math.max(bottom, row);
                    for (int r = Math.max(0, row - 1); r <= Math.min(height - 1, row + 1); r++) {
                        for (int c = Math.max(0, column - 1); c <= Math.min(width - 1, column + 1); c++) {
                            int neighbor = r * width + c;
                            if (!seen[neighbor] && dark(x + c, y + r)) {
                                seen[neighbor] = true;
                                queue[end++] = neighbor;
                            }
                        }
                    }
                }
                marks.add(new Mark(x + left, y + top, right - left + 1, bottom - top + 1));
            }
            return marks;
        }
    }
}
