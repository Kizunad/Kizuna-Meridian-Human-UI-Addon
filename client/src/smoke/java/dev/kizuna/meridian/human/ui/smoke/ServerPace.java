package dev.kizuna.meridian.human.ui.smoke;

import net.minecraft.client.Minecraft;

/**
 * 只在整合服真的走过一刻时放行一步。机器负载高时服务端会整段卡住（日志里的「Can't keep up」，一卡上百刻），
 * 客户端照样逐刻往下跑；按客户端刻数排的点击和断言就会在服务端还没处理上一步时先到，每次红在不同断言上。
 * 按服务端刻数推进后，服务端停多久这一段就等多久，服务端正常时和原来一刻一步完全一样。
 */
final class ServerPace {
    private int lastServerTick = Integer.MIN_VALUE;

    /** 自上次放行以来整合服至少走了一刻才返回真；不是整合服（没有服务端可看）时每刻都放行。 */
    boolean advanced(Minecraft client) {
        var server = client.getSingleplayerServer();
        if (server == null) {
            return true;
        }
        int now = server.getTickCount();
        if (now == lastServerTick) {
            return false;
        }
        lastServerTick = now;
        return true;
    }
}
