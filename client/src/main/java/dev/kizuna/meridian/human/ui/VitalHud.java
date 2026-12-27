package dev.kizuna.meridian.human.ui;

import dev.kizuna.inventoryui.client.ClientModule;
import dev.kizuna.meridian.ui.client.BodyUiModule;
import dev.kizuna.meridian.ui.client.EffectSettings;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;

/**
 * 红心上面的一排要害图标：头、颈、胸、心各一枚，各画各还剩多少。
 * 读的是通用 UI 已经验证过的身体快照，只画，不改任何数值；红心那一排仍由原版画（见 mixin 包里的换算）。
 */
public final class VitalHud implements ClientModInitializer {
    private static final String NAMESPACE = "meridian_human_ui";
    private static final Identifier ELEMENT = Identifier.fromNamespaceAndPath(NAMESPACE, "vitals");
    /** 每枚图标占的宽度；四枚正好盖住十颗红心的宽度。 */
    static final int SLOT_WIDTH = 20;
    /** 图标一排比红心高出的距离：图标十六像素，再留一像素。 */
    static final int ROW_HEIGHT = VitalIconPaint.SIZE + 1;
    private static final int HEARTS_LEFT = 91;
    private static final int HEARTS_BOTTOM = 39;
    /** 原版聊天最下一行的下沿离屏幕底边的距离。 */
    private static final int CHAT_BOTTOM = 40;
    private static final int HEARTS_PER_ROW = 10;
    private static final int HEART_ROW_HEIGHT = 10;
    private static final int LEAST_ROW_HEIGHT = 3;

    private final Map<VitalSigns.Spot, VitalGauge> gauges = new EnumMap<>(VitalSigns.Spot.class);
    private final Map<VitalSigns.Spot, VitalIconPaint.Art> arts = new EnumMap<>(VitalSigns.Spot.class);
    private final Map<VitalSigns.Spot, HudIconTexture> textures = new EnumMap<>(VitalSigns.Spot.class);
    /** 最近一帧实际画出来的东西；真实客户端验收读它，不参与绘制。 */
    record Shown(VitalSigns signs, VitalSettings.Choice choice, int left, int top) { }

    private static Shown shown;
    private BodyUiModule bodies;
    private VitalSettings.Art loadedArt;
    private Player watched;
    private final HudGuard guard = HudGuard.standard();

    static Shown shown() {
        // 没画过（界面隐藏、快照没到）时是空。
        return shown;
    }

    @Override
    public void onInitializeClient() {
        // 新消息淡出的那十来秒，原版聊天最下两行正好落在这一排和护甲那一排上：聊天整体抬到两排图标上面，字和伤势都看得见。
        // 聊天输入框打开时聊天由聊天界面自己画，位置不动，两排图标那时不画（见 yields）。
        HudElementRegistry.replaceElement(VanillaHudElements.CHAT, original -> (graphics, delta) ->
                ArmorHud.raised(graphics, chatRise(Minecraft.getInstance(), graphics.guiHeight()),
                        () -> original.extractRenderState(graphics, delta)));
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, ELEMENT,
                (graphics, delta) -> guard.run("vitals", () -> extract(graphics, delta)));
        AgingNote.register();
        for (VitalSigns.Spot spot : VitalSigns.Spot.values()) {
            textures.put(spot, new HudIconTexture("vital_" + spot.id));
        }
        // 换资源包后原图要重读。
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(ELEMENT,
                (ResourceManagerReloadListener) manager -> loadedArt = null);
    }

    private void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        // 只画自己这副身体；附身看别的生物时身体快照不是它的。
        Minecraft client = Minecraft.getInstance();
        if (!(client.getCameraEntity() instanceof Player player) || player != client.player) {
            return;
        }
        // 红心不画的时候（创造、旁观、隐藏界面）这一排也不画。
        if (client.gameMode == null || !client.gameMode.canHurtPlayer() || client.gui.hud.isHidden()
                || yields(client)) {
            return;
        }
        var signs = VitalSigns.read(bodies().snapshot());
        if (signs.isEmpty()) {
            return;
        }
        double now = Util.getMillis() / 1000.0;
        follow(player, signs.get(), now);
        var choice = VitalSettings.current();
        if (loadedArt != choice.art()) {
            load(client, choice.art());
        }
        boolean still = EffectSettings.reducedMotion();
        int left = graphics.guiWidth() / 2 - HEARTS_LEFT;
        int top = heartsTop(graphics.guiHeight(), player) - ROW_HEIGHT;
        // 另起一层，保证压在同一轮里已经画下的聊天底色和字上面。
        graphics.nextStratum();
        for (VitalSigns.Spot spot : VitalSigns.Spot.values()) {
            VitalGauge gauge = gauges.get(spot);
            int[] pixels = VitalIconPaint.paint(arts.get(spot), choice.style(), VitalIconPaint.Look.of(gauge, still));
            int[] shake = still ? new int[] {0, 0} : gauge.offset();
            int x = left + spot.ordinal() * SLOT_WIDTH + (SLOT_WIDTH - VitalIconPaint.SIZE) / 2 + shake[0];
            graphics.blit(RenderPipelines.GUI_TEXTURED, textures.get(spot).show(pixels), x, top + shake[1], 0, 0,
                    VitalIconPaint.SIZE, VitalIconPaint.SIZE, VitalIconPaint.SIZE, VitalIconPaint.SIZE);
        }
        shown = new Shown(signs.get(), choice, left, top);
    }

    private void follow(Player player, VitalSigns signs, double now) {
        // 换了一副身体（重生后是新的玩家对象）或者刚从死亡画面回来：各处直接落在新读数上，不当成挨打。
        boolean fresh = watched != player || gauges.isEmpty();
        watched = player;
        for (VitalSigns.Spot spot : VitalSigns.Spot.values()) {
            if (fresh) {
                gauges.put(spot, new VitalGauge(signs.of(spot), now));
                continue;
            }
            VitalGauge gauge = gauges.get(spot);
            gauge.set(now, signs.of(spot));
            gauge.tick(now);
        }
    }

    /** 聊天输入框开着：整屏聊天盖到这一行，图标让开，合上就回来。 */
    static boolean yields(Minecraft client) {
        return client.gui.screen() instanceof ChatScreen;
    }

    /** 聊天要抬多高才不碰两排图标；图标不画的时候（创造、旁观、聊天框开着）不抬。 */
    static int chatRise(Minecraft client, int guiHeight) {
        if (!ArmorHud.rowShown(client) || yields(client)) {
            return 0;
        }
        int icons = Math.min(heartsTop(guiHeight, client.player), ArmorHud.foodTop(guiHeight, client.player)) - ROW_HEIGHT;
        return Math.max(0, guiHeight - CHAT_BOTTOM - icons + 1);
    }

    static int heartsTop(int guiHeight, Player player) {
        // 和原版排红心的算法一致：血量上限加吸收护盾超过十颗时往上叠行，行数多了行距收紧。
        float maximum = Math.max(player.getMaxHealth(), player.getHealth());
        int rows = Mth.ceil((maximum + Mth.ceil(player.getAbsorptionAmount())) / 2.0F / HEARTS_PER_ROW);
        int rowHeight = Math.max(HEART_ROW_HEIGHT - (rows - 2), LEAST_ROW_HEIGHT);
        return guiHeight - HEARTS_BOTTOM - (Math.max(rows, 1) - 1) * rowHeight;
    }

    private BodyUiModule bodies() {
        // 身体入口由界面框架建一次；第一次画的时候取，之后一直用同一个。
        if (bodies == null) {
            bodies = FabricLoader.getInstance().getEntrypoints("kizuna_inventory_ui", ClientModule.class).stream()
                    .filter(BodyUiModule.class::isInstance).map(BodyUiModule.class::cast).findFirst().orElseThrow();
        }
        return bodies;
    }

    private void load(Minecraft client, VitalSettings.Art art) {
        // 一套四张原图读进来，算好轮廓和裂纹走向。
        for (VitalSigns.Spot spot : VitalSigns.Spot.values()) {
            arts.put(spot, HudIconTexture.read(client, "textures/gui/vitals/" + art.id + "/" + spot.id + ".png",
                    spot.id.hashCode()));
        }
        loadedArt = art;
    }
}
