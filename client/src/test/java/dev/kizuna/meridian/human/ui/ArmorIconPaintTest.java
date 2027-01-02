package dev.kizuna.meridian.human.ui;

import dev.kizuna.meridian.human.ui.ArmorIconPaint.Look;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.OptionalDouble;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/** 护甲图标怎么画、随时间怎么变：用仓里真正的图和类别清单，盯读法（哪类甲哪张画、几道裂纹、描边什么颜色、过渡走到哪）。 */
public class ArmorIconPaintTest {
    private static final int WHITE = 0xFFFFFFFF;
    private static final double EXACT = 1e-9;

    @Test
    public void everyListedLookShipsPictureAndCracksForItsSlots() throws IOException {
        // 清单里每类甲登记的每一处都有画和裂纹图；没穿的五处都有画；同一类甲五处互不相同。
        ArmorLooks looks = looks();
        for (ArmorSlot slot : ArmorSlot.values()) {
            ArmorArt bare = art(ArmorReading.BARE, slot);
            assertTrue(Arrays.stream(bare.cracks()).allMatch(value -> value == 0));
        }
        for (var entry : looks.slots().entrySet()) {
            for (ArmorSlot slot : entry.getValue()) {
                ArmorArt worn = art(entry.getKey(), slot);
                assertTrue(entry.getKey() + "/" + slot.id + " 没有裂纹",
                        Arrays.stream(worn.cracks()).anyMatch(value -> value > 0));
                assertTrue(entry.getKey() + "/" + slot.id + " 的裂纹档数越界",
                        Arrays.stream(worn.cracks()).allMatch(value -> value == 0
                                || value >= 2 && value <= ArmorStage.LAST));
                assertFalse(entry.getKey() + "/" + slot.id + " 和没穿的是同一张",
                        Arrays.equals(worn.picture().argb(), art(ArmorReading.BARE, slot).picture().argb()));
            }
        }
        ArmorSlot[] slots = ArmorSlot.values();
        for (int first = 0; first < slots.length; first++) {
            for (int second = first + 1; second < slots.length; second++) {
                assertFalse(Arrays.equals(art("iron", slots[first]).picture().argb(),
                        art("iron", slots[second]).picture().argb()));
            }
        }
    }

    @Test
    public void itemsMapToTheirLookAndUnlistedArmourDrawsUnlisted() throws IOException {
        // 战装和铁臂甲是铁甲，缝铁麻布衬是缝铁布甲；没登记的甲、类别没有那一处的画，都直接报错。
        ArmorLooks looks = looks();
        assertEquals("iron", looks.lookOf("bs3d_gear:war_suit", ArmorSlot.FEET));
        assertEquals("iron", looks.lookOf("bs3d_gear:tie_bi_jia", ArmorSlot.ARMS));
        assertEquals("sewn_iron", looks.lookOf("bs3d_gear:feng_tie_ma_bu_chen", ArmorSlot.BODY));
        assertEquals("ghost", looks.lookOf("bs3d_gear:xing_tu_tie_jing", ArmorSlot.FEET));
        assertEquals("forge", looks.lookOf("bs3d_gear:bai_hu_xin_pi", ArmorSlot.BODY));
        assertEquals("wolf", looks.lookOf("bs3d_gear:hu_xi_pi_ku", ArmorSlot.LEGS));
        assertEquals(ArmorReading.UNLISTED, looks.lookOf("bs3d_gear:not_listed", ArmorSlot.HEAD));
        assertThrows(IllegalStateException.class, () -> looks.lookOf("bs3d_gear:feng_tie_ma_bu_chen", ArmorSlot.HEAD));
        assertThrows(IllegalArgumentException.class, () -> ArmorLooks.parse(new StringReader(
                "{\"looks\":{\"a\":{\"items\":[\"x:y\"],\"slots\":[\"head\"]},"
                        + "\"b\":{\"items\":[\"x:y\"],\"slots\":[\"head\"]}}}")));
        assertThrows(IllegalArgumentException.class, () -> ArmorLooks.parse(new StringReader(
                "{\"looks\":{\"a\":{\"items\":[\"x:y\"],\"slots\":[\"shoulder\"]}}}")));
        assertThrows(IllegalArgumentException.class, () -> ArmorLooks.parse(new StringReader(
                "{\"looks\":{\"bare\":{\"items\":[\"x:y\"],\"slots\":[\"head\"]}}}")));
    }

    @Test
    public void clothesShowOnlyWithoutArmorAndCopperMarksWhatElseIsWorn() throws IOException {
        // 没套甲画衣裳，铜边只算衣裳以外的零件；套了甲画甲，里面的衣裳算零件；没登记的零件不换画。
        ArmorLooks looks = looks();
        assertTrue(looks.lists("bs3d_gear:ye_xing_yi"));
        assertFalse(looks.lists("bs3d_gear:pi_feng_xuan"));
        OptionalDouble half = OptionalDouble.of(0.5);
        assertEquals(new ArmorReading("night", false, half), GearArmorSource.reading(null, "night", 3, 3, half));
        assertEquals(new ArmorReading("night", true, half), GearArmorSource.reading(null, "night", 3, 3.5, half));
        assertEquals(new ArmorReading("mail", true, half), GearArmorSource.reading("mail", "night", 3, 3, half));
        assertEquals(new ArmorReading(ArmorReading.BARE, true, OptionalDouble.empty()),
                GearArmorSource.reading(null, null, 0, 1, half));
    }

    @Test
    public void differentLooksNeverShareAPicture() throws IOException {
        // 每类每处各画各的，不许两类用同一张。
        Set<String> seen = new HashSet<>();
        for (var entry : looks().slots().entrySet()) {
            for (ArmorSlot slot : entry.getValue()) {
                assertTrue(entry.getKey() + "/" + slot.id + " 和别的画重了",
                        seen.add(Arrays.toString(art(entry.getKey(), slot).picture().argb())));
            }
        }
    }

    @Test
    public void durabilityFallsIntoFiveStagesOfTwoTenthsEach() {
        // 一档完好到五档满布将碎；没有耐久的甲、没穿，都算完好。
        assertEquals(1, ArmorStage.of(1));
        assertEquals(1, ArmorStage.of(0.8));
        assertEquals(2, ArmorStage.of(0.79));
        assertEquals(3, ArmorStage.of(0.4));
        assertEquals(4, ArmorStage.of(0.2));
        assertEquals(5, ArmorStage.of(0.19));
        assertEquals(5, ArmorStage.of(0));
        assertEquals(1, new ArmorReading("iron", false, OptionalDouble.empty()).stage());
        assertEquals(1, ArmorReading.NOTHING.stage());
        assertThrows(IllegalArgumentException.class, () -> new ArmorReading("iron", false, OptionalDouble.of(1.2)));
        assertThrows(IllegalArgumentException.class, () -> new ArmorReading("", false, OptionalDouble.empty()));
    }

    @Test
    public void eachStageDarkensExactlyTheCracksUpToIt() throws IOException {
        // 第几档就压暗起裂档不超过它的那些格，压到原色的 0.18；别的格、描边照原图。
        ArmorArt art = art("iron", ArmorSlot.BODY);
        for (int stage = ArmorStage.FIRST; stage <= ArmorStage.LAST; stage++) {
            int[] painted = ArmorIconPaint.paint(art, art, settled(stage, 0, false));
            for (int index = 0; index < painted.length; index++) {
                if (!art.picture().mask()[index]) {
                    assertEquals(0, painted[index]);
                    continue;
                }
                int crack = art.cracks()[index];
                int source = art.picture().argb()[index];
                if (crack != 0 && crack <= stage) {
                    assertTrue("第 " + stage + " 档该裂的格没压暗", light(painted[index]) <= light(source) * 0.2 + 1);
                } else if (!art.picture().rim()[index] || stage < ArmorStage.LAST) {
                    assertEquals(Integer.toHexString(source | 0xFF000000), Integer.toHexString(painted[index]));
                }
            }
        }
        int[] whole = ArmorIconPaint.paint(art, art, settled(1, 0, false));
        int[] cracked = ArmorIconPaint.paint(art, art, settled(4, 0, false));
        assertNotEquals(Arrays.toString(whole), Arrays.toString(cracked));
    }

    @Test
    public void newCracksFadeInWhileTheStageChanges() {
        // 二档到三档：三档才有的裂纹从不裂走到全裂，二档就有的一直全裂；修好时反过来褪掉。
        Look half = new Look(1, 3, 3, 2, 0.5, 0, false, 0, false, false);
        assertEquals(1, ArmorIconPaint.crack(2, half), EXACT);
        assertEquals(0.5, ArmorIconPaint.crack(3, half), EXACT);
        assertEquals(0, ArmorIconPaint.crack(4, half), EXACT);
        Look mending = new Look(1, 2, 2, 3, 0.25, 0, false, 0, false, false);
        assertEquals(0.75, ArmorIconPaint.crack(3, mending), EXACT);
    }

    @Test
    public void wearingWipesTheNewPictureDownFromTheTop() throws IOException {
        // 抹到一半：上半截已经是铁甲，下半截还是布衣；抹完整枚都是铁甲。
        ArmorArt bare = art(ArmorReading.BARE, ArmorSlot.LEGS);
        ArmorArt iron = art("iron", ArmorSlot.LEGS);
        int[] half = ArmorIconPaint.paint(bare, iron, new Look(0.5, 1, 1, 1, 1, 0, false, 0, false, false));
        int[] done = ArmorIconPaint.paint(bare, iron, settled(1, 0, false));
        int[] start = ArmorIconPaint.paint(bare, iron, new Look(0, 1, 1, 1, 1, 0, false, 0, false, false));
        int[] undressed = ArmorIconPaint.paint(bare, bare, settled(1, 0, false));
        int size = VitalIconPaint.SIZE;
        for (int index = 0; index < 4 * size; index++) {
            assertEquals(done[index], half[index]);
        }
        for (int index = 12 * size; index < half.length; index++) {
            assertEquals(undressed[index], half[index]);
        }
        assertArrayEquals(undressed, start);
    }

    @Test
    public void rimTurnsCopperForPiecesRedOnTheLastStageAndWhiteOnABlock() throws IOException {
        // 零件：描边染铜（偏红偏暖）；第五档：描边是伤色红到白之间闪；挡下一击：描边纯白。里面不动。
        ArmorArt art = art("iron", ArmorSlot.HEAD);
        int[] copper = ArmorIconPaint.paint(art, art, settled(1, 1, false));
        int[] plain = ArmorIconPaint.paint(art, art, settled(1, 0, false));
        int[] red = ArmorIconPaint.paint(art, art, new Look(1, 5, 5, 5, 1, 0, true, 0, false, false));
        int[] block = ArmorIconPaint.paint(art, art, new Look(1, 1, 1, 1, 1, 1, false, 0, true, false));
        for (int index = 0; index < plain.length; index++) {
            if (!art.picture().rim()[index]) {
                assertEquals(plain[index], copper[index]);
                continue;
            }
            assertTrue("铜边不够暖", (copper[index] >> 16 & 0xFF) > (copper[index] & 0xFF) + 20);
            assertEquals(Integer.toHexString(HumanWound.SEVERE.mark | 0xFF000000), Integer.toHexString(red[index]));
            assertEquals(WHITE, block[index]);
        }
    }

    @Test
    public void breakingFlashesTheWholeIconWhite() throws IOException {
        ArmorArt iron = art("iron", ArmorSlot.FEET);
        ArmorArt bare = art(ArmorReading.BARE, ArmorSlot.FEET);
        int[] flash = ArmorIconPaint.paint(iron, bare, new Look(0, 5, 1, 1, 1, 0, false, 0, false, true));
        for (int index = 0; index < flash.length; index++) {
            if (iron.picture().mask()[index] || bare.picture().mask()[index]) {
                assertEquals(WHITE, flash[index]);
            }
        }
    }

    @Test
    public void gaugeRunsEachTransitionOnceAndSettles() {
        // 穿上：从布衣抹到铁甲；同一件掉耐久：闪一下；换档：裂纹渐显；加零件：铜边渐显；第五档一直闪；磨碎脱下：闪白。
        ArmorGauge gauge = new ArmorGauge(ArmorReading.NOTHING, 0);
        assertEquals(1, gauge.wipe(), EXACT);
        gauge.set(1, reading(1, false));
        assertEquals(ArmorReading.BARE, gauge.fromLook());
        assertEquals(0, gauge.wipe(), EXACT);
        gauge.tick(1 + ArmorGauge.WIPE_TIME / 2);
        assertEquals(0.5, gauge.wipe(), 1e-6);
        gauge.tick(2);
        assertEquals(1, gauge.wipe(), EXACT);
        assertFalse(gauge.blocking());

        gauge.set(3, reading(0.7, false));
        assertTrue(gauge.blocking());
        assertEquals(1, gauge.previousStage());
        assertEquals(0, gauge.cracking(), EXACT);
        gauge.tick(3 + ArmorGauge.CRACK_TIME);
        assertEquals(1, gauge.cracking(), EXACT);
        assertFalse(gauge.blocking());

        gauge.set(4, reading(0.7, true));
        assertEquals(0, gauge.copper(), EXACT);
        gauge.tick(4 + ArmorGauge.COPPER_TIME);
        assertEquals(1, gauge.copper(), EXACT);
        assertFalse(gauge.critical());

        gauge.set(5, reading(0.1, true));
        assertTrue(gauge.critical());
        gauge.set(6, ArmorReading.NOTHING);
        assertTrue(gauge.breaking());
        assertEquals("iron", gauge.fromLook());
        assertEquals(5, gauge.fromStage());
        assertFalse(gauge.critical());
        gauge.tick(6 + ArmorGauge.BREAK_TIME);
        assertFalse(gauge.breaking());
    }

    @Test
    public void takingOffWholeArmourDoesNotFlashAsBroken() {
        // 好好的甲脱下来只抹回布衣，不闪碎。
        ArmorGauge gauge = new ArmorGauge(reading(0.9, false), 0);
        gauge.set(1, ArmorReading.NOTHING);
        assertFalse(gauge.breaking());
        assertEquals(0, gauge.wipe(), EXACT);
    }

    @Test
    public void reducedMotionLandsEveryTransitionAndKeepsTheLastStageRed() {
        ArmorGauge gauge = new ArmorGauge(ArmorReading.NOTHING, 0);
        gauge.set(1, reading(0.1, true));
        Look still = Look.of(gauge, true);
        assertEquals(1, still.wipe(), EXACT);
        assertEquals(1, still.copper(), EXACT);
        assertTrue(still.critical());
        assertEquals(0, still.pulse(), EXACT);
        assertFalse(still.blocking());
    }

    private static Look settled(int stage, double copper, boolean critical) {
        return new Look(1, stage, stage, stage, 1, copper, critical, 0, false, false);
    }

    private static ArmorReading reading(double durability, boolean pieces) {
        return new ArmorReading("iron", pieces, OptionalDouble.of(durability));
    }

    private static ArmorLooks looks() throws IOException {
        try (var input = ArmorIconPaintTest.class.getResourceAsStream("/assets/meridian_human_ui/" + ArmorLooks.PATH)) {
            return ArmorLooks.parse(new InputStreamReader(input, StandardCharsets.UTF_8));
        }
    }

    private static ArmorArt art(String look, ArmorSlot slot) throws IOException {
        // 和游戏里读同一个资源路径。
        String base = "/assets/meridian_human_ui/textures/gui/armor/" + look + "/" + slot.id;
        return ArmorArt.of(pixels(base + ".png"), ArmorReading.BARE.equals(look) ? null : pixels(base + "_cracks.png"));
    }

    private static int[] pixels(String path) throws IOException {
        try (var input = ArmorIconPaintTest.class.getResourceAsStream(path)) {
            assertTrue("缺图 " + path, input != null);
            var image = ImageIO.read(input);
            assertEquals(VitalIconPaint.SIZE, image.getWidth());
            assertEquals(VitalIconPaint.SIZE, image.getHeight());
            return image.getRGB(0, 0, VitalIconPaint.SIZE, VitalIconPaint.SIZE, null, 0, VitalIconPaint.SIZE);
        }
    }

    private static double light(int pixel) {
        return (pixel >> 16 & 0xFF) * 0.299 + (pixel >> 8 & 0xFF) * 0.587 + (pixel & 0xFF) * 0.114;
    }

    @Test
    public void unlistedArmourIsTheBareFigureGreyedKeepingItsShape() {
        int[] bare = {0x00000000, 0xFFC08060, 0x80FFFFFF};
        int[] grey = ArmorArt.greyed(bare);
        assertEquals(0x00000000, grey[0]);
        int value = grey[1] & 0xFF;
        assertEquals(0xFF000000 | value << 16 | value << 8 | value, grey[1]);
        assertEquals(0x80, grey[2] >>> 24);
        assertEquals(true, value < 0x80);
    }
}
