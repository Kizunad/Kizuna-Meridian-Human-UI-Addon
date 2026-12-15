package dev.kizuna.meridian.human.ui;

import com.google.protobuf.InvalidProtocolBufferException;
import dev.kizuna.meridian.human.protocol.pb.HumanGrowthMessages.BodyGrowth;
import dev.kizuna.meridian.human.protocol.pb.HumanGrowthMessages.GrowthEntry;
import dev.kizuna.meridian.protocol.pb.BodyMessages.BodySnapshot;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * 新版体表窗口里的永久成长几行：肌肉、脏腑、部位上限、硬度各一行，还有没长成的负荷时再加一行。
 * 读身体快照里 Human 的成长账（{@code meridian_human:growth}）；旧版检视摘要不加这几行。
 */
final class HumanGrowthLines {
    static final String KEY = "meridian_human:growth";
    static final String PREFIX = "meridian_human_ui.growth.";
    static final String MUSCLE = PREFIX + "muscle";
    static final String ORGAN = PREFIX + "organ";
    static final String PART_HP = PREFIX + "part_hp";
    static final String HARDNESS = PREFIX + "hardness";
    static final String PENDING = PREFIX + "pending";
    static final String SEPARATOR = PREFIX + "separator";
    static final String MORE = PREFIX + "more";
    /** 每行最多列几处，再多就写「等 N 处」。 */
    static final int SHOWN = 4;
    /** 小于这个数的成长不写（比例或点数），免得一行全是 +0.0。 */
    private static final double VISIBLE = 0.0005;

    private HumanGrowthLines() {
        // 只有静态入口。
    }

    static List<Component> of(BodySnapshot body) {
        // 没有成长账、或账读不出来时一行也不加。
        var saved = body.getAddonProgressMap().get(KEY);
        if (saved == null) {
            return List.of();
        }
        BodyGrowth growth;
        try {
            growth = saved.unpack(BodyGrowth.class);
        } catch (InvalidProtocolBufferException invalid) {
            return List.of();
        }
        var muscles = new LinkedHashMap<String, Double>();
        var organs = new LinkedHashMap<String, Double>();
        var partHp = new LinkedHashMap<String, Double>();
        var hardness = new LinkedHashMap<String, Double>();
        boolean pending = false;
        for (GrowthEntry entry : growth.getEntriesList()) {
            pending |= entry.getPendingLoad() > 0;
            var target = entry.getTarget();
            switch (target.getTargetCase()) {
                case MUSCLE -> muscles.merge(group(body, target.getMuscle().getTissueId()) + "|"
                        + stat(target.getMuscle().getStat().name()), entry.getAmount(), Math::max);
                case ORGAN -> organs.merge(target.getOrgan().getOrganId() + "|"
                        + stat(target.getOrgan().getStat().name()), entry.getAmount(), Double::sum);
                case PART_HP -> partHp.merge(target.getPartHp(), entry.getAmount(), Double::sum);
                case PART_HARDNESS -> hardness.merge(target.getPartHardness(), entry.getAmount(), Double::sum);
                default -> { }
            }
        }
        var lines = new ArrayList<Component>();
        line(MUSCLE, muscles, key -> {
            String[] parts = key.split("\\|");
            return Component.translatable(PREFIX + "group." + parts[0])
                    .append(Component.translatable(PREFIX + "stat." + parts[1]));
        }, HumanGrowthLines::percent).ifPresent(lines::add);
        line(ORGAN, organs, key -> {
            String[] parts = key.split("\\|");
            return Component.literal(organName(body, parts[0]))
                    .append(Component.translatable(PREFIX + "organ_stat." + parts[1]));
        }, HumanGrowthLines::percent).ifPresent(lines::add);
        line(PART_HP, partHp, key -> Component.literal(partName(body, key)), value -> "+" + points(value))
                .ifPresent(lines::add);
        line(HARDNESS, hardness, key -> Component.literal(partName(body, key)), HumanGrowthLines::points)
                .ifPresent(lines::add);
        if (pending) {
            lines.add(Component.translatable(PENDING));
        }
        return List.copyOf(lines);
    }

    private static java.util.Optional<Component> line(String key, Map<String, Double> values,
                                                      java.util.function.Function<String, MutableComponent> name,
                                                      java.util.function.DoubleFunction<String> number) {
        // 从大到小列出看得见的几处，用本地化的顿号连起来；一处都没有就不写这一行。
        var shown = values.entrySet().stream().filter(entry -> entry.getValue() >= VISIBLE)
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed()).toList();
        if (shown.isEmpty()) {
            return java.util.Optional.empty();
        }
        MutableComponent list = Component.empty();
        for (int index = 0; index < Math.min(SHOWN, shown.size()); index++) {
            if (index > 0) {
                list.append(Component.translatable(SEPARATOR));
            }
            var entry = shown.get(index);
            list.append(name.apply(entry.getKey())).append(" ").append(number.apply(entry.getValue()));
        }
        if (shown.size() > SHOWN) {
            list.append(Component.translatable(MORE, shown.size()));
        }
        return java.util.Optional.of(Component.translatable(key, list));
    }

    private static String group(BodySnapshot body, String tissueId) {
        // 肌肉按 Human 的用途标签归成两臂、两腿，其余（胸大肌等）算一组。
        var tags = body.getStructure().getTissuesList().stream().filter(tissue -> tissue.getId().equals(tissueId))
                .findFirst().<List<String>>map(tissue -> tissue.getTagsList()).orElse(List.of());
        if (tags.contains("human:arm_muscle")) {
            return "arms";
        }
        if (tags.contains("human:leg_muscle")) {
            return "legs";
        }
        return "other";
    }

    private static String stat(String enumName) {
        // MUSCLE_STRENGTH → strength，ORGAN_INTAKE → intake。
        return enumName.substring(enumName.indexOf('_') + 1).toLowerCase(Locale.ROOT);
    }

    private static String organName(BodySnapshot body, String organId) {
        return body.getStructure().getOrgansList().stream().filter(organ -> organ.getId().equals(organId))
                .findFirst().map(organ -> organ.getDisplayName()).orElse(organId);
    }

    private static String partName(BodySnapshot body, String partId) {
        return body.getStructure().getPartsList().stream().filter(part -> part.getId().equals(partId))
                .findFirst().map(part -> part.getDisplayName()).orElse(partId);
    }

    static String percent(double ratio) {
        return "+" + String.format(Locale.ROOT, "%.1f", ratio * 100) + "%";
    }

    static String points(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
