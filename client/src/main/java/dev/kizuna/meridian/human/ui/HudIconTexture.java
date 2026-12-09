package dev.kizuna.meridian.human.ui;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** 画面上一枚十六格图标用的小贴图：像素现算，变了才重传。要害图标和护甲图标共用这一份做法。 */
final class HudIconTexture {
    private static final String NAMESPACE = "meridian_human_ui";
    private final Identifier id;
    private final String label;
    private DynamicTexture texture;
    private int[] uploaded;

    HudIconTexture(String name) {
        // 贴图第一次要画的时候才建：入口初始化时渲染设备还没准备好。
        this.id = Identifier.fromNamespaceAndPath(NAMESPACE, "dynamic/" + name);
        this.label = "meridian-" + name;
    }

    Identifier show(int[] pixels) {
        // 把这一帧的像素交上去，返回拿来画的贴图名；和上一帧一样就不重传。
        int size = VitalIconPaint.SIZE;
        if (texture == null) {
            texture = new DynamicTexture(() -> label, size, size, true);
            Minecraft.getInstance().getTextureManager().register(id, texture);
        }
        if (!Arrays.equals(uploaded, pixels)) {
            NativeImage image = texture.getPixels();
            for (int index = 0; index < pixels.length; index++) {
                image.setPixel(index % size, index / size, pixels[index]);
            }
            texture.upload();
            uploaded = pixels;
        }
        return id;
    }

    static VitalIconPaint.Art read(Minecraft client, String path, long seed) {
        // 读一张原图并算好轮廓。
        return VitalIconPaint.art(pixels(client, path), seed);
    }

    static int[] pixels(Minecraft client, String path) {
        // 读一张十六格的图，像素是 0xAARRGGBB；缺图或尺寸不对是装配错误，直接报出来。
        Identifier file = Identifier.fromNamespaceAndPath(NAMESPACE, path);
        try (var input = client.getResourceManager().open(file); NativeImage image = NativeImage.read(input)) {
            if (image.getWidth() != VitalIconPaint.SIZE || image.getHeight() != VitalIconPaint.SIZE) {
                throw new IllegalStateException(HumanUiErrors.MISSING_VITAL_ICON + file);
            }
            return image.getPixels();
        } catch (IOException failure) {
            throw new IllegalStateException(HumanUiErrors.MISSING_VITAL_ICON + file, failure);
        }
    }
}
