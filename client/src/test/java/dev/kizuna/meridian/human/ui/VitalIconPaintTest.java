package dev.kizuna.meridian.human.ui;

import dev.kizuna.meridian.human.ui.VitalIconPaint.Art;
import dev.kizuna.meridian.human.ui.VitalIconPaint.Look;
import dev.kizuna.meridian.human.ui.VitalIconPaint.Style;
import java.io.IOException;
import java.util.Arrays;
import javax.imageio.ImageIO;
import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/** 要害图标按伤势怎么画：用仓里真正的八张原图，盯读法（哪里暗、描边什么颜色），不盯逐格的数值。 */
public class VitalIconPaintTest {
    private static final String[] SETS = {"flesh", "jade"};
    private static final int WHITE = 0xFFFFFFFF;
    private static final int DEAD_RIM = 0xFF7A1212;

    @Test
    public void bothSetsShipFourSixteenPixelIconsThatDifferFromEachOther() throws IOException {
        // 两套各四张、互不相同；每张都有里面的格子可以走裂纹。
        for (VitalSigns.Spot spot : VitalSigns.Spot.values()) {
            Art flesh = art("flesh", spot);
            Art jade = art("jade", spot);
            assertFalse(Arrays.equals(flesh.argb(), jade.argb()));
            assertTrue(flesh.cracks().length >= 6);
            assertTrue(jade.cracks().length >= 6);
        }
        assertFalse(Arrays.equals(art("flesh", VitalSigns.Spot.HEAD).argb(),
                art("flesh", VitalSigns.Spot.NECK).argb()));
    }

    @Test
    public void anUnhurtIconIsTheSourceArtInEveryStyle() throws IOException {
        // 没受伤时三种表示法都是原图，透明的格子保持透明。
        for (String set : SETS) {
            Art art = art(set, VitalSigns.Spot.CHEST);
            for (Style style : Style.values()) {
                int[] painted = VitalIconPaint.paint(art, style, still(1.0));
                for (int index = 0; index < painted.length; index++) {
                    int expected = art.mask()[index] ? art.argb()[index] | 0xFF000000 : 0;
                    assertEquals(expected, painted[index]);
                }
            }
        }
    }

    @Test
    public void fillDarkensTheLostTopAndKeepsTheBottom() throws IOException {
        // 剩一半：上半截比原图暗得多，下半截还亮着；描边是中等伤的颜色。
        Art art = art("flesh", VitalSigns.Spot.CHEST);
        int[] painted = VitalIconPaint.paint(art, Style.FILL, still(0.5));
        int middle = (art.firstRow() + art.lastRow() + 1) / 2;
        assertTrue(light(painted, art, art.firstRow(), middle) < light(art.argb(), art, art.firstRow(), middle) * 0.5);
        assertTrue(light(painted, art, middle, art.lastRow() + 1)
                > light(painted, art, art.firstRow(), middle) * 1.5);
        assertRim(art, painted, dim(HumanWound.MEDIUM.mark));
    }

    @Test
    public void theThreeStylesReadDifferentlyAtTheSameInjury() throws IOException {
        // 同一处同样的伤，三种表示法画出来两两不同；褪色不分上下，裂纹只动裂纹经过的格子。
        Art art = art("jade", VitalSigns.Spot.HEAD);
        int[] fill = VitalIconPaint.paint(art, Style.FILL, still(0.4));
        int[] fade = VitalIconPaint.paint(art, Style.FADE, still(0.4));
        int[] crack = VitalIconPaint.paint(art, Style.CRACK, still(0.4));
        assertFalse(Arrays.equals(fill, fade));
        assertFalse(Arrays.equals(fill, crack));
        assertFalse(Arrays.equals(fade, crack));
        int cracked = VitalIconPaint.cracked(art.cracks().length, 0.4);
        assertTrue(cracked > 0 && cracked < art.cracks().length);
        int[] lighter = VitalIconPaint.paint(art, Style.CRACK, still(0.6));
        assertTrue(VitalIconPaint.cracked(art.cracks().length, 0.6) < cracked);
        assertFalse(Arrays.equals(crack, lighter));
    }

    @Test
    public void rimColourNamesTheInjuryTierInEveryStyleAndBothSets() throws IOException {
        // 档位靠描边认：轻伤、中等、重伤三种颜色，哪套图标、哪种表示法都一样。
        for (String set : SETS) {
            Art art = art(set, VitalSigns.Spot.HEART);
            for (Style style : Style.values()) {
                assertRim(art, VitalIconPaint.paint(art, style, still(0.8)), dim(HumanWound.LIGHT.mark));
                assertRim(art, VitalIconPaint.paint(art, style, still(0.5)), dim(HumanWound.MEDIUM.mark));
                assertRim(art, VitalIconPaint.paint(art, style, still(0.25)), dim(HumanWound.SEVERE.mark));
            }
        }
    }

    @Test
    public void nearlyGonePulsesTheRimBetweenRedAndWhite() throws IOException {
        // 剩不到六分之一：描边在重伤红和白之间来回。
        Art art = art("flesh", VitalSigns.Spot.NECK);
        assertRim(art, VitalIconPaint.paint(art, Style.FILL, look(0.1, 0.1, 0)), HumanWound.SEVERE.mark);
        assertRim(art, VitalIconPaint.paint(art, Style.FILL, look(0.1, 0.1, 1)), WHITE);
    }

    @Test
    public void zeroGoesDarkWithADeadRimAndAHitFlashesWhite() throws IOException {
        // 归零：整枚熄成暗红，描边暗红，三种表示法一个样。挨打那一下整枚闪白。
        Art art = art("jade", VitalSigns.Spot.NECK);
        int[] dead = VitalIconPaint.paint(art, Style.FILL, still(0));
        assertRim(art, dead, DEAD_RIM);
        assertArrayEquals(dead, VitalIconPaint.paint(art, Style.FADE, still(0)));
        assertArrayEquals(dead, VitalIconPaint.paint(art, Style.CRACK, still(0)));
        assertTrue(light(dead, art, 0, VitalIconPaint.SIZE) < light(art.argb(), art, 0, VitalIconPaint.SIZE) * 0.4);
        int[] flash = VitalIconPaint.paint(art, Style.FADE, new Look(0.5, 0.5, 0.9, 0, 0.5, true, 0));
        for (int index = 0; index < flash.length; index++) {
            assertEquals(art.mask()[index] ? WHITE : 0, flash[index]);
        }
    }

    @Test
    public void aFreshLossShowsWhiteBeforeItSettlesInEachStyle() throws IOException {
        // 刚掉的那截：填法是掉的那几行发白，褪色是整枚泛白，裂纹是新裂的那段发白；留白退完就没有了。
        Art art = art("flesh", VitalSigns.Spot.HEAD);
        for (Style style : Style.values()) {
            int[] fresh = VitalIconPaint.paint(art, style, new Look(0.4, 0.4, 0.9, 0, 0.4, false, 0));
            int[] settled = VitalIconPaint.paint(art, style, still(0.4));
            assertNotEquals(style.id, 0, whiter(fresh, settled, art));
        }
        int[] fresh = VitalIconPaint.paint(art, Style.CRACK, new Look(0.4, 0.4, 0.9, 0, 0.4, false, 0));
        int from = VitalIconPaint.cracked(art.cracks().length, 0.9);
        int to = VitalIconPaint.cracked(art.cracks().length, 0.4);
        for (int step = from; step < to; step++) {
            assertEquals(WHITE, fresh[art.cracks()[step]]);
        }
    }

    private static Look still(double value) {
        return look(value, value, 0);
    }

    private static Look look(double value, double ghost, double pulse) {
        return new Look(value, value, ghost, 0, value, false, pulse);
    }

    private static Art art(String set, VitalSigns.Spot spot) throws IOException {
        // 和游戏里读同一个资源路径。
        String path = "/assets/meridian_human_ui/textures/gui/vitals/" + set + "/" + spot.id + ".png";
        try (var input = VitalIconPaintTest.class.getResourceAsStream(path)) {
            var image = ImageIO.read(input);
            assertEquals(VitalIconPaint.SIZE, image.getWidth());
            assertEquals(VitalIconPaint.SIZE, image.getHeight());
            int[] argb = image.getRGB(0, 0, VitalIconPaint.SIZE, VitalIconPaint.SIZE, null, 0, VitalIconPaint.SIZE);
            return VitalIconPaint.art(argb, spot.id.hashCode());
        }
    }

    private static void assertRim(Art art, int[] painted, int color) {
        for (int index = 0; index < painted.length; index++) {
            if (art.rim()[index]) {
                assertEquals(Integer.toHexString(color), Integer.toHexString(painted[index]));
            }
        }
    }

    private static int dim(int color) {
        // 伤势描边比档位本色暗一点（九成二）。
        int red = Math.round((color >> 16 & 0xFF) * 0.92f);
        int green = Math.round((color >> 8 & 0xFF) * 0.92f);
        int blue = Math.round((color & 0xFF) * 0.92f);
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }

    private static double light(int[] pixels, Art art, int fromRow, int toRow) {
        // 这几行里不算描边的格子平均有多亮。
        double sum = 0;
        int count = 0;
        for (int index = fromRow * VitalIconPaint.SIZE; index < toRow * VitalIconPaint.SIZE; index++) {
            if (art.mask()[index] && !art.rim()[index]) {
                sum += (pixels[index] >> 16 & 0xFF) * 0.299 + (pixels[index] >> 8 & 0xFF) * 0.587
                        + (pixels[index] & 0xFF) * 0.114;
                count++;
            }
        }
        return count == 0 ? 0 : sum / count;
    }

    private static int whiter(int[] fresh, int[] settled, Art art) {
        // 有几个格子在「刚掉」时比「落定」后更亮。
        int count = 0;
        for (int index = 0; index < fresh.length; index++) {
            if (art.mask()[index] && !art.rim()[index]
                    && light(fresh, art, index) > light(settled, art, index) + 1) {
                count++;
            }
        }
        return count;
    }

    private static double light(int[] pixels, Art art, int index) {
        return (pixels[index] >> 16 & 0xFF) * 0.299 + (pixels[index] >> 8 & 0xFF) * 0.587
                + (pixels[index] & 0xFF) * 0.114;
    }
}
