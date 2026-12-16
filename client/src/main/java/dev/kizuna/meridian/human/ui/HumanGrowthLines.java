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
import net.minecraft.network.chat.HoverEvent;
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
    static final String CARD = PREFIX + "card";
    static final String CARD_HP = PREFIX + "card.hp";
    static final String CARD_HARDNESS = PREFIX + "card.hardness";
    static final String CARD_PENDING = PREFIX + "card.pending";
    static final String CARD_MORE = PREFIX + "card.more";
    static final String SOURCE = PREFIX + "source.";
    static final String CARD_PART = PREFIX + "card.part";
    static final String REGION = PREFIX + "region.";
    static final String REGION_COUNT = REGION + "count";
    /** 四肢部位按去掉左右后的名字归到臂、腿，同值合并时用「两腿」「左臂」这样的叫法。 */
    private static final Map<String, String> LIMBS = Map.of(
            "upper_arm", "arm", "forearm", "arm", "hand", "arm",
            "thigh", "leg", "lower_leg", "leg", "foot", "leg");
    /** 比例小于这个数不写（显示到 0.01%），免得写出 +0.00%。 */
    private static final double VISIBLE_RATIO = 0.00005;
    /** 点数小于这个数不写（显示到 0.001 点）。 */
    private static final double VISIBLE_POINTS = 0.0005;

    private HumanGrowthLines() {
        // 只有静态入口。
    }

    static List<Component> of(BodySnapshot body) {
        // 没有成长账、或账读不出来时一行也不加。
        var growth = ledger(body);
        if (growth == null) {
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
        }, VISIBLE_RATIO, HumanGrowthLines::percent).ifPresent(lines::add);
        line(ORGAN, organs, key -> {
            String[] parts = key.split("\\|");
            return Component.literal(organName(body, parts[0]))
                    .append(Component.translatable(PREFIX + "organ_stat." + parts[1]));
        }, VISIBLE_RATIO, HumanGrowthLines::percent).ifPresent(lines::add);
        // 部位两项：数值写出来一样的几处合成一处（「两腿 +0.25」），免得四条腿各占一格。
        line(PART_HP, merged(partHp), key -> region(body, List.of(key.split("\\|"))), VISIBLE_POINTS,
                HumanGrowthLines::signed).ifPresent(lines::add);
        line(HARDNESS, merged(hardness), key -> region(body, List.of(key.split("\\|"))), VISIBLE_POINTS,
                HumanGrowthLines::signed).ifPresent(lines::add);
        if (pending) {
            lines.add(Component.translatable(PENDING));
        }
        return List.copyOf(lines);
    }

    private static java.util.Optional<Component> line(String key, Map<String, Double> values,
                                                      java.util.function.Function<String, MutableComponent> name,
                                                      double visible,
                                                      java.util.function.DoubleFunction<String> number) {
        // 从大到小列出看得见的几处，用本地化的顿号连起来；一处都没有就不写这一行。
        var shown = values.entrySet().stream().filter(entry -> entry.getValue() >= visible)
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

    private static Map<String, Double> merged(Map<String, Double> byPart) {
        // 按写出来的数字归并：键是用「|」连起来的部位 ID，值不变；顺序沿用第一次出现的部位。
        var groups = new LinkedHashMap<String, List<String>>();
        var values = new LinkedHashMap<String, Double>();
        byPart.forEach((part, value) -> {
            String shown = signed(value);
            groups.computeIfAbsent(shown, key -> new ArrayList<>()).add(part);
            values.putIfAbsent(shown, value);
        });
        var result = new LinkedHashMap<String, Double>();
        groups.forEach((shown, parts) -> result.put(String.join("|", parts), values.get(shown)));
        return result;
    }

    static MutableComponent region(BodySnapshot body, List<String> parts) {
        // 一处写部位名；同一侧或两侧的同一种肢体写「左臂」「两腿」；两处写两个名字；更多写「N 处」。
        if (parts.size() == 1) {
            return Component.literal(partName(body, parts.get(0)));
        }
        var limbs = parts.stream().map(part -> LIMBS.get(part.replaceFirst("^(left|right)_", ""))).distinct().toList();
        var sides = parts.stream().map(part -> part.startsWith("left_") ? "left" : part.startsWith("right_") ? "right" : "")
                .distinct().toList();
        if (limbs.size() == 1 && limbs.get(0) != null && !sides.contains("")) {
            String side = sides.size() == 1 ? sides.get(0) + "_" : "both_";
            return Component.translatable(REGION + side + limbs.get(0));
        }
        if (parts.size() == 2) {
            return Component.literal(partName(body, parts.get(0))).append(Component.translatable(SEPARATOR))
                    .append(partName(body, parts.get(1)));
        }
        return Component.translatable(REGION_COUNT, parts.size());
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
        return "+" + number(ratio * 100) + "%";
    }

    static String points(double value) {
        return number(value);
    }

    static String signed(double value) {
        // 成长都是加上去的量，带上加号，和肌肉的百分比一个写法。
        return "+" + number(value);
    }

    private static String number(double value) {
        // 越小写得越细，练一回长的那一点也看得见：不到 0.1 写三位小数，不到 1 写两位，1 以上写一位。
        double size = Math.abs(value);
        return String.format(Locale.ROOT, size < 0.1 ? "%.3f" : size < 1 ? "%.2f" : "%.1f", value);
    }

    /**
     * 新版体表窗口人形下方的逐部位卡片：每个练出了血量上限或硬度的部位一行「左大腿 血量上限 +0.25、硬度 +0.25」，
     * 数值一样的几处合成一行（「两腿 血量上限 +0.25」），悬浮里再按部位分开、写出每一项从哪来（训练、丹、食物……）、
     * 还有没有没长成的。行多时只列前几行、再写共几处。
     */
    static List<Component> cards(BodySnapshot body) {
        var growth = ledger(body);
        if (growth == null) {
            return List.of();
        }
        var parts = new LinkedHashMap<String, PartCard>();
        for (GrowthEntry entry : growth.getEntriesList()) {
            var target = entry.getTarget();
            switch (target.getTargetCase()) {
                case PART_HP -> parts.computeIfAbsent(target.getPartHp(), id -> new PartCard()).add(true, entry);
                case PART_HARDNESS -> parts.computeIfAbsent(target.getPartHardness(), id -> new PartCard())
                        .add(false, entry);
                default -> { }
            }
        }
        // 正文写法相同（数字和「没长成」都一样）的部位归成一组，组按合计从大到小。
        var groups = new LinkedHashMap<String, List<String>>();
        parts.entrySet().stream().filter(entry -> entry.getValue().visible())
                .sorted((left, right) -> Double.compare(right.getValue().total(), left.getValue().total()))
                .forEach(entry -> groups.computeIfAbsent(entry.getValue().shown(),
                        key -> new ArrayList<>()).add(entry.getKey()));
        var shown = List.copyOf(groups.values());
        var cards = new ArrayList<Component>();
        for (int index = 0; index < Math.min(SHOWN, shown.size()); index++) {
            var ids = shown.get(index);
            MutableComponent hover = Component.empty();
            for (String id : ids) {
                parts.get(id).hover(hover, ids.size() > 1 ? partName(body, id) : null);
            }
            cards.add(Component.translatable(CARD, region(body, ids), parts.get(ids.get(0)).values())
                    .withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(hover))));
        }
        if (shown.size() > SHOWN) {
            int total = shown.stream().mapToInt(List::size).sum();
            cards.add(Component.translatable(CARD_MORE, total));
        }
        return List.copyOf(cards);
    }

    private static BodyGrowth ledger(BodySnapshot body) {
        // 没有成长账、或账读不出来时当作空账。
        var saved = body.getAddonProgressMap().get(KEY);
        if (saved == null) {
            return null;
        }
        try {
            return saved.unpack(BodyGrowth.class);
        } catch (InvalidProtocolBufferException invalid) {
            return null;
        }
    }

    /** 一个部位的上限与硬度成长，按来源分开记，悬浮里逐条写。 */
    private static final class PartCard {
        private final Map<String, Double> hp = new LinkedHashMap<>();
        private final Map<String, Double> hardness = new LinkedHashMap<>();
        private boolean pending;

        void add(boolean partHp, GrowthEntry entry) {
            // 同一来源（例如两门功法都是训练）合在一起；待巩固只要有一条就提一句。
            String source = entry.getSource().name().substring("GROWTH_SOURCE_".length()).toLowerCase(Locale.ROOT);
            (partHp ? hp : hardness).merge(source, entry.getAmount(), Double::sum);
            pending |= entry.getPendingLoad() > 0;
        }

        double total() {
            return sum(hp) + sum(hardness);
        }

        boolean visible() {
            // 上限、硬度有一项写得出来，或者练了还没长成，都给这个部位一张卡。
            return sum(hp) >= VISIBLE_POINTS || sum(hardness) >= VISIBLE_POINTS || pending;
        }

        String shown() {
            // 正文写出来的样子（不经语言表），用来判断几处能不能合成一行。
            return (sum(hp) >= VISIBLE_POINTS ? signed(sum(hp)) : "") + "|"
                    + (sum(hardness) >= VISIBLE_POINTS ? signed(sum(hardness)) : "");
        }

        MutableComponent values() {
            // 正文只写合计：「血量上限 +x、硬度 +y」；两项都还看不出来时写「练过，还没长成」。
            MutableComponent values = Component.empty();
            if (sum(hp) >= VISIBLE_POINTS) {
                values.append(Component.translatable(CARD_HP, signed(sum(hp))));
            }
            if (sum(hardness) >= VISIBLE_POINTS) {
                if (!values.getSiblings().isEmpty()) {
                    values.append(Component.translatable(SEPARATOR));
                }
                values.append(Component.translatable(CARD_HARDNESS, signed(sum(hardness))));
            }
            if (values.getSiblings().isEmpty()) {
                values.append(Component.translatable(CARD_PENDING));
            }
            return values;
        }

        void hover(MutableComponent hover, String part) {
            // 合并的卡先写部位名，再逐来源分行；待巩固只要有一条就提一句。单个部位的卡不重复写名字。
            if (part != null) {
                if (!hover.getSiblings().isEmpty()) {
                    hover.append("\n");
                }
                hover.append(Component.translatable(CARD_PART, part));
            }
            detail(hover, CARD_HP, hp);
            detail(hover, CARD_HARDNESS, hardness);
            if (pending) {
                if (!hover.getSiblings().isEmpty()) {
                    hover.append("\n");
                }
                hover.append(Component.translatable(PENDING));
            }
        }

        private static void detail(MutableComponent hover, String key, Map<String, Double> bySource) {
            // 每个来源一行：「血量上限 +0.05（训练）」。
            for (var entry : bySource.entrySet()) {
                if (entry.getValue() < VISIBLE_POINTS) {
                    continue;
                }
                if (!hover.getSiblings().isEmpty()) {
                    hover.append("\n");
                }
                hover.append(Component.translatable(key, signed(entry.getValue())))
                        .append(Component.translatable(SOURCE + entry.getKey()));
            }
        }

        private static double sum(Map<String, Double> values) {
            return values.values().stream().mapToDouble(Double::doubleValue).sum();
        }
    }
}
