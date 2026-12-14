package com.code.noteswriter;

import java.util.ArrayList;
import java.util.List;

final class FlutePitchMapping {
    enum Register {
        OCTAVE("Oktavtöne", NoteModifier.OKTAV, List.of(
                "D", "Dis_Es", "E", "F", "Fis_Ges", "G", "Gis_As", "A", "Ais_B", "H", "C1")),
        NORMAL("Normale Töne", NoteModifier.NORMAL, List.of(
                "Cis_Des", "D", "Dis_Es", "E", "F", "F_1", "Fis_Ges", "G", "Gis_As", "A", "Ais_B", "H")),
        HIGH("Hohe Töne", NoteModifier.NORMAL, List.of(
                "C1", "Cis_Des1", "D1", "Dis_Es1", "E1", Model.HIGH_F, "Fis_Ges1", "G1", "Gis_As1", "A1"));

        private final String label;
        private final List<Note> notes;

        Register(String label, NoteModifier modifier, List<String> pitches) {
            this.label = label;
            this.notes = pitches.stream().map(pitch -> new Note(pitch, modifier)).toList();
        }

        String label() {
            return label;
        }

        List<Note> notes() {
            return notes;
        }
    }

    record Note(String base, NoteModifier modifier) {
        String pitchLabel() {
            return switch (base) {
                case "F_1", Model.HIGH_F -> "F";
                default -> base.replaceFirst("1$", "").replace('_', '/');
            };
        }

        Note oneOctaveLower() {
            boolean alternativeF = base.equals("F_1");
            int index = BASE.indexOf(alternativeF ? "F" : Model.canonicalPitch(base));
            if (index < 0) return this;

            int midi = 73 + index - (modifier.isOctave() ? 12 : 0);
            Note lower = forMidi(midi - 12);
            if (lower == null) return this;

            return new Note(alternativeF ? base : lower.base(),
                    lower.modifier().isOctave() ? modifier.withOctave() : modifier.withoutOctave());
        }

        @Override public String toString() {
            return fingeringName(base) + (modifier.isOctave() ? " (Oktav)" : "");
        }
    }
    private static final List<String> BASE = List.of("Cis_Des", "D", "Dis_Es", "E", "F", "Fis_Ges", "G",
            "Gis_As", "A", "Ais_B", "H", "C1", "Cis_Des1", "D1", "Dis_Es1", "E1", Model.HIGH_F,
            "Fis_Ges1", "G1", "Gis_As1", "A1");

    static List<String> fingerings() {
        List<String> fingerings = new ArrayList<>(BASE);
        fingerings.add(fingerings.indexOf("F") + 1, "F_1");
        return List.copyOf(fingerings);
    }

    static String fingeringName(String base) {
        String pitch = Model.canonicalPitch(base);
        if (pitch.equals(Model.HIGH_F)) return "F hoch";
        if (pitch.equals("F_1")) return "F (Tabelle)";
        return pitch.replace('_', '/');
    }

    static Note forMidi(int midi) {
        // In this chart "Oktav" marks the LOWER register, confirmed by the
        // measured Ces pitches: D_Oktav ~550 Hz, D ~1124 Hz, D1 ~2207 Hz.
        // Instrument transposition and grip-register correction happen upstream.
        if (midi >= 62 && midi <= 72) return new Note(BASE.get(midi - 61), NoteModifier.OKTAV);
        if (midi >= 73 && midi <= 93) return new Note(BASE.get(midi - 73), NoteModifier.NORMAL);
        return null;
    }

    static String name(int midi) {
        String[] names = {"C", "Cis/Des", "D", "Dis/Es", "E", "F", "Fis/Ges", "G", "Gis/As", "A", "Ais/B", "H"};
        return names[Math.floorMod(midi, 12)] + (Math.floorDiv(midi, 12) - 1);
    }
}
