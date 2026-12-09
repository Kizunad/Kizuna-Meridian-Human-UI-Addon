package dev.kizuna.meridian.human.ui;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** 要害图标的动效状态：掉血留白再退、回血慢慢走并发亮、挨打闪白和抖动。 */
public class VitalGaugeTest {
    private static final double EXACT = 1e-9;

    @Test
    public void lossSnapsTheValueAndLeavesAGhostThatHoldsThenFalls() {
        // 掉血时数值立刻到位；掉的那截先停一会儿，再匀速退到新数值为止。
        var gauge = new VitalGauge(1.0, 0);
        gauge.set(1.0, 0.5);
        gauge.tick(1.0);
        assertEquals(0.5, gauge.shown(), EXACT);
        assertEquals(1.0, gauge.ghost(), EXACT);
        gauge.tick(1.0 + VitalGauge.GHOST_HOLD - 0.01);
        assertEquals(1.0, gauge.ghost(), EXACT);
        gauge.tick(1.0 + VitalGauge.GHOST_HOLD + 0.1);
        assertEquals(1.0 - VitalGauge.GHOST_FALL * 0.11, gauge.ghost(), 1e-6);
        gauge.tick(5.0);
        assertEquals(0.5, gauge.ghost(), EXACT);
    }

    @Test
    public void lossFlashesAndShakesBrieflyThenSettles() {
        // 挨打那一下闪白、走几步小位移，过后回到原位，不留残余。
        var gauge = new VitalGauge(1.0, 0);
        gauge.set(2.0, 0.7);
        gauge.tick(2.0);
        assertTrue(gauge.flash());
        assertArrayEquals(new int[] {-1, 0}, gauge.offset());
        gauge.tick(2.0 + VitalGauge.FLASH_TIME + 0.01);
        assertFalse(gauge.flash());
        gauge.tick(2.0 + VitalGauge.SHAKE_TIME + 0.01);
        assertArrayEquals(new int[] {0, 0}, gauge.offset());
    }

    @Test
    public void healingEasesUpAndGlowsWithoutFlashing() {
        // 回血时屏幕上的数值在一小段时间里走上去，走过的那截发亮，亮完归零；回血不闪白。
        var gauge = new VitalGauge(0.3, 0);
        gauge.set(1.0, 0.8);
        gauge.tick(1.0);
        assertEquals(0.3, gauge.shown(), EXACT);
        assertFalse(gauge.flash());
        gauge.tick(1.0 + VitalGauge.HEAL_TIME / 2);
        assertEquals(0.3 + 0.5 * 0.75, gauge.shown(), 1e-6);
        assertEquals(0.3, gauge.glowFrom(), EXACT);
        assertEquals(1.0, gauge.glow(), EXACT);
        gauge.tick(1.0 + VitalGauge.HEAL_TIME);
        assertEquals(0.8, gauge.shown(), EXACT);
        gauge.tick(1.0 + VitalGauge.HEAL_TIME + VitalGauge.GLOW_TIME + 0.01);
        assertEquals(0, gauge.glow(), EXACT);
    }

    @Test
    public void aFreshGaugeStartsSettledAtItsValue() {
        // 复活换了一副读数：新建的状态直接落在数值上，没有留白、发亮、闪白。
        var gauge = new VitalGauge(0.1, 7.0);
        gauge.tick(7.0);
        assertEquals(0.1, gauge.shown(), EXACT);
        assertEquals(0.1, gauge.ghost(), EXACT);
        assertEquals(0, gauge.glow(), EXACT);
        assertFalse(gauge.flash());
        assertArrayEquals(new int[] {0, 0}, gauge.offset());
    }
}
