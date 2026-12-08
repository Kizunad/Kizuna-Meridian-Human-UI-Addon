package dev.kizuna.meridian.human.ui;

import com.google.protobuf.InvalidProtocolBufferException;
import dev.kizuna.meridian.human.protocol.pb.HumanOpeningMessages.OriginPhysique;
import dev.kizuna.meridian.protocol.pb.BodyMessages.BodySnapshot;
import java.util.Optional;
import net.minecraft.network.chat.Component;

/**
 * 检视摘要里出身给的体质一行（走查 D17）：天煞孤星的四肢耐力倍率原来哪儿都看不到。
 * 读身体快照里 Human 的出身体质进度（{@code meridian_human:origin_physique}），倍率和 Human 的 HumanPhysique 一致。
 */
final class HumanPhysiqueLine {
    static final String KEY = "meridian_human:origin_physique";
    static final String ENDURING = "meridian_human_ui.physique.enduring";

    private HumanPhysiqueLine() {
        // 只有静态入口。
    }

    static Optional<Component> of(BodySnapshot body) {
        var saved = body.getAddonProgressMap().get(KEY);
        if (saved == null) {
            return Optional.empty();
        }
        try {
            if (saved.unpack(OriginPhysique.class).getEnduringLimbs()) {
                return Optional.of(Component.translatable(ENDURING));
            }
        } catch (InvalidProtocolBufferException invalid) {
            // 存档坏了由 Human 报；界面少一行就是。
        }
        return Optional.empty();
    }
}
