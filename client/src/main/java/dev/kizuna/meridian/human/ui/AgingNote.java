package dev.kizuna.meridian.human.ui;

import dev.kizuna.inventoryui.client.status.StatusNotes;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.List;
import java.util.Optional;

/**
 * 状态栏悬停在「衰老」上时，按这一档接一句说明：三档各写一句，写不成一个固定语言键，所以经状态说明登记口给。
 * 效果和文字都是治疗附属的，这里只按等级挑键。
 */
final class AgingNote {
    /** 治疗附属的衰老效果注册名里的路径。 */
    static final String PATH = "aging";
    private static final String NOTE_KEY = "effect." + HumanInjuryLine.NAMESPACE + "." + PATH + ".note.";

    private AgingNote() {
        // 只有静态入口。
    }

    static void register() {
        StatusNotes.register(AgingNote::lines);
    }

    private static List<Component> lines(MobEffectInstance effect) {
        boolean aging = effect.getEffect().unwrapKey().filter(key ->
                key.identifier().getNamespace().equals(HumanInjuryLine.NAMESPACE)
                        && key.identifier().getPath().equals(PATH)).isPresent();
        return note(aging ? Optional.of(effect.getAmplifier()) : Optional.empty());
    }

    /** 放大值 0 是 Ⅰ 档，用 .note.1；不是衰老就没有说明。 */
    static List<Component> note(Optional<Integer> amplifier) {
        return amplifier.map(level -> List.<Component>of(
                Component.translatable(NOTE_KEY + (level + 1)).withStyle(ChatFormatting.GRAY))).orElse(List.of());
    }
}
