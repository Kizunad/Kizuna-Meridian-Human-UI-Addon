package dev.kizuna.meridian.human.ui;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** 红心只画死线以上的部分：两成对零颗，六成对五颗，十成对十颗，中间线性。 */
public class VitalHeartsTest {
    private static final float MAXIMUM = 20;

    @Test
    public void mapsTheDeathLineToNoHeartsAndFullHealthToTen() {
        // 用户定的三个对照点；半颗数是原版画红心用的单位。
        assertEquals(0, VitalHearts.halves(0.2));
        assertEquals(10, VitalHearts.halves(0.6));
        assertEquals(20, VitalHearts.halves(1.0));
        assertEquals(0f, VitalHearts.shown(4, MAXIMUM), 0);
        assertEquals(10f, VitalHearts.shown(12, MAXIMUM), 0);
        assertEquals(20f, VitalHearts.shown(20, MAXIMUM), 0);
    }

    @Test
    public void belowTheLineShowsNothingAndJustAboveKeepsHalfAHeart() {
        // 复活回到一成在死线以下：一颗不剩。刚过线还活着：至少留半颗，不能人活着红心先空。
        assertEquals(0, VitalHearts.halves(0.1));
        assertEquals(0, VitalHearts.halves(0));
        assertEquals(1, VitalHearts.halves(0.2001));
        assertEquals(1, VitalHearts.halves(0.24));
        assertEquals(2, VitalHearts.halves(0.2401));
        assertEquals(19, VitalHearts.halves(0.96));
        assertEquals(20, VitalHearts.halves(0.9601));
    }

    @Test
    public void followsTheHealthMaximumInsteadOfAssumingTwenty() {
        // 血量上限被别的东西改成四十点时，原版画二十颗红心：换算跟着上限走，六成还是一半。
        assertEquals(20f, VitalHearts.shown(24, 40), 0);
        assertEquals(0f, VitalHearts.shown(8, 40), 0);
        assertEquals(3f, VitalHearts.shown(3, 0), 0);
    }

    @Test
    public void singlePrecisionHealthOnTheLineStillCountsAsOnTheLine() {
        // 服务端把两成折成原版血量时是单精度乘法，读数可能比线高出一丁点；这不该多画半颗。
        float onTheLine = MAXIMUM * 0.2f;
        assertEquals(0f, VitalHearts.shown(Math.nextUp(onTheLine), MAXIMUM), 0);
    }
}
