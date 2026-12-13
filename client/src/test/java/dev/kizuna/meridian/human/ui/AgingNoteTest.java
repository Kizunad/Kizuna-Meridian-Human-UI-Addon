package dev.kizuna.meridian.human.ui;

import org.junit.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.Assert.assertEquals;

/** 衰老的悬停说明：三档各挑自己的那一句；不是衰老就不接说明。单测里没有治疗附属的语言文件，显示的是键本身。 */
public class AgingNoteTest {
    private static final String KEY = "effect.meridian_vanilla_healing.aging.note.";

    @Test
    public void eachTierPicksItsOwnNote() {
        assertEquals(KEY + "1", AgingNote.note(Optional.of(0)).getFirst().getString());
        assertEquals(KEY + "2", AgingNote.note(Optional.of(1)).getFirst().getString());
        assertEquals(KEY + "3", AgingNote.note(Optional.of(2)).getFirst().getString());
    }

    @Test
    public void otherEffectsGetNoNote() {
        assertEquals(List.of(), AgingNote.note(Optional.empty()));
    }
}
