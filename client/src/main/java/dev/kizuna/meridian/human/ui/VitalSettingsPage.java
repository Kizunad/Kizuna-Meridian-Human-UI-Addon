package dev.kizuna.meridian.human.ui;

import dev.kizuna.meridian.ui.api.settings.SettingsPageCatalog;
import dev.kizuna.meridian.ui.api.settings.SettingsPageContext;
import dev.kizuna.meridian.ui.api.settings.SettingsPageProvider;
import dev.kizuna.meridian.ui.api.settings.SettingsPageSession;
import dev.kizuna.meridian.ui.api.settings.SettingsRegistration;
import dev.kizuna.meridian.ui.client.settings.SettingsWidgets;
import io.wispforest.owo.ui.component.ButtonComponent;
import io.wispforest.owo.ui.container.FlowLayout;
import io.wispforest.owo.ui.container.UIContainers;
import io.wispforest.owo.ui.core.Sizing;
import io.wispforest.owo.ui.core.UIComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * 设置里的「要害图标」页：换图标套、换伤势的表示法。
 * 两项都是本机的显示偏好，点一下就换、立刻落盘生效，所以这一页没有草稿，也没有保存按钮。
 */
public final class VitalSettingsPage implements SettingsRegistration, SettingsPageProvider {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("meridian_human_ui", "vitals");
    /** 稳定的组件 ID，供键盘导航和真实客户端验收定位。 */
    static final String ART_ID = "vitals-art";
    static final String STYLE_ID = "vitals-style";
    private static final String KEY = "meridian_human_ui.settings.vitals.";
    /** 排在功法手感页之后。 */
    private static final int ORDER = 20;

    @Override
    public void register(SettingsPageCatalog catalog) {
        // 设置宿主冻结目录前登记这一页。
        catalog.register(this);
    }

    @Override
    public Identifier id() {
        return ID;
    }

    @Override
    public Component title() {
        return Component.translatable(KEY + "title");
    }

    @Override
    public int order() {
        return ORDER;
    }

    @Override
    public SettingsPageSession create(SettingsPageContext context) {
        // 每次开页建一份组件；偏好本身只有全客户端那一份。
        return new Session(context);
    }

    static Component artLine(VitalSettings.Choice choice) {
        // 按钮上写「项目：现在用的那个」。
        return Component.translatable(KEY + "option", Component.translatable(KEY + "art"),
                Component.translatable(KEY + "art." + choice.art().id));
    }

    static Component styleLine(VitalSettings.Choice choice) {
        return Component.translatable(KEY + "option", Component.translatable(KEY + "style"),
                Component.translatable(KEY + "style." + choice.style().id));
    }

    private static final class Session implements SettingsPageSession {
        private final FlowLayout root;
        private final ButtonComponent art;
        private final ButtonComponent style;

        Session(SettingsPageContext context) {
            // 两行按钮各管一项，悬停时说明这一项是什么。
            root = UIContainers.verticalFlow(Sizing.fill(SettingsWidgets.FULL), Sizing.content());
            root.gap(SettingsWidgets.GAP);
            art = SettingsWidgets.button(context.runtime(), "", () -> change(VitalSettings.current().nextArt()));
            art.id(ART_ID);
            art.tooltip(Component.translatable(KEY + "art.hint"));
            style = SettingsWidgets.button(context.runtime(), "", () -> change(VitalSettings.current().nextStyle()));
            style.id(STYLE_ID);
            style.tooltip(Component.translatable(KEY + "style.hint"));
            root.child(art);
            root.child(style);
            refresh();
        }

        private void change(VitalSettings.Choice choice) {
            // 点一下就落盘；屏幕上的图标下一帧就换。
            VitalSettings.set(choice);
            refresh();
        }

        private void refresh() {
            // 按钮文字只来自当前偏好。
            art.setMessage(artLine(VitalSettings.current()));
            style.setMessage(styleLine(VitalSettings.current()));
        }

        @Override
        public UIComponent component() {
            return root;
        }

        @Override
        public boolean dirty() {
            // 没有草稿：每次改动都已经落盘，切页不用拦。
            return false;
        }

        @Override
        public void close() {
            // 没有预览和持续输入要释放。
        }
    }
}
