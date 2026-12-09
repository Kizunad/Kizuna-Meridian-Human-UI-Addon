package dev.kizuna.meridian.human.ui;

import java.util.Map;
import java.util.OptionalDouble;
import net.minecraft.world.entity.player.Player;

/**
 * 一处护甲此刻的读数：穿的是哪一类甲（没穿是 {@link #BARE}）、这一处有没有加零件、甲还剩几成耐久
 * （没穿或没有耐久的东西为空）。相加、封顶、耐久都由 Gear 算好，界面只画。
 */
record ArmorReading(String look, boolean pieces, OptionalDouble durability) {
    /** 没穿甲：画身体和布衣。 */
    static final String BARE = "bare";
    /** 穿着 looks.json 里没登记的甲：画灰的身形，读数照常。 */
    static final String UNLISTED = "unlisted";
    static final ArmorReading NOTHING = new ArmorReading(BARE, false, OptionalDouble.empty());

    /** 读一个玩家身上五处的护甲；五处都在表里。 */
    @FunctionalInterface
    interface Source {
        Map<ArmorSlot, ArmorReading> read(Player player);
    }

    ArmorReading {
        // 读数越界是给数的一方算错了，直接报出来，不悄悄截断。
        if (look == null || look.isEmpty() || durability.isPresent()
                && (durability.getAsDouble() < 0 || durability.getAsDouble() > 1)) {
            throw new IllegalArgumentException(HumanUiErrors.INVALID_ARMOR_READING + look + " " + durability);
        }
    }

    boolean worn() {
        return !BARE.equals(look);
    }

    int stage() {
        // 五档耐久：完好、细裂一道、裂两道、裂三道、满布将碎。没有耐久的甲一直完好。
        return ArmorStage.of(worn() ? durability.orElse(1) : 1);
    }
}
