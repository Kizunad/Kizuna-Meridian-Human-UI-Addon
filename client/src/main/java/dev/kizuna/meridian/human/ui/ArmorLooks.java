package dev.kizuna.meridian.human.ui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 甲的类别清单（assets/meridian_human_ui/armor/looks.json）：哪件甲算哪一类、每类有画的是哪几处。
 * 图标按类别换画，所以同档不同款的甲共用一套图。
 */
final class ArmorLooks {
    static final String PATH = "armor/looks.json";
    private static final Pattern NAME = Pattern.compile("[a-z0-9_]+");
    private final Map<String, String> byItem;
    private final Map<String, Set<ArmorSlot>> slots;

    private ArmorLooks(Map<String, String> byItem, Map<String, Set<ArmorSlot>> slots) {
        this.byItem = Map.copyOf(byItem);
        this.slots = Map.copyOf(slots);
    }

    static ArmorLooks parse(Reader reader) {
        // 清单写错（类别名不合规、一件甲登记两类、部位认不出）在读入时整体拒绝。
        JsonObject looks = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("looks");
        if (looks == null) {
            throw new IllegalArgumentException(HumanUiErrors.INVALID_ARMOR_LOOKS + "缺 looks");
        }
        Map<String, String> byItem = new HashMap<>();
        Map<String, Set<ArmorSlot>> slots = new LinkedHashMap<>();
        for (var entry : looks.entrySet()) {
            String look = entry.getKey();
            if (!NAME.matcher(look).matches() || ArmorReading.BARE.equals(look)) {
                throw new IllegalArgumentException(HumanUiErrors.INVALID_ARMOR_LOOKS + "类别名 " + look);
            }
            JsonObject body = entry.getValue().getAsJsonObject();
            Set<ArmorSlot> drawn = EnumSet.noneOf(ArmorSlot.class);
            body.getAsJsonArray("slots").forEach(slot -> drawn.add(ArmorSlot.of(slot.getAsString())));
            if (drawn.isEmpty()) {
                throw new IllegalArgumentException(HumanUiErrors.INVALID_ARMOR_LOOKS + look + " 没有画任何部位");
            }
            slots.put(look, drawn);
            body.getAsJsonArray("items").forEach(item -> {
                String previous = byItem.put(item.getAsString(), look);
                if (previous != null) {
                    throw new IllegalArgumentException(HumanUiErrors.INVALID_ARMOR_LOOKS
                            + item.getAsString() + " 登记成了 " + previous + " 和 " + look);
                }
            });
        }
        return new ArmorLooks(byItem, slots);
    }

    String lookOf(String item, ArmorSlot slot) {
        // 穿着没登记的甲画成「没登记」那一类（灰的身形，不裂），不当成别的类；登记了的类缺这一处的画是装配错误。
        String look = byItem.get(item);
        if (look == null) {
            return ArmorReading.UNLISTED;
        }
        if (!slots.get(look).contains(slot)) {
            throw new IllegalStateException(HumanUiErrors.UNKNOWN_ARMOR_LOOK + item + " 的类别 " + look
                    + " 没有「" + slot.id + "」的画");
        }
        return look;
    }

    boolean lists(String item) {
        // 衣帽鞋这类零件登记了才换画；没登记的零件（眼镜、挂饰）照旧只描铜边。
        return byItem.containsKey(item);
    }

    Map<String, Set<ArmorSlot>> slots() {
        return slots;
    }
}
