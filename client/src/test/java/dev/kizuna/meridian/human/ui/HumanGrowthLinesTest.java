package dev.kizuna.meridian.human.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonParser;
import com.google.protobuf.Any;
import dev.kizuna.meridian.human.protocol.pb.HumanGrowthMessages.BodyGrowth;
import dev.kizuna.meridian.human.protocol.pb.HumanGrowthMessages.GrowthEntry;
import dev.kizuna.meridian.human.protocol.pb.HumanGrowthMessages.GrowthSource;
import dev.kizuna.meridian.human.protocol.pb.HumanGrowthMessages.GrowthTarget;
import dev.kizuna.meridian.human.protocol.pb.HumanGrowthMessages.MuscleGrowth;
import dev.kizuna.meridian.human.protocol.pb.HumanGrowthMessages.MuscleStat;
import dev.kizuna.meridian.human.protocol.pb.HumanGrowthMessages.OrganGrowth;
import dev.kizuna.meridian.human.protocol.pb.HumanGrowthMessages.OrganStat;
import dev.kizuna.meridian.protocol.pb.BodyMessages.BodySnapshot;
import dev.kizuna.meridian.protocol.pb.BodyMessages.BodyStructure;
import dev.kizuna.meridian.protocol.pb.BodyMessages.OrganDefinition;
import dev.kizuna.meridian.protocol.pb.BodyMessages.PartDefinition;
import dev.kizuna.meridian.protocol.pb.BodyMessages.TissueDefinition;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.Test;

/** 新版体表窗口的成长行：没账不写；有账按类各一行、从大到小；没长成的负荷另起一行；用到的键两种语言都有。 */
public class HumanGrowthLinesTest {
    @Test
    public void noLedgerNoLines() {
        assertEquals(List.of(), HumanGrowthLines.of(BodySnapshot.getDefaultInstance()));
        assertEquals(List.of(), HumanGrowthLines.of(body(BodyGrowth.getDefaultInstance())));
    }

    @Test
    public void eachKindGetsOneLineAndPendingAddsOne() {
        var growth = BodyGrowth.newBuilder()
                .addEntries(entry(muscle("left_rectus_femoris", MuscleStat.MUSCLE_STRENGTH), 0.03, 0))
                .addEntries(entry(muscle("left_biceps_brachii", MuscleStat.MUSCLE_BURST), 0.01, 100))
                .addEntries(entry(GrowthTarget.newBuilder().setOrgan(OrganGrowth.newBuilder().setOrganId("heart")
                        .setStat(OrganStat.ORGAN_RECOVERY)).build(), 0.02, 0))
                .addEntries(entry(GrowthTarget.newBuilder().setPartHp("left_thigh").build(), 0.5, 0))
                .addEntries(entry(GrowthTarget.newBuilder().setPartHardness("left_hand").build(), 1.2, 0))
                .addEntries(entry(GrowthTarget.newBuilder().setPartHardness("right_hand").build(), 0.0001, 0))
                .build();
        var lines = HumanGrowthLines.of(body(growth));
        assertEquals(List.of(HumanGrowthLines.MUSCLE, HumanGrowthLines.ORGAN, HumanGrowthLines.PART_HP,
                HumanGrowthLines.HARDNESS, HumanGrowthLines.PENDING), lines.stream().map(HumanGrowthLinesTest::key).toList());
        // 测试里没有语言表，可翻译部分显示成键名；数字、部位名和器官名是字面量，看列表参数。
        String muscles = list(lines.get(0));
        assertTrue(muscles, muscles.contains("+3.0%") && muscles.indexOf("+3.0%") < muscles.indexOf("+1.0%"));
        assertTrue(list(lines.get(1)), list(lines.get(1)).contains("心脏"));
        assertTrue(list(lines.get(3)), list(lines.get(3)).contains("左手 +1.2") && !list(lines.get(3)).contains("右手"));
    }

    @Test
    public void smallGrowthShowsTwoDecimalsAndLargeOne() {
        // 练一回长的那一点也要写得出来，不能是 +0.0：不到 0.1 三位小数，不到 1 两位，1 以上一位。
        assertEquals("+0.14%", HumanGrowthLines.percent(0.00144));
        assertEquals("+3.0%", HumanGrowthLines.percent(0.03));
        assertEquals("0.004", HumanGrowthLines.points(0.004));
        assertEquals("0.50", HumanGrowthLines.points(0.5));
        assertEquals("1.2", HumanGrowthLines.points(1.23));
    }

    @Test
    public void cardsGoPerPartWithSourcesInTheHover() {
        // 每个练出了上限或硬度的部位一张卡，按合计从大到小；太小的不出卡；只练了没长成的也出卡；悬浮按来源分行。
        var growth = BodyGrowth.newBuilder()
                .addEntries(entry(GrowthTarget.newBuilder().setPartHp("left_thigh").build(), 0.05, 0))
                .addEntries(entry(GrowthTarget.newBuilder().setPartHp("left_thigh").build(), 0.02, 0).toBuilder()
                        .setSource(GrowthSource.GROWTH_SOURCE_PILL).setSourceId("test:pill").build())
                .addEntries(entry(GrowthTarget.newBuilder().setPartHardness("left_hand").build(), 1.2, 0))
                .addEntries(entry(GrowthTarget.newBuilder().setPartHardness("right_hand").build(), 0.0001, 0))
                .addEntries(entry(GrowthTarget.newBuilder().setPartHp("right_thigh").build(), 0, 2500))
                .addEntries(entry(muscle("left_rectus_femoris", MuscleStat.MUSCLE_STRENGTH), 0.03, 0))
                .build();
        var cards = HumanGrowthLines.cards(body(growth));
        assertEquals(List.of("左手", "左大腿", "右大腿"), cards.stream()
                .map(card -> ((Component) ((TranslatableContents) card.getContents()).getArgs()[0]).getString())
                .toList());
        var thighHover = hoverKeys(cards.get(1));
        assertTrue(thighHover.toString(), thighHover.contains(HumanGrowthLines.SOURCE + "training")
                && thighHover.contains(HumanGrowthLines.SOURCE + "pill"));
        assertTrue(hoverKeys(cards.get(2)).contains(HumanGrowthLines.PENDING));
        assertEquals(List.of(), HumanGrowthLines.cards(BodySnapshot.getDefaultInstance()));
    }

    @Test
    public void equalPartsMergeIntoOneCardAndSplitInTheHover() {
        // 蹲马步练出来的四处腿一样多：合成「两腿」一张卡，悬浮里按部位分开；摘要行同样合成一处。
        var growth = BodyGrowth.newBuilder();
        for (String part : List.of("left_thigh", "right_thigh", "left_lower_leg", "right_lower_leg")) {
            growth.addEntries(entry(GrowthTarget.newBuilder().setPartHp(part).build(), 0.25, 0));
        }
        growth.addEntries(entry(GrowthTarget.newBuilder().setPartHardness("left_hand").build(), 0.25, 0));
        var body = body(growth.build());
        var cards = HumanGrowthLines.cards(body);
        assertEquals(2, cards.size());
        var legs = (Component) ((TranslatableContents) cards.get(0).getContents()).getArgs()[0];
        assertEquals(HumanGrowthLines.REGION + "both_leg", ((TranslatableContents) legs.getContents()).getKey());
        assertEquals(4, hoverKeys(cards.get(0)).stream().filter(HumanGrowthLines.CARD_PART::equals).count());
        assertEquals("左手", ((Component) ((TranslatableContents) cards.get(1).getContents()).getArgs()[0]).getString());
        assertTrue(hoverKeys(cards.get(1)).stream().noneMatch(HumanGrowthLines.CARD_PART::equals));
        var hpLine = HumanGrowthLines.of(body).stream()
                .filter(line -> key(line).equals(HumanGrowthLines.PART_HP)).findFirst().orElseThrow();
        assertTrue(list(hpLine), list(hpLine).endsWith(" +0.25") && !list(hpLine).contains("、"));
    }

    @Test
    public void regionNamesLimbsBySideAndCountsTheRest() {
        // 同一侧的臂写「左臂」；不同肢体两处写两个名字；三处以上写「N 处」。
        var body = body(BodyGrowth.getDefaultInstance());
        assertEquals(HumanGrowthLines.REGION + "left_arm", ((TranslatableContents) HumanGrowthLines.region(body,
                List.of("left_forearm", "left_hand")).getContents()).getKey());
        assertEquals("左大腿、左手", HumanGrowthLines.region(body, List.of("left_thigh", "left_hand")).getString()
                .replace(HumanGrowthLines.SEPARATOR, "、"));
        assertEquals(HumanGrowthLines.REGION_COUNT, ((TranslatableContents) HumanGrowthLines.region(body,
                List.of("left_thigh", "left_hand", "chest")).getContents()).getKey());
    }

    @Test
    public void everyKeyExistsInBothLanguages() throws Exception {
        // 代码里拼出来的键（分组、肌肉项、器官项）两种语言都要有，不然界面露出键名。
        var keys = new HashSet<>(Set.of(HumanGrowthLines.MUSCLE, HumanGrowthLines.ORGAN, HumanGrowthLines.PART_HP,
                HumanGrowthLines.HARDNESS, HumanGrowthLines.PENDING, HumanGrowthLines.SEPARATOR, HumanGrowthLines.MORE,
                HumanGrowthLines.CARD, HumanGrowthLines.CARD_HP, HumanGrowthLines.CARD_HARDNESS,
                HumanGrowthLines.CARD_PENDING, HumanGrowthLines.CARD_MORE, HumanGrowthLines.CARD_PART,
                HumanGrowthLines.REGION_COUNT));
        for (String side : new String[] {"both", "left", "right"}) {
            for (String limb : new String[] {"arm", "leg"}) {
                keys.add(HumanGrowthLines.REGION + side + "_" + limb);
            }
        }
        for (GrowthSource source : GrowthSource.values()) {
            if (source != GrowthSource.GROWTH_SOURCE_UNSPECIFIED && source != GrowthSource.UNRECOGNIZED) {
                keys.add(HumanGrowthLines.SOURCE + source.name().substring("GROWTH_SOURCE_".length()).toLowerCase());
            }
        }
        for (String group : new String[] {"arms", "legs", "other"}) {
            keys.add(HumanGrowthLines.PREFIX + "group." + group);
        }
        for (MuscleStat stat : MuscleStat.values()) {
            if (stat != MuscleStat.MUSCLE_STAT_UNSPECIFIED && stat != MuscleStat.UNRECOGNIZED) {
                keys.add(HumanGrowthLines.PREFIX + "stat." + stat.name().substring(7).toLowerCase());
            }
        }
        for (OrganStat stat : OrganStat.values()) {
            if (stat != OrganStat.ORGAN_STAT_UNSPECIFIED && stat != OrganStat.UNRECOGNIZED) {
                keys.add(HumanGrowthLines.PREFIX + "organ_stat." + stat.name().substring(6).toLowerCase());
            }
        }
        for (String locale : new String[] {"zh_cn", "en_us"}) {
            try (var in = getClass().getResourceAsStream("/assets/meridian_human_ui/lang/" + locale + ".json")) {
                var lang = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                for (String key : keys) {
                    assertTrue(locale + " 缺 " + key, lang.has(key));
                }
            }
        }
    }

    private static String list(Component line) {
        return ((Component) ((TranslatableContents) line.getContents()).getArgs()[0]).getString();
    }

    private static List<String> hoverKeys(Component card) {
        // 悬浮里所有可翻译片段的键名（测试里没有语言表，只看键）。
        var hover = (net.minecraft.network.chat.HoverEvent.ShowText) card.getStyle().getHoverEvent();
        var keys = new java.util.ArrayList<String>();
        collect(hover.value(), keys);
        return keys;
    }

    private static void collect(Component component, List<String> keys) {
        if (component.getContents() instanceof TranslatableContents translated) {
            keys.add(translated.getKey());
        }
        component.getSiblings().forEach(sibling -> collect(sibling, keys));
    }

    private static String key(Component line) {
        return ((TranslatableContents) line.getContents()).getKey();
    }

    private static GrowthTarget muscle(String tissue, MuscleStat stat) {
        return GrowthTarget.newBuilder().setMuscle(MuscleGrowth.newBuilder().setTissueId(tissue).setStat(stat)).build();
    }

    private static GrowthEntry entry(GrowthTarget target, double amount, double pending) {
        return GrowthEntry.newBuilder().setTarget(target).setSource(GrowthSource.GROWTH_SOURCE_TRAINING)
                .setSourceId("test:drill").setAmount(amount).setPendingLoad(pending).build();
    }

    private static BodySnapshot body(BodyGrowth growth) {
        // 只放成长行要查的名字和标签。
        var structure = BodyStructure.newBuilder()
                .addParts(PartDefinition.newBuilder().setId("left_thigh").setDisplayName("左大腿"))
                .addParts(PartDefinition.newBuilder().setId("right_thigh").setDisplayName("右大腿"))
                .addParts(PartDefinition.newBuilder().setId("left_hand").setDisplayName("左手"))
                .addParts(PartDefinition.newBuilder().setId("right_hand").setDisplayName("右手"))
                .addOrgans(OrganDefinition.newBuilder().setId("heart").setDisplayName("心脏"))
                .addTissues(TissueDefinition.newBuilder().setId("left_rectus_femoris").addTags("human:leg_muscle"))
                .addTissues(TissueDefinition.newBuilder().setId("left_biceps_brachii").addTags("human:arm_muscle"));
        return BodySnapshot.newBuilder().setStructure(structure)
                .putAddonProgress(HumanGrowthLines.KEY, Any.pack(growth)).build();
    }
}
