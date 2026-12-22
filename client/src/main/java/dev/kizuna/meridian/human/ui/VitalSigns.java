package dev.kizuna.meridian.human.ui;

import dev.kizuna.meridian.protocol.pb.BodyMessages.BodySnapshot;
import dev.kizuna.meridian.protocol.pb.BodyMessages.OrganState;
import dev.kizuna.meridian.protocol.pb.BodyMessages.PartState;
import java.util.Optional;

/** 四处要害各还剩几成：头、颈、胸是部位血量，心是所有心脏合起来的血量。任何一处归零人就死。 */
record VitalSigns(double head, double neck, double chest, double heart) {
    /** 画在屏幕上的顺序，也是图标资源的名字。 */
    enum Spot {
        HEAD("head"), NECK("neck"), CHEST("chest"), HEART("heart");

        final String id;

        Spot(String id) {
            this.id = id;
        }
    }

    private static final String HEART_KIND = "human:heart";

    static Optional<VitalSigns> read(BodySnapshot body) {
        // 身体快照还没到，或者这副身体没有这四处，就不画，不拿满血充数。
        // 进世界头几帧和断线之后（含服务端关服）人还在画面里，身体入口给的是空引用。
        if (body == null) {
            return Optional.empty();
        }
        double head = part(body, Spot.HEAD.id);
        double neck = part(body, Spot.NECK.id);
        double chest = part(body, Spot.CHEST.id);
        double heart = hearts(body);
        if (head < 0 || neck < 0 || chest < 0 || heart < 0) {
            return Optional.empty();
        }
        return Optional.of(new VitalSigns(head, neck, chest, heart));
    }

    double of(Spot spot) {
        // 按屏幕上的顺序取数，绘制处不用再写一遍四个分支。
        return switch (spot) {
            case HEAD -> head;
            case NECK -> neck;
            case CHEST -> chest;
            case HEART -> heart;
        };
    }

    private static double part(BodySnapshot body, String id) {
        // 构型给上限、状态给现值；缺哪一个都返回负数表示读不到。
        double limit = body.getStructure().getPartsList().stream().filter(def -> def.getId().equals(id))
                .mapToDouble(def -> def.getMaxHp()).findFirst().orElse(-1);
        double hp = body.getPartStatesList().stream().filter(state -> state.getId().equals(id))
                .mapToDouble(PartState::getHp).findFirst().orElse(-1);
        if (limit <= 0 || hp < 0) {
            return -1;
        }
        return Math.min(1, hp / limit);
    }

    private static double hearts(BodySnapshot body) {
        // 伤害结算里是「所有心脏都归零才死」，所以几颗心脏合起来算一处。
        double limit = 0;
        double hp = 0;
        for (var organ : body.getStructure().getOrgansList()) {
            if (!organ.getKind().equals(HEART_KIND)) {
                continue;
            }
            double current = body.getOrganStatesList().stream().filter(state -> state.getId().equals(organ.getId()))
                    .mapToDouble(OrganState::getHp).findFirst().orElse(-1);
            if (current < 0) {
                return -1;
            }
            limit += organ.getMaxHp();
            hp += current;
        }
        if (limit <= 0) {
            return -1;
        }
        return Math.min(1, hp / limit);
    }
}
