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
        assertTrue(list(lines.get(3)), list(lines.get(3)).contains("左手 1.2") && !list(lines.get(3)).contains("右手"));
    }

    @Test
    public void everyKeyExistsInBothLanguages() throws Exception {
        // 代码里拼出来的键（分组、肌肉项、器官项）两种语言都要有，不然界面露出键名。
        var keys = new HashSet<>(Set.of(HumanGrowthLines.MUSCLE, HumanGrowthLines.ORGAN, HumanGrowthLines.PART_HP,
                HumanGrowthLines.HARDNESS, HumanGrowthLines.PENDING, HumanGrowthLines.SEPARATOR, HumanGrowthLines.MORE));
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
                .addParts(PartDefinition.newBuilder().setId("left_hand").setDisplayName("左手"))
                .addParts(PartDefinition.newBuilder().setId("right_hand").setDisplayName("右手"))
                .addOrgans(OrganDefinition.newBuilder().setId("heart").setDisplayName("心脏"))
                .addTissues(TissueDefinition.newBuilder().setId("left_rectus_femoris").addTags("human:leg_muscle"))
                .addTissues(TissueDefinition.newBuilder().setId("left_biceps_brachii").addTags("human:arm_muscle"));
        return BodySnapshot.newBuilder().setStructure(structure)
                .putAddonProgress(HumanGrowthLines.KEY, Any.pack(growth)).build();
    }
}
