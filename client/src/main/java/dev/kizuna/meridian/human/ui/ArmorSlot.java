package dev.kizuna.meridian.human.ui;

import dev.kizuna.bs3dgear.server.armor.ArmorPart;

/** 护甲图标的五处，从左到右的顺序；名字是图标资源的文件名，和 Gear 的护甲部位一一对应。 */
enum ArmorSlot {
    HEAD("head", ArmorPart.HEAD),
    BODY("body", ArmorPart.BODY),
    ARMS("arms", ArmorPart.ARMS),
    LEGS("legs", ArmorPart.LEGS),
    FEET("feet", ArmorPart.FEET);

    final String id;
    final ArmorPart part;

    ArmorSlot(String id, ArmorPart part) {
        this.id = id;
        this.part = part;
    }

    static ArmorSlot of(String id) {
        // 资源和清单里按名字写部位；认不出是清单写错了。
        for (ArmorSlot slot : values()) {
            if (slot.id.equals(id)) {
                return slot;
            }
        }
        throw new IllegalArgumentException(HumanUiErrors.INVALID_ARMOR_LOOKS + "没有这个部位 " + id);
    }
}
