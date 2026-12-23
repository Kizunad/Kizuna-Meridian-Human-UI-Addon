package dev.kizuna.meridian.human.ui;

import dev.kizuna.backpack3d.client.VolumeModule;
import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.bs3dgear.server.armor.ArmorPart;
import dev.kizuna.bs3dgear.server.armor.GearArmor;
import dev.kizuna.inventoryui.client.ClientModule;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 从 BS3D 同步到本机的穿戴栈读护甲：每处的耐久和零件照 Gear 的 {@link GearArmor#parts(List)} 算（界面不另写相加规则），
 * 穿的是哪一类甲看占这一处甲层的那件物品，查 {@link ArmorLooks}；这一处没套甲、只穿着登记过的衣帽鞋，就画那件。
 */
final class GearArmorSource implements ArmorReading.Source {
    private static final Logger LOGGER = LoggerFactory.getLogger("meridian_human_ui");
    // 每件没登记的甲只记一次警告；readings 是静态的（单测直接调），所以这个集合也放静态。
    private static final Set<String> WARNED_UNLISTED = new HashSet<>();
    private final Supplier<ArmorLooks> looks;
    private VolumeModule module;

    GearArmorSource(Supplier<ArmorLooks> looks) {
        this.looks = looks;
    }

    @Override
    public Map<ArmorSlot, ArmorReading> read(Player player) {
        List<ItemStack> stacks = worn();
        return readings(stacks, GearArmor.parts(stacks), looks.get());
    }

    static Map<ArmorSlot, ArmorReading> readings(List<ItemStack> stacks, Map<ArmorPart, GearArmor.PartArmor> parts,
                                                 ArmorLooks looks) {
        // 每处：占这一处甲层的那件甲定类别，没有甲就看登记过的衣帽鞋；耐久取 Gear 这一处的读数；
        // 除了正画着的那件，还有零件的护甲就算加了零件。
        Map<ArmorSlot, String> lookBySlot = new EnumMap<>(ArmorSlot.class);
        Map<ArmorSlot, String> outfitBySlot = new EnumMap<>(ArmorSlot.class);
        Map<ArmorSlot, Double> outfitArmor = new EnumMap<>(ArmorSlot.class);
        for (ItemStack stack : stacks) {
            var type = WearableItems.definition(stack);
            if (type == null) {
                continue;
            }
            var coverage = ArmorPart.coverage(type);
            String item = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            if (coverage.kind() != ArmorPart.Kind.ARMOR) {
                if (looks.lists(item)) {
                    var alone = GearArmor.parts(List.of(stack));
                    for (ArmorSlot slot : ArmorSlot.values()) {
                        if (coverage.parts().contains(slot.part) && !outfitBySlot.containsKey(slot)) {
                            GearArmor.PartArmor own = alone.get(slot.part);
                            outfitBySlot.put(slot, looks.lookOf(item, slot));
                            outfitArmor.put(slot, own == null ? 0 : own.pieceArmor());
                        }
                    }
                }
                continue;
            }
            for (ArmorSlot slot : ArmorSlot.values()) {
                if (coverage.parts().contains(slot.part)) {
                    String look = looks.lookOf(item, slot);
                    if (ArmorReading.UNLISTED.equals(look) && WARNED_UNLISTED.add(item)) {
                        LOGGER.warn("护甲图标：{} 没有登记在 armor/looks.json，先画灰的身形", item);
                    }
                    lookBySlot.put(slot, look);
                }
            }
        }
        Map<ArmorSlot, ArmorReading> result = new EnumMap<>(ArmorSlot.class);
        for (ArmorSlot slot : ArmorSlot.values()) {
            GearArmor.PartArmor part = parts.get(slot.part);
            result.put(slot, reading(lookBySlot.get(slot), outfitBySlot.get(slot),
                    outfitArmor.getOrDefault(slot, 0.0), part == null ? 0 : part.pieceArmor(),
                    part == null ? OptionalDouble.empty() : part.durability()));
        }
        return result;
    }

    static ArmorReading reading(String armor, String outfit, double outfitArmor, double pieceArmor,
                                OptionalDouble durability) {
        // 甲盖在衣裳外面，画甲，衣裳算零件描铜边；没套甲就画衣裳，这时铜边只表示衣裳以外还有零件。
        if (armor != null) {
            return new ArmorReading(armor, pieceArmor > 0, durability);
        }
        if (outfit != null) {
            return new ArmorReading(outfit, pieceArmor - outfitArmor > 1.0E-6, durability);
        }
        return new ArmorReading(ArmorReading.BARE, pieceArmor > 0, OptionalDouble.empty());
    }

    private List<ItemStack> worn() {
        // 本机玩家身上的穿戴物；BS3D 在连上服务器时就开始同步，不用先打开背包。
        if (module == null) {
            module = FabricLoader.getInstance().getEntrypoints("kizuna_inventory_ui", ClientModule.class).stream()
                    .filter(VolumeModule.class::isInstance)
                    .map(VolumeModule.class::cast)
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("BS3D 的背包模块没装上，读不到身上的甲"));
        }
        List<ItemStack> stacks = new ArrayList<>();
        for (var wearable : module.state().getWearablesList()) {
            ItemStack stack = module.stack(wearable.getId());
            if (stack != null && !stack.isEmpty()) {
                stacks.add(stack);
            }
        }
        return stacks;
    }
}
