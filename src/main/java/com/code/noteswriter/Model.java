package com.code.noteswriter;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public class Model {
    static final String CUSTOM_GRIP_PREFIX = "GRIFF_";
    static final String HIGH_F = "F_HOCH";
    private final Map<String, boolean[]> griffTabellen;

    public Model() {
        griffTabellen = new HashMap<>();

        griffTabellen.put("D_Oktav", new boolean[] {true, true, true, true, true, true, true});
        griffTabellen.put("Dis_Es_Oktav", new boolean[] {true, true, true, true, true, true, false});
        griffTabellen.put("E_Oktav", new boolean[] {true, true, true, true, true, false, false});
        griffTabellen.put("F_Oktav", new boolean[] {true, true, true, true, false, true, true});
        griffTabellen.put("F_1_Oktav", new boolean[] {true, true, true, true, false, true, false});
        griffTabellen.put("Fis_Ges_Oktav", new boolean[] {true, true, true, false, true, true, true});
        griffTabellen.put("G_Oktav", new boolean[] {true, true, true, false, false, false, false});
        griffTabellen.put("Gis_As_Oktav", new boolean[] {true, true, false, true, false, false, false});
        griffTabellen.put("A_Oktav", new boolean[] {true, true, false, false, false, false, false});
        griffTabellen.put("Ais_B_Oktav", new boolean[] {true, false, true, true, true, true, false});
        griffTabellen.put("H_Oktav", new boolean[] {true, false, false, false, false, false, false});
        griffTabellen.put("C1_Oktav", new boolean[] {false, true, true, false, false, false, false});
        griffTabellen.put("Cis_Des1_Oktav", new boolean[] {false, true, true, true, false, false, false});
        griffTabellen.put("D1_Oktav", new boolean[] {false, true, true, false, false, false, false});

        griffTabellen.put("Cis_Des", new boolean[] {false, false, false, false, false, false, false});
        griffTabellen.put("D", new boolean[] {false, true, true, true, true, true, true});
        griffTabellen.put("Dis_Es", new boolean[] {true, true, true, true, true, true, false});
        griffTabellen.put("E", new boolean[] {true, true, true, true, true, false, false});
        griffTabellen.put("F", new boolean[] {true, true, true, true, false, false, false});
        griffTabellen.put("F_1", new boolean[] {true, true, true, true, false, true, false});
        griffTabellen.put("Fis_Ges", new boolean[] {true, true, true, false, true, true, false});
        griffTabellen.put("G", new boolean[] {true, true, true, false, false, false, false});
        griffTabellen.put("Gis_As", new boolean[] {true, true, false, true, false, false, false});
        griffTabellen.put("A", new boolean[] {true, true, false, false, false, false, false});
        griffTabellen.put("Ais_B", new boolean[] {true, true, false, true, true, true, false});
        griffTabellen.put("H", new boolean[] {true, false, false, false, false, false, false});
        griffTabellen.put("C1", new boolean[] {false, true, false, true, true, true, false});
        griffTabellen.put("Cis_Des1", new boolean[] {false, true, true, true, false, false, false});
        griffTabellen.put("D1", new boolean[] {false, true, true, false, false, false, false});
        griffTabellen.put("Dis_Es1", new boolean[] {false, true, true, false, true, true, false});
        griffTabellen.put("E1", new boolean[] {true, true, false, false, true, true, false});
        griffTabellen.put("Fis_Ges1", new boolean[] {true, false, false, true, false, false, true});
        griffTabellen.put(HIGH_F, new boolean[] {true, true, false, true, false, false, false});
        griffTabellen.put("G1", new boolean[] {true, false, true, false, false, false, true});
        griffTabellen.put("Gis_As1", new boolean[] {false, false, true, false, false, true, false});
        griffTabellen.put("A1", new boolean[] {false, true, true, true, true, false, true});
    }

    public boolean[] getGriff(String note) {
        String base = note.endsWith("_Oktav") ? note.substring(0, note.length() - 6) : note;
        if (isCustomGrip(base)) {
            boolean[] holes = new boolean[7];
            for (int i = 0; i < holes.length; i++) {
                holes[i] = base.charAt(CUSTOM_GRIP_PREFIX.length() + i) == '1';
            }
            return holes;
        }
        return griffTabellen.getOrDefault(canonicalPitch(note), new boolean[7]);
    }

    static String canonicalPitch(String note) {
        return "F1".equals(note) ? "Fis_Ges1" : note;
    }

    static boolean isCustomGrip(String base) {
        return base.matches(CUSTOM_GRIP_PREFIX + "[01]{7}");
    }

    String scannedNote(boolean[] holes, boolean octave, NoteModifier articulation) {
        if (!octave && articulation == NoteModifier.FESTE && Arrays.equals(griffTabellen.get(HIGH_F), holes)) {
            return HIGH_F + "|" + NoteModifier.NORMAL;
        }
        var matches = griffTabellen.entrySet().stream()
                .filter(entry -> !entry.getKey().equals(HIGH_F))
                .filter(entry -> entry.getKey().endsWith("_Oktav") == octave)
                .filter(entry -> Arrays.equals(entry.getValue(), holes))
                .map(Map.Entry::getKey).toList();
        String base;
        if (matches.size() == 1) {
            base = matches.getFirst();
            if (octave) base = base.substring(0, base.length() - 6);
        } else {
            StringBuilder custom = new StringBuilder(CUSTOM_GRIP_PREFIX);
            for (boolean hole : holes) custom.append(hole ? '1' : '0');
            base = custom.toString();
        }
        NoteModifier modifier = octave ? articulation.withOctave() : articulation;
        return base + "|" + modifier;
    }
}
