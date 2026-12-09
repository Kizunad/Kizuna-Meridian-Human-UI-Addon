package dev.kizuna.meridian.human.ui.smoke;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.util.Util;

/**
 * 真实客户端录像：录着的时候，每个客户端 tick 把刚画完的那一帧裁出屏幕底部中间一块存成图。
 * 图标的动效按真实时间走，所以文件名里带这一帧的毫秒时刻，拼片时按真实间隔排，不按帧数匀排。
 */
final class VitalsFilm {
    /** 裁出来的一块：底部居中，装得下两排图标、红心、饱食度和快捷栏，上面留一截聊天和地面。 */
    private static final int WIDTH = 640;
    private static final int HEIGHT = 360;

    private final AtomicInteger pending = new AtomicInteger();
    private Path clip;
    private int index;

    void start(Minecraft client, String name) {
        // 每段一个目录；上一次验收留下的帧先清掉，免得两次的帧混在一起。
        try {
            clip = client.gameDirectory.toPath().resolve("vitals-film").resolve(name);
            Files.createDirectories(clip);
            try (var old = Files.list(clip)) {
                for (Path file : old.toList()) {
                    Files.delete(file);
                }
            }
            index = 0;
            System.out.println("VITALS_FILM start " + name);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    void stop() {
        System.out.println("VITALS_FILM stop " + clip.getFileName() + " frames=" + index);
        clip = null;
    }

    void frame(Minecraft client) {
        if (clip == null) {
            return;
        }
        Path file = clip.resolve(String.format("%05d-%d.png", index++, Util.getMillis()));
        pending.incrementAndGet();
        Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
            try (image; NativeImage cut = new NativeImage(WIDTH, HEIGHT, false /* useCalloc */)) {
                int left = (image.getWidth() - WIDTH) / 2;
                int top = image.getHeight() - HEIGHT;
                image.copyRect(cut, left, top, 0, 0, WIDTH, HEIGHT, false /* flipX */, false /* flipY */);
                cut.writeToFile(file);
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            } finally {
                pending.decrementAndGet();
            }
        });
    }

    boolean idle() {
        // 帧是读回显存后才落盘的；退出前要等它们都写完。
        return pending.get() == 0;
    }
}
