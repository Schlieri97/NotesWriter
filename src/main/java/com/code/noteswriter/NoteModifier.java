package com.code.noteswriter;

public enum NoteModifier {
    NORMAL,
    OKTAV,
    LANG,
    KURZ,
    FESTE,
    OKTAV_LANG,
    OKTAV_KURZ,
    OKTAV_FESTE;

    boolean isOctave() {
        return this != withoutOctave();
    }

    NoteModifier withoutOctave() {
        return switch (this) {
            case OKTAV -> NORMAL;
            case OKTAV_LANG -> LANG;
            case OKTAV_KURZ -> KURZ;
            case OKTAV_FESTE -> FESTE;
            default -> this;
        };
    }

    NoteModifier withOctave() {
        return switch (this) {
            case NORMAL -> OKTAV;
            case LANG -> OKTAV_LANG;
            case KURZ -> OKTAV_KURZ;
            case FESTE -> OKTAV_FESTE;
            default -> this;
        };
    }
}
