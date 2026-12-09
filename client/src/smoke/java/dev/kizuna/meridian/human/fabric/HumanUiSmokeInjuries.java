package dev.kizuna.meridian.human.fabric;

import dev.kizuna.meridian.protocol.pb.BodyMessages.HealthTarget;
import dev.kizuna.meridian.protocol.pb.HealthMessages.DamageBody;
import dev.kizuna.meridian.protocol.pb.HealthMessages.DamageKind;
import dev.kizuna.meridian.protocol.pb.MeridianMessages.BodyCommand;
import dev.kizuna.meridian.protocol.pb.MeridianMessages.RequestEnvelope;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.gamerules.GameRules;

/** 冒烟里往指定部位打一下：走人体正式的伤害命令，客户端只看同步回来的结果。 */
public final class HumanUiSmokeInjuries {
    private static final long MILLIS_PER_TICK = 50;

    private HumanUiSmokeInjuries() {
        // 只有一个入口。
    }

    /** 关掉自然回血：和平难度每秒回一点，等动效落定的几秒里伤处会自己涨回去，截到的读数就不是打出来的那个了。 */
    public static void stopNaturalHealing(MinecraftServer server) {
        server.overworld().getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, false, server);
    }

    public static void hit(ServerPlayer player, String part, double damageHp) {
        // 身体每 tick 都在结算，先结算到现在再读版本，命令才不会撞版本。
        HumanPlayerBody body = HumanTechniqueHost.state().find(player.getUUID());
        if (body == null) {
            throw new IllegalStateException("冒烟要打的玩家没有权威身体");
        }
        long now = player.level().getServer().overworld().getGameTime() * MILLIS_PER_TICK;
        body.settle(now);
        var damage = DamageBody.newBuilder()
                .setSourceId("human_ui_smoke:vitals")
                .setDamageType("human_ui_smoke:vitals")
                .setKind(DamageKind.CUSTOM)
                .setHit(HealthTarget.newBuilder().setPartId(part))
                .setDamageHp(damageHp)
                .build();
        var command = BodyCommand.newBuilder()
                .setBodyId(player.getStringUUID())
                .setExpectedRevision(body.snapshot().revision())
                .setDamageBody(damage)
                .build();
        var result = body.applyHealth(now, RequestEnvelope.newBuilder()
                .setProtocolVersion(1)
                .setRequestId(UUID.randomUUID().toString())
                .setBodyCommand(command)
                .build());
        if (!result.hasCommandCommitted()) {
            throw new IllegalStateException("冒烟的伤害命令没提交：" + result);
        }
    }
}
