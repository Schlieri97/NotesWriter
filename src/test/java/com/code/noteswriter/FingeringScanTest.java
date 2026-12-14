package com.code.noteswriter;

import org.junit.jupiter.api.Test;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FingeringScanTest {
    @Test
    void theFAboveTheGripDistinguishesHighFFromNormalGisAs() {
        Model model = new Model();
        boolean[] holes = {true, true, false, true, false, false, false};

        assertEquals(Model.HIGH_F + "|NORMAL", model.scannedNote(holes, false, NoteModifier.FESTE));
        assertEquals("Gis_As|NORMAL", model.scannedNote(holes, false, NoteModifier.NORMAL));
        assertEquals("Gis_As|OKTAV", model.scannedNote(holes, true, NoteModifier.NORMAL));
    }

    @Test
    void recognizesNotesAndRepeatBarWhileLeavingUnmarkedTemplateRowsEmpty() throws IOException {
        BufferedImage image = new BufferedImage(FingeringScan.WIDTH, FingeringScan.HEIGHT, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            graphics.setColor(Color.BLACK);
            graphics.setStroke(new BasicStroke(1.3f));
            int[] heights = {0, 11, 22, 41, 52, 63, 74};
            for (int row = 0; row < FingeringScan.ROWS; row++) {
                for (int column = 0; column < FingeringScan.COLUMNS; column++) {
                    int x = x(column);
                    for (int hole = 0; hole < heights.length; hole++) {
                        int y = 113 + 108 * row + heights[hole];
                        boolean filled = row == 0 && ((column == 1 && hole < 3)
                                || (column == 3 && hole < 2));
                        if (filled) graphics.fillOval(x - 4, y - 4, 9, 9);
                        else graphics.drawOval(x - 3, y - 4, 6, 8);
                    }
                }
            }
            graphics.setStroke(new BasicStroke(2));
            graphics.drawLine(x(0), 102, x(0), 192);
            graphics.drawLine(x(0), 102, x(0) + 18, 102);
            graphics.drawLine(x(4), 102, x(4), 192);
            graphics.drawLine(x(4) - 16, 102, x(4), 102);
            int pause = (x(2) + x(3)) / 2;
            graphics.drawLine(pause, 103, pause, 119);
        } finally {
            graphics.dispose();
        }
        var page = FingeringScan.recognize(image).getFirst();
        assertEquals(List.of(
                new FingeringScan.Cell(0, 0, "WIEDERHOLUNG|ANFANG"),
                new FingeringScan.Cell(0, 1, "G|NORMAL"),
                new FingeringScan.Cell(0, 2, "Cis_Des|NORMAL"),
                new FingeringScan.Cell(0, 3, "A|NORMAL"),
                new FingeringScan.Cell(0, 4, "WIEDERHOLUNG|ENDE")
        ), page.cells());
        assertEquals(List.of(new FingeringScan.Pause(0, 3)), page.pauses());
    }

    @Test
    void rejectsAnImageWithoutTheGriffRaster() {
        BufferedImage blank = new BufferedImage(FingeringScan.WIDTH, FingeringScan.HEIGHT, BufferedImage.TYPE_INT_RGB);
        var graphics = blank.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, blank.getWidth(), blank.getHeight());
        graphics.dispose();
        assertThrows(IOException.class, () -> FingeringScan.recognize(blank));
        BufferedImage solidBlack = new BufferedImage(FingeringScan.WIDTH, FingeringScan.HEIGHT, BufferedImage.TYPE_INT_RGB);
        assertThrows(IOException.class, () -> FingeringScan.recognize(solidBlack));
    }

    private static int x(int column) {
        return (int) Math.round(30 + column * 14.15);
    }
}
