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
    /** 长了不到 1% 时不写数，写「略有长进」。 */
    static final String SLIGHT = PREFIX + "slight";
    /** 四肢部位按去掉左右后的名字归到臂、腿，同值合并时用「两腿」「左臂」这样的叫法。 */
    private static final Map<String, String> LIMBS = Map.of(
            "upper_arm", "arm", "forearm", "arm", "hand", "arm",
            "thigh", "leg", "lower_leg", "leg", "foot", "leg");
    /** 比例小于这个数（0.005%）当作没长，不出行、不出卡。 */
    private static final double VISIBLE_RATIO = 0.00005;
    /** 小于 1% 写「略有长进」。 */
    private static final double SLIGHT_RATIO = 0.01;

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
                case PART_HP -> partHp.merge(target.getPartHp(),
                        hpRatio(body, growth, target.getPartHp(), entry.getAmount()), Double::sum);
                case PART_HARDNESS -> hardness.merge(target.getPartHardness(),
                        hardnessRatio(growth, entry.getAmount()), Double::sum);
                default -> { }
            }
        }
        hardness.replaceAll((part, ratio) -> hardnessCapped(growth, ratio));
        var lines = new ArrayList<Component>();
        line(MUSCLE, muscles, key -> {
            String[] parts = key.split("\\|");
            return Component.translatable(PREFIX + "group." + parts[0])
                    .append(Component.translatable(PREFIX + "stat." + parts[1]));
        }, HumanGrowthLines::shown).ifPresent(lines::add);
        line(ORGAN, organs, key -> {
            String[] parts = key.split("\\|");
            return Component.literal(organName(body, parts[0]))
                    .append(Component.translatable(PREFIX + "organ_stat." + parts[1]));
        }, HumanGrowthLines::shown).ifPresent(lines::add);
        // 部位两项：写出来一样的几处合成一处（「两腿 +2%」），免得四条腿各占一格。
        var hpGroups = merged(partHp);
        var hpClash = clashingLimbs(hpGroups.keySet().stream().map(HumanGrowthLines::ids).toList());
        line(PART_HP, hpGroups, key -> region(body, ids(key), hpClash), HumanGrowthLines::shown)
                .ifPresent(lines::add);
        var hardnessGroups = merged(hardness);
        var hardnessClash = clashingLimbs(hardnessGroups.keySet().stream().map(HumanGrowthLines::ids).toList());
        line(HARDNESS, hardnessGroups, key -> region(body, ids(key), hardnessClash), HumanGrowthLines::reduction)
                .ifPresent(lines::add);
        if (pending) {
            lines.add(Component.translatable(PENDING));
        }
        return List.copyOf(lines);
    }

    private static java.util.Optional<Component> line(String key, Map<String, Double> values,
                                                      java.util.function.Function<String, MutableComponent> name,
                                                      java.util.function.DoubleFunction<MutableComponent> number) {
        // 从大到小列出看得见的几处，用本地化的顿号连起来；一处都没有就不写这一行。值都是相对没练时的比例。
        var shown = values.entrySet().stream().filter(entry -> entry.getValue() >= VISIBLE_RATIO)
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
            String shown = label(value);
            groups.computeIfAbsent(shown, key -> new ArrayList<>()).add(part);
            values.putIfAbsent(shown, value);
        });
        var result = new LinkedHashMap<String, Double>();
        groups.forEach((shown, parts) -> result.put(String.join("|", parts), values.get(shown)));
        return result;
    }

    static MutableComponent region(BodySnapshot body, List<String> parts) {
        // 单独一组时的叫法：不用避让同一行里的别组。
        return region(body, parts, java.util.Set.of());
    }

    static MutableComponent region(BodySnapshot body, List<String> parts, java.util.Set<String> clashing) {
        // 一处写部位名；同一侧或两侧的同一种肢体写「左臂」「两腿」；两处写两个名字；更多写「N 处」。
        // 同一行（或同一列卡片）里另有一组也会叫成同一个肢体名时（大腿 +1.9%、小腿 +1.4% 都会叫「两腿」），
        // 这一组不用肢体名，改写部位名或处数，免得出现两个「两腿」各带一个数。
        if (parts.size() == 1) {
            return Component.literal(partName(body, parts.get(0)));
        }
        String limb = limbKey(parts);
        if (limb != null && !clashing.contains(limb)) {
            return Component.translatable(REGION + limb);
        }
        if (parts.size() == 2) {
            return Component.literal(partName(body, parts.get(0))).append(Component.translatable(SEPARATOR))
                    .append(partName(body, parts.get(1)));
        }
        return Component.translatable(REGION_COUNT, parts.size());
    }

    private static String limbKey(List<String> parts) {
        // 几处都在同一种肢体上、且都分得出左右时，给出语言表里的肢体叫法后缀（left_arm、both_leg）；否则 null。
        if (parts.size() < 2) {
            return null;
        }
        var limbs = parts.stream().map(part -> LIMBS.get(part.replaceFirst("^(left|right)_", ""))).distinct().toList();
        var sides = parts.stream().map(part -> part.startsWith("left_") ? "left" : part.startsWith("right_") ? "right" : "")
                .distinct().toList();
        if (limbs.size() != 1 || limbs.get(0) == null || sides.contains("")) {
            return null;
        }
        return (sides.size() == 1 ? sides.get(0) + "_" : "both_") + limbs.get(0);
    }

    static java.util.Set<String> clashingLimbs(java.util.Collection<List<String>> groups) {
        // 同一行要列出的几组里，肢体叫法出现不止一次的那些（例如两组都叫 both_leg）。
        var seen = new java.util.HashSet<String>();
        var clashing = new java.util.HashSet<String>();
        for (var parts : groups) {
            String limb = limbKey(parts);
            if (limb != null && !seen.add(limb)) {
                clashing.add(limb);
            }
        }
        return clashing;
    }

    private static List<String> ids(String key) {
        // merged() 的键是用「|」连起来的部位 ID，拆回列表。
        return List.of(key.split("\\|"));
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

    private static double hpRatio(BodySnapshot body, BodyGrowth growth, String partId, double points) {
        // 部位血量上限按「没练时的上限」折成比例：构型里的上限已经加进了 applied_part_hp，减回去才是原来的；
        // 找不到部位或原上限不是正数时当作没法比，记 0（不出行）。
        double current = body.getStructure().getPartsList().stream().filter(part -> part.getId().equals(partId))
                .findFirst().map(part -> part.getMaxHp()).orElse(0.0);
        double base = current - growth.getAppliedPartHpOrDefault(partId, 0);
        return base > 0 ? points / base : 0;
    }

    static String label(double ratio) {
        // 写给玩家的样子：不到 1% 统一算「略有长进」（返回键名，便于判断几处能否合并），
        // 10% 以下留一位小数、整数不带「.0」，再大写整数。
        if (ratio < SLIGHT_RATIO) {
            return SLIGHT;
        }
        double percent = ratio * 100;
        String number = percent < 10 ? String.format(Locale.ROOT, "%.1f", percent).replaceFirst("\\.0$", "")
                : String.format(Locale.ROOT, "%.0f", percent);
        return "+" + number + "%";
    }

    static MutableComponent shown(double ratio) {
        // 「略有长进」走语言表，数字直接写。
        String label = label(ratio);
        return label.equals(SLIGHT) ? Component.translatable(SLIGHT) : Component.literal(label);
    }

    static MutableComponent reduction(double ratio) {
        // 硬度写成「挨打少伤 4%」：少伤本身就是好处，不带加号，免得读成多掉血。
        String label = label(ratio);
        return label.equals(SLIGHT) ? Component.translatable(SLIGHT) : Component.literal(label.substring(1));
    }

    /**
     * 新版体表窗口人形下方的逐部位卡片：每个练出了血量上限或硬度的部位一行「左大腿 血量上限 +2%、挨打少伤 1%」，
     * 写出来一样的几处合成一行（「两腿 血量上限 +2%」），悬浮里再按部位分开、写出每一项从哪来（训练、丹、食物……）、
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
                case PART_HP -> parts.computeIfAbsent(target.getPartHp(), id -> new PartCard(growth)).add(true, entry,
                        hpRatio(body, growth, target.getPartHp(), entry.getAmount()));
                case PART_HARDNESS -> parts.computeIfAbsent(target.getPartHardness(), id -> new PartCard(growth))
                        .add(false, entry, hardnessRatio(growth, entry.getAmount()));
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
        var clashing = clashingLimbs(shown.subList(0, Math.min(SHOWN, shown.size())));
        var cards = new ArrayList<Component>();
        for (int index = 0; index < Math.min(SHOWN, shown.size()); index++) {
            var ids = shown.get(index);
            MutableComponent hover = Component.empty();
            for (String id : ids) {
                parts.get(id).hover(hover, ids.size() > 1 ? partName(body, id) : null);
            }
            cards.add(Component.translatable(CARD, region(body, ids, clashing), parts.get(ids.get(0)).values())
                    .withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(hover))));
        }
        if (shown.size() > SHOWN) {
            int total = shown.stream().mapToInt(List::size).sum();
            cards.add(Component.translatable(CARD_MORE, total));
        }
        return List.copyOf(cards);
    }

    static double hardnessRatio(BodyGrowth growth, double points) {
        // 硬度点数折成挨打少伤几成，用服务端随账抄来的换算；账里还没有换算（旧账、服务端还没结算过）时是 0，面板不写硬度。
        return points * growth.getHardnessDisplay().getFractionPerPoint();
    }

    static double hardnessCapped(BodyGrowth growth, double ratio) {
        // 一个部位的合计按服务端的封顶截住，和伤害结算一致；没有换算时原样返回（此时 ratio 本来就是 0）。
        return growth.hasHardnessDisplay() ? Math.min(ratio, growth.getHardnessDisplay().getMaxFraction()) : ratio;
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

    /** 一个部位的上限与硬度成长（都已折成比例：上限相对没练时，硬度是挨打少伤几成），按来源分开记，悬浮里逐条写。 */
    private static final class PartCard {
        private final Map<String, Double> hp = new LinkedHashMap<>();
        private final Map<String, Double> hardness = new LinkedHashMap<>();
        private final BodyGrowth growth;
        private boolean pending;

        PartCard(BodyGrowth growth) {
            // 记下这本账，合计硬度时按账里的封顶截。
            this.growth = growth;
        }

        private double hardnessTotal() {
            // 各来源硬度合计，再按服务端封顶截住；悬浮里逐来源的数不截。
            return hardnessCapped(growth, sum(hardness));
        }

        void add(boolean partHp, GrowthEntry entry, double ratio) {
            // 同一来源（例如两门功法都是训练）合在一起；待巩固只要有一条就提一句。
            String source = entry.getSource().name().substring("GROWTH_SOURCE_".length()).toLowerCase(Locale.ROOT);
            (partHp ? hp : hardness).merge(source, ratio, Double::sum);
            pending |= entry.getPendingLoad() > 0;
        }

        double total() {
            return sum(hp) + hardnessTotal();
        }

        boolean visible() {
            // 上限、硬度有一项写得出来，或者练了还没长成，都给这个部位一张卡。
            return sum(hp) >= VISIBLE_RATIO || hardnessTotal() >= VISIBLE_RATIO || pending;
        }

        String shown() {
            // 正文写出来的样子（不经语言表），用来判断几处能不能合成一行。
            return (sum(hp) >= VISIBLE_RATIO ? label(sum(hp)) : "") + "|"
                    + (hardnessTotal() >= VISIBLE_RATIO ? label(hardnessTotal()) : "");
        }

        MutableComponent values() {
            // 正文只写合计：「血量上限 +2%、挨打少伤 1%」；两项都还看不出来时写「练过，还没长成」。
            MutableComponent values = Component.empty();
            if (sum(hp) >= VISIBLE_RATIO) {
                values.append(Component.translatable(CARD_HP, HumanGrowthLines.shown(sum(hp))));
            }
            if (hardnessTotal() >= VISIBLE_RATIO) {
                if (!values.getSiblings().isEmpty()) {
                    values.append(Component.translatable(SEPARATOR));
                }
                values.append(Component.translatable(CARD_HARDNESS, reduction(hardnessTotal())));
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
            detail(hover, CARD_HP, hp, HumanGrowthLines::shown);
            detail(hover, CARD_HARDNESS, hardness, HumanGrowthLines::reduction);
            if (pending) {
                if (!hover.getSiblings().isEmpty()) {
                    hover.append("\n");
                }
                hover.append(Component.translatable(PENDING));
            }
        }

        private static void detail(MutableComponent hover, String key, Map<String, Double> bySource,
                                   java.util.function.DoubleFunction<MutableComponent> number) {
            // 每个来源一行：「血量上限 +2%（训练）」。
            for (var entry : bySource.entrySet()) {
                if (entry.getValue() < VISIBLE_RATIO) {
                    continue;
                }
                if (!hover.getSiblings().isEmpty()) {
                    hover.append("\n");
                }
                hover.append(Component.translatable(key, number.apply(entry.getValue())))
                        .append(Component.translatable(SOURCE + entry.getKey()));
            }
        }

        private static double sum(Map<String, Double> values) {
            return values.values().stream().mapToDouble(Double::doubleValue).sum();
        }
    }
}
