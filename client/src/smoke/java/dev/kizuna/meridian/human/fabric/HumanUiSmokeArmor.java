package dev.kizuna.meridian.human.fabric;

import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.backpack3d.protocol.StackCodec;
import dev.kizuna.backpack3d.protocol.Volumes;
import dev.kizuna.backpack3d.protocol.pb.VolumeProtocol.MoveRequest;
import dev.kizuna.backpack3d.protocol.pb.VolumeProtocol.Placement;
import dev.kizuna.backpack3d.server.PlayerAccount;
import dev.kizuna.backpack3d.server.PlayerStorage;
import dev.kizuna.backpack3d.service.TransferService;
import dev.kizuna.bs3dgear.server.armor.WornGear;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * 冒烟里真的穿脱 Gear 的甲：走 BS3D 正式的转移（手里拿着、放到穿戴层上），耐久改物品自己的损耗，
 * 客户端只读 BS3D 同步回来的穿戴栈，不注入读数。
 */
public final class HumanUiSmokeArmor {
    private static final TransferService TRANSFERS = new TransferService(stack -> Volumes.UNIT);

    private HumanUiSmokeArmor() {
        // 只有几个入口。
    }

    public static void wear(ServerPlayer player, String item, double durability) {
        // 新造一件、磨到给定的耐久，拿在手里穿上。
        ItemStack stack = WearableItems.create(Identifier.parse(item));
        wearStack(player, wornDown(stack, durability));
    }

    public static void wearPiece(ServerPlayer player, String item, double armor) {
        // 零件：主线零件还没有护甲值，冒烟给这一件加一点，看描边染铜。
        ItemStack stack = WearableItems.create(Identifier.parse(item));
        var modifier = new AttributeModifier(Identifier.fromNamespaceAndPath("meridian_human_ui", "smoke_piece"),
                armor, AttributeModifier.Operation.ADD_VALUE);
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS,
                ItemAttributeModifiers.builder().add(Attributes.ARMOR, modifier, EquipmentSlotGroup.ARMOR).build());
        wearStack(player, stack);
    }

    public static void wearDown(ServerPlayer player, String item, double durability) {
        // 身上那一件磨到给定的耐久，和挨打掉耐久走同一个回写口。
        var worn = find(player, item);
        WornGear.write(player, Map.of(worn.id(), wornDown(worn.stack(), durability)));
    }

    public static void holdNew(ServerPlayer player, int slot) {
        // 在快捷栏另一格放一把铁剑并换到那一格：客户端看到手里换了东西，原版就在快捷栏上方写物品名。
        checkSlot(player, slot);
        player.getInventory().setItem(slot, new ItemStack(Items.IRON_SWORD));
        player.getInventory().setSelectedSlot(slot);
        player.connection.send(new ClientboundSetHeldSlotPacket(slot));
    }

    private static void checkSlot(ServerPlayer player, int slot) {
        if (player.getInventory().getSelectedSlot() == slot || !player.getInventory().getItem(slot).isEmpty()) {
            throw new IllegalStateException("冒烟要换到的快捷栏第 " + slot + " 格已经选着或者有东西");
        }
    }

    public static void takeOff(ServerPlayer player, String item) {
        // 脱下来交给 BS3D 自动收进主背包；指定格子只认当前双手，手里已有上一件时会被拒。
        var worn = find(player, item);
        if (player.getInventory().getFreeSlot() < 0) {
            throw new IllegalStateException("冒烟的玩家背包满了，脱不下 " + item);
        }
        commit(player, request(player, Volumes.PLAYER).setItem(worn.id()).build());
    }

    public static void strip(ServerPlayer player) {
        // 身上的穿戴物全部销毁，不占背包格子。
        Map<String, ItemStack> gone = new HashMap<>();
        WornGear.read(player).forEach(worn -> gone.put(worn.id(), ItemStack.EMPTY));
        WornGear.write(player, gone);
    }

    private static void wearStack(ServerPlayer player, ItemStack stack) {
        var type = WearableItems.definition(stack);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var placement = Placement.newBuilder().setWearableLayer(type.slots().getFirst().getLayer()).build();
        commit(player, request(player, Volumes.WORN)
                .setPlayerSlot(player.getInventory().getSelectedSlot())
                .setStackFingerprint(StackCodec.fingerprint(player.getMainHandItem(), player.registryAccess()))
                .setWornTarget(placement)
                .build());
    }

    private static ItemStack wornDown(ItemStack stack, double durability) {
        int most = stack.getMaxDamage();
        if (most <= 0) {
            throw new IllegalStateException("这件甲没有耐久：" + stack);
        }
        stack.setDamageValue((int) Math.round(most * (1 - durability)));
        return stack;
    }

    private static WornGear.Worn find(ServerPlayer player, String item) {
        return WornGear.read(player).stream()
                .filter(worn -> BuiltInRegistries.ITEM.getKey(worn.stack().getItem()).toString().equals(item))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("身上没穿 " + item));
    }

    private static MoveRequest.Builder request(ServerPlayer player, String target) {
        return MoveRequest.newBuilder()
                .setOperation(UUID.randomUUID().toString())
                .setRevision(((PlayerStorage) player).bs3d$getInventory().getRevision())
                .setTarget(target);
    }

    private static void commit(ServerPlayer player, MoveRequest request) {
        try {
            TRANSFERS.commit(new PlayerAccount(player), request);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
