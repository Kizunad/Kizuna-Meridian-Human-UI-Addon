package dev.kizuna.meridian.human.ui;

import dev.kizuna.meridian.ui.client.EffectSettings;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 饱食度上面的一排护甲图标：头、身、臂、腿、脚各一枚，和左边红心上面的要害图标同一排。
 * 每枚画的是这一处穿的那一类甲（没穿是身体和布衣），耐久五档是叠上去的裂纹，零件是铜色描边。
 * 读数来自 Gear（{@link GearArmorSource}）；原版那条合计的护甲条不再画。
 */
public final class ArmorHud implements ClientModInitializer {
    private static final Identifier ELEMENT = Identifier.fromNamespaceAndPath("meridian_human_ui", "armor");
    private static final String NAMESPACE = "meridian_human_ui";
    /** 五枚之间留一格缝。 */
    static final int GAP = 1;
    static final int SLOT_WIDTH = VitalIconPaint.SIZE + GAP;
    private static final int FOOD_RIGHT = 91;
    private static final int FOOD_BOTTOM = 39;
    private static final int HEARTS_PER_ROW = 10;
    private static final int MOUNT_ROW_HEIGHT = 10;
    private static final int MOST_MOUNT_HEARTS = 30;

    /** 最近一帧画出来的东西；真实客户端验收读它，不参与绘制。 */
    record Shown(Map<ArmorSlot, ArmorReading> readings, int left, int top) { }

    private static Shown shown;
    private final Map<ArmorSlot, ArmorGauge> gauges = new EnumMap<>(ArmorSlot.class);
    private final Map<String, ArmorArt> arts = new HashMap<>();
    private final Map<ArmorSlot, HudIconTexture> textures = new EnumMap<>(ArmorSlot.class);
    private ArmorLooks looks;
    private final ArmorReading.Source source = new GearArmorSource(this::looks);
    private Player watched;
    private final HudGuard guard = HudGuard.standard();

    static Shown shown() {
        // 没画过（界面隐藏、创造模式）时是空。
        return shown;
    }

    @Override
    public void onInitializeClient() {
        for (ArmorSlot slot : ArmorSlot.values()) {
            textures.put(slot, new HudIconTexture("armor_" + slot.id));
        }
        // 跟在原版红心之后画：红心不画的时候（创造、旁观）它也不画。不跟饱食度，因为骑着坐骑时原版不画饱食度。
        HudElementRegistry.attachElementAfter(VanillaHudElements.HEALTH_BAR, ELEMENT,
                (graphics, delta) -> guard.run("armor", () -> extract(graphics, delta)));
        // 原版合计的护甲条由这一排取代。
        HudElementRegistry.replaceElement(VanillaHudElements.ARMOR_BAR, original -> (graphics, delta) -> { });
        // 水下的气泡条本来贴着饱食度：护甲图标占了那一行，气泡让到图标上面。
        HudElementRegistry.replaceElement(VanillaHudElements.AIR_BAR, original -> (graphics, delta) ->
                raised(graphics, VitalHud.ROW_HEIGHT, () -> original.extractRenderState(graphics, delta)));
        // 换手持物品时原版在快捷栏上方写物品名，正好压在要害和护甲这一行：有这一行时物品名整条上移一行高，字号不变。
        HudElementRegistry.replaceElement(VanillaHudElements.HELD_ITEM_TOOLTIP, original -> (graphics, delta) ->
                raised(graphics, rowShown(Minecraft.getInstance()) ? VitalHud.ROW_HEIGHT : 0,
                        () -> original.extractRenderState(graphics, delta)));
        // 原版动作栏提示就在物品名上面一行：物品名上移了它不跟着走，两行就叠在一起。跟物品名抬同样多，上下关系照原版。
        HudElementRegistry.replaceElement(VanillaHudElements.OVERLAY_MESSAGE, original -> (graphics, delta) ->
                raised(graphics, rowShown(Minecraft.getInstance()) ? VitalHud.ROW_HEIGHT : 0,
                        () -> original.extractRenderState(graphics, delta)));
        // 换资源包后图和清单要重读。
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(ELEMENT,
                (ResourceManagerReloadListener) manager -> {
                    arts.clear();
                    looks = null;
                });
    }

    private void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        // 只画自己。
        Minecraft client = Minecraft.getInstance();
        if (!rowShown(client) || VitalHud.yields(client)) {
            return;
        }
        Player player = client.player;
        Map<ArmorSlot, ArmorReading> readings = source.read(player);
        double now = Util.getMillis() / 1000.0;
        boolean fresh = watched != player || gauges.isEmpty();
        watched = player;
        boolean still = EffectSettings.reducedMotion();
        int left = graphics.guiWidth() / 2 + FOOD_RIGHT - (ArmorSlot.values().length * SLOT_WIDTH - GAP);
        int top = foodTop(graphics.guiHeight(), player) - VitalHud.ROW_HEIGHT;
        for (ArmorSlot slot : ArmorSlot.values()) {
            ArmorReading reading = readings.get(slot);
            if (fresh) {
                // 换了一副身体或者第一次画：直接落在读数上。
                gauges.put(slot, new ArmorGauge(reading, now));
            } else {
                gauges.get(slot).set(now, reading);
            }
            ArmorGauge gauge = gauges.get(slot);
            gauge.tick(now);
            int[] pixels = ArmorIconPaint.paint(art(client, gauge.fromLook(), slot), art(client, reading.look(), slot),
                    ArmorIconPaint.Look.of(gauge, still));
            int[] shake = still ? new int[] {0, 0} : gauge.offset();
            graphics.blit(RenderPipelines.GUI_TEXTURED, textures.get(slot).show(pixels),
                    left + slot.ordinal() * SLOT_WIDTH + shake[0], top + shake[1], 0, 0,
                    VitalIconPaint.SIZE, VitalIconPaint.SIZE, VitalIconPaint.SIZE, VitalIconPaint.SIZE);
        }
        shown = new Shown(Map.copyOf(readings), left, top);
    }

    private ArmorLooks looks() {
        // 甲的类别清单，第一次要用时读。
        if (looks == null) {
            Identifier file = Identifier.fromNamespaceAndPath(NAMESPACE, ArmorLooks.PATH);
            try (var input = Minecraft.getInstance().getResourceManager().open(file);
                 var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                looks = ArmorLooks.parse(reader);
            } catch (IOException failure) {
                throw new IllegalStateException(HumanUiErrors.INVALID_ARMOR_LOOKS + file, failure);
            }
        }
        return looks;
    }

    private ArmorArt art(Minecraft client, String look, ArmorSlot slot) {
        // 一类甲一处一张图；穿着的甲另有裂纹图，没穿的那张不裂。
        return arts.computeIfAbsent(look + "/" + slot.id, key -> {
            if (ArmorReading.UNLISTED.equals(look)) {
                return ArmorArt.of(ArmorArt.greyed(HudIconTexture.pixels(client,
                        "textures/gui/armor/" + ArmorReading.BARE + "/" + slot.id + ".png")), null);
            }
            String base = "textures/gui/armor/" + key;
            int[] cracks = ArmorReading.BARE.equals(look) ? null : HudIconTexture.pixels(client, base + "_cracks.png");
            return ArmorArt.of(HudIconTexture.pixels(client, base + ".png"), cracks);
        });
    }

    static int foodTop(int guiHeight, Player player) {
        // 骑着有血量的坐骑时，原版在饱食度的位置画坐骑的红心，多了往上叠行：护甲图标排在最上一行之上。
        int rows = 1;
        if (player.getVehicle() instanceof LivingEntity mount && mount.showVehicleHealth()) {
            int hearts = Math.min((int) (mount.getMaxHealth() + 0.5F) / 2, MOST_MOUNT_HEARTS);
            rows = Math.max(1, Mth.ceil(hearts / (float) HEARTS_PER_ROW));
        }
        return guiHeight - FOOD_BOTTOM - (rows - 1) * MOUNT_ROW_HEIGHT;
    }

    static boolean rowShown(Minecraft client) {
        // 这一行画不画：看的是自己，而且会挨打（创造、旁观不画）。
        return client.player != null && client.getCameraEntity() == client.player
                && client.gameMode != null && client.gameMode.canHurtPlayer();
    }

    static void raised(GuiGraphicsExtractor graphics, int pixels, Runnable draw) {
        // 把原版的一条整条往上挪这么多像素再画。
        graphics.pose().pushMatrix();
        graphics.pose().translate(0, -pixels);
        draw.run();
        graphics.pose().popMatrix();
    }
}
